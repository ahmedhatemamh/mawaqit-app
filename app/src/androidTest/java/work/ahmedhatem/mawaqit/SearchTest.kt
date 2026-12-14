package work.ahmedhatem.mawaqit

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

@RunWith(AndroidJUnit4::class)
class SearchTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val store = settingsStore(InstrumentationRegistry.getInstrumentation().targetContext)

    @Before
    fun start() = reset()

    @After
    fun end() = reset()

    private fun reset() = runBlocking { store.chooseCity("القاهرة"); Unit }

    /** The search lives in the year tab (decision of 2026-11-30). */
    private fun open() {
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("tab_YEAR")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_YEAR").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("search_open")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("search_open").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("search_go")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Opens the drop-down of [field] and picks [value] ("search_day_5"): a day, a month number (1 to 12, 0 is "—") or a year. */
    private fun pick(field: String, value: Int) {
        rule.onNodeWithTag(field).performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("${field}_$value")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("${field}_$value").performScrollTo().performClick()
    }

    /** Like assertTextContains, but the failure message holds the text really shown (one line, so the CI log keeps it). */
    private fun expectShown(tag: String, expected: String) {
        val shown = rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ")
        if (!shown.contains(expected)) throw AssertionError("$tag shows [$shown] but expected it to contain [$expected]")
    }

    /** The text shown must be exactly [expected]: "contains" would accept "11 مارس" for "1 مارس". */
    private fun expectExactly(tag: String, expected: String) {
        // Unmerged: the "_shown" texts sit inside a button, which merges its children into one node.
        val shown = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ")
        if (shown != expected) throw AssertionError("$tag shows [$shown] but expected exactly [$expected]")
    }

    private fun string(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    /** The error shown is exactly the message for [id] (a refused entry for the wrong reason must not pass). */
    private fun waitForError(id: Int) {
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("search_error")).fetchSemanticsNodes().isNotEmpty() }
        expectExactly("search_error", string(id))
    }

    private fun fill(day: Int, month: Int, year: Int) {
        if (day != 0) pick("search_day", day)
        if (month != 0) pick("search_month", month)
        pick("search_year", year)
    }

    @Test
    fun gregorianDayShowsThatDayAndTodayButtonReturns() {
        open()
        fill(1, 3, 2025)
        rule.onNodeWithTag("search_go").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("back_to_today")).fetchSemanticsNodes().isNotEmpty() }
        expectExactly("gregorian", "${ArabicFormat.weekday(LocalDate.of(2025, 3, 1))}، ${ArabicFormat.gregorian(LocalDate.of(2025, 3, 1))}")
        rule.onNodeWithTag("back_to_today").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("back_to_today")).fetchSemanticsNodes().isEmpty() }
        val today = EgyptClock.localDateTime(Instant.now()).toLocalDate()
        expectExactly("gregorian", "${ArabicFormat.weekday(today)}، ${ArabicFormat.gregorian(today)}")
    }

    @Test
    fun hijriDayShowsTheMatchingGregorianDay() {
        open()
        rule.onNodeWithTag("search_hijri").performClick()
        fill(1, 9, 1446)
        rule.onNodeWithTag("search_go").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("back_to_today")).fetchSemanticsNodes().isNotEmpty() }
        // The device may hold a newer synced calendar than the bundled one, so the shown day is checked by its own Hijri date.
        expectExactly("hijri", "1 ${ArabicFormat.hijriMonthName(9)} 1446")
    }

    @Test
    fun badDateKeepsTheDialogAndShowsTheReason() {
        open()
        fill(31, 4, 2026)
        rule.onNodeWithTag("search_go").performClick()
        waitForError(R.string.search_error_day)
        rule.onNodeWithTag("search_go").assertIsDisplayed()
    }

    @Test
    fun yearOnlyOpensTheYearTable() {
        open()
        fill(0, 0, 2030)
        rule.onNodeWithTag("search_go").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("year_title")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("year_title").assertTextContains("${ArabicFormat.gregorianMonthName(1)} 2030")
    }

    @Test
    fun theSearchButtonIsInTheYearTabNotOnTheHomeScreen() {
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("gregorian")).fetchSemanticsNodes().isNotEmpty() }
        check(rule.onAllNodes(hasTestTag("search_open")).fetchSemanticsNodes().isEmpty()) { "the home screen still has the search button" }
        rule.onNodeWithTag("tab_YEAR").performClick()
        rule.waitUntilShowingScreen(UI_WAIT_MS) { rule.onAllNodes(hasTestTag("search_open")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theListsShowTheChosenValuesAndDayWithoutMonthIsRefused() {
        open()
        pick("search_day", 7)
        expectExactly("search_day_shown", "7")
        pick("search_year", 2031)
        expectExactly("search_year_shown", "2031")
        rule.onNodeWithTag("search_go").performClick()
        waitForError(R.string.search_error_day_without_month)
    }

    @Test
    fun dashPutsTheDayBackToNothing() {
        open()
        pick("search_day", 7)
        expectExactly("search_day_shown", "7")
        pick("search_day", 0)
        expectExactly("search_day_shown", string(R.string.search_none))
    }

    @Test
    fun switchingToHijriKeepsNoDayThatListDoesNotHaveAndShowsHijriYears() {
        open()
        pick("search_day", 31)
        rule.onNodeWithTag("search_hijri").performClick()
        expectExactly("search_day_shown", string(R.string.search_none))
        val year = rule.onNodeWithTag("search_year_shown", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("").toInt()
        check(year in 1369..1525) { "the Hijri year shown is $year, not a year of 1950 to 2100 (about 1369 to 1524)" }
        rule.onNodeWithTag("search_gregorian").performClick()
        val gregorian = rule.onNodeWithTag("search_year_shown", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("").toInt()
        check(gregorian in 1950..2100) { "the Gregorian year is $gregorian, not inside 1950 to 2100" }
    }

    @Test
    fun aListOpensWithTheChosenValueInView() {
        open()
        val year = rule.onNodeWithTag("search_year_shown", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("")
        rule.onNodeWithTag("search_year").performClick()
        // Without scrolling by the test: the menu itself must open at the chosen year (a list of 151 years).
        // The scroll happens after the menu is measured, so polling until the chosen year is in view; the final check fails with the reason.
        rule.waitUntilShowingScreen(UI_WAIT_MS) { runCatching { rule.onNodeWithTag("search_year_$year").assertIsDisplayed() }.isSuccess }
        rule.onNodeWithTag("search_year_$year").assertIsDisplayed()
    }
}
