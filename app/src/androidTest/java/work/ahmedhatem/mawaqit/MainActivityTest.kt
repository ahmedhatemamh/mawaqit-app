package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertTextContains
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.settings.settingsStore

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val store = settingsStore(InstrumentationRegistry.getInstrumentation().targetContext)

    @Before
    fun startFromDefaults() = reset()

    @After
    fun backToDefaults() = reset()

    private fun reset() = runBlocking {
        store.chooseCity("القاهرة")
        store.chooseMakruhMinutes(25)
        Unit
    }

    private fun waitForToday() {
        rule.waitUntilShowingScreen(UI_WAIT_MS, context = ::savedPlace) { rule.onAllNodesWithTagExists("row_FAJR") }
    }

    /**
     * For a timeout message only (DEC-093). The Today screen stays empty until the settings AND the Hijri calendar are loaded,
     * so this reads both the way the app does, with a time limit and a stopwatch, and asks whether the main thread answers.
     */
    private fun savedPlace(): String = runBlocking {
        fun timed(read: () -> String): String {
            val start = System.nanoTime()
            val result = runCatching(read).getOrElse { "failed: ${it.javaClass.simpleName}: ${it.message}" }
            return "$result (${(System.nanoTime() - start) / 1_000_000} ms)"
        }
        val settings = timed {
            val saved = runBlocking { withTimeoutOrNull(5_000) { store.settings.first() } }
            if (saved == null) "no emission within 5 s" else "flow emitted (a storage error also emits the defaults), place=${saved.place.label}"
        }
        val calendar = timed {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            "months=${work.ahmedhatem.mawaqit.hijri.HijriSyncWorker.store(context).loadMonths().size}"
        }
        val mainThread = timed {
            val answered = java.util.concurrent.CountDownLatch(1)
            android.os.Handler(android.os.Looper.getMainLooper()).post { answered.countDown() }
            if (answered.await(5, java.util.concurrent.TimeUnit.SECONDS)) "answers" else "no answer within 5 s"
        }
        "settings: $settings; calendar: $calendar; main thread: $mainThread."
    }

    /** How many city rows the picker shows now (the rows are tagged "city_<name>"; the search field and the list are not rows). */
    private fun cityRows(): Int = rule.onAllNodes(
        androidx.compose.ui.test.SemanticsMatcher("a city row") { node ->
            val tag = if (androidx.compose.ui.semantics.SemanticsProperties.TestTag in node.config) node.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] else ""
            tag.startsWith("city_") && tag != "city_search" && tag != "city_list"
        },
    ).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTagExists(tag: String): Boolean =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun launchShowsTitleDatesAndAllSixTimes() {
        waitForToday()
        rule.onNodeWithText("مواقيت اليوم").assertIsDisplayed()
        for (slot in work.ahmedhatem.mawaqit.today.DaySlot.entries) rule.onNodeWithTag("row_${slot.name}").performScrollTo().assertIsDisplayed()
        // the last row was scrolled to above, so each node is brought into view before it is checked
        rule.onNodeWithTag("gregorian").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("hijri").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("next").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("countdown").performScrollTo().assertTextContains("بعد", substring = true)
        rule.onNodeWithTag("makruh").performScrollTo().assertTextContains("وقت النهي عن الصلاة من", substring = true)
        rule.onNodeWithTag("place").performScrollTo().assertTextContains("القاهرة", substring = true)
    }

    @Test
    fun tabsSwitchBetweenTodayAndSettings() {
        waitForToday()
        rule.onNodeWithTag("tab_SETTINGS").performClick()
        rule.onNodeWithTag("pick_city").assertIsDisplayed()
        rule.onNodeWithTag("use_location").assertIsDisplayed()
        rule.onNodeWithTag("tab_TODAY").performClick()
        rule.onNodeWithTag("next").assertIsDisplayed()
    }

    @Test
    fun choosingACityChangesThePlaceAndIsKept() {
        waitForToday()
        rule.onNodeWithTag("tab_SETTINGS").performClick()
        rule.onNodeWithTag("pick_city").performClick()
        rule.onNodeWithTag("city_search").performTextInput("اسوان")
        // The list filters itself after the typing. A click while it is still being laid out can land on another city, so wait
        // until only the matching city is left, then click it.
        rule.waitUntilShowingScreen(UI_WAIT_MS) { cityRows() == 1 }
        rule.onNodeWithTag("city_أسوان").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { runBlocking { store.settings.first() }.place.label == "أسوان" }
        // The saved value reaches the screen a moment later, so each look waits for it instead of reading it at once.
        rule.eventually { rule.onNodeWithTag("current_place").assertTextContains("أسوان", substring = true) }
        rule.onNodeWithTag("tab_TODAY").performClick()
        rule.eventually { rule.onNodeWithTag("place").performScrollTo().assertTextContains("أسوان", substring = true) }
        // the choice is in the saved file, not only on the screen
        val saved = runBlocking { store.settings.first() }
        org.junit.Assert.assertEquals("أسوان", saved.place.label)
    }

    @Test
    fun makruhDurationIsChosenAndSaved() {
        waitForToday()
        rule.onNodeWithTag("tab_SETTINGS").performClick()
        rule.onNodeWithTag("makruh_25").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("makruh_10").performScrollTo().performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) {
            runBlocking { store.settings.first() }.makruhMinutes == 10
        }
        rule.eventually { rule.onNodeWithTag("makruh_10").assertIsSelected() }
    }

    @Test
    fun addWidgetButtonsAreInSettings() {
        waitForToday()
        rule.onNodeWithTag("tab_SETTINGS").performClick()
        rule.onNodeWithTag("add_widget_small").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("add_widget_tall").performScrollTo().assertIsDisplayed()
    }
}
