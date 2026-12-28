package work.ahmedhatem.mawaqit

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.alerts.window.windowAlertStore
import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings

/** The alerts tab (DEC-148): everything starts off, a switch and the chips are saved at once. */
@RunWith(AndroidJUnit4::class)
class AlertsScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = windowAlertStore(context)

    @Before
    fun allowAndClear() {
        // So no system dialog or settings page covers the app while the test turns a switch on.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        // Reading the output waits until the command has finished.
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow"),
        ).bufferedReader().readText()
        runBlocking { store.saveSettings(WindowAlertSettings()) }
    }

    @After
    fun clear() = runBlocking {
        store.saveSettings(WindowAlertSettings())
        Unit
    }

    private fun saved() = runBlocking { store.read().settings }

    private fun tap(tag: String) = rule.eventually { rule.onNodeWithTag(tag).performScrollTo().performClick() }

    @Test
    fun everythingStartsOffThenSwitchChipsNumberAndRepeatAreSaved() {
        rule.onNodeWithTag("tab_ALERTS").performClick()
        rule.eventually { rule.onNodeWithTag("switch_AFTER_ALL").performScrollTo().assertIsOff() }
        assertEquals(WindowAlertSettings(), saved())

        tap("switch_AFTER_ALL")
        rule.eventually { rule.onNodeWithTag("switch_AFTER_ALL").assertIsOn() }
        rule.eventually { assertEquals(listOf(15), saved().after.all.values) }

        tap("repeat_AFTER_ALL")
        tap("interval_AFTER_ALL_10")
        rule.eventually { assertEquals(AlertGroup(listOf(15), repeat = true, intervalMinutes = 10), saved().after.all) }

        rule.eventually { rule.onNodeWithTag("custom_AFTER_ALL").performScrollTo().performTextInput("7") }
        tap("custom_AFTER_ALL_add")
        rule.eventually { assertEquals(AlertGroup(listOf(7, 15), intervalMinutes = 10), saved().after.all) }

        tap("switch_AFTER_ALL")
        rule.eventually { assertEquals(AlertGroup(), saved().after.all) }
    }

    @Test
    fun oneSettingEachShowsEveryPrayer() {
        rule.onNodeWithTag("tab_ALERTS").performClick()
        tap("same_BEFORE")
        tap("switch_BEFORE_ASR")
        rule.eventually { assertEquals(listOf(30), saved().before.byPrayer[AlertPrayer.ASR]?.values) }
        assertEquals(AlertGroup(), saved().before.byPrayer[AlertPrayer.FAJR])
    }
}
