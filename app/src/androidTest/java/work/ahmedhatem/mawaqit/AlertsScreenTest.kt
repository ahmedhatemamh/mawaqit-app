package work.ahmedhatem.mawaqit

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.alerts.alertStore

/** The alerts tab (DEC-071, DEC-072): everything starts off, a switch makes the rules, the minutes change them. */
@RunWith(AndroidJUnit4::class)
class AlertsScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = alertStore(context)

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
        runBlocking { store.save(emptyList()) }
    }

    @After
    fun clear() = runBlocking {
        store.save(emptyList())
        Unit
    }

    private fun savedRules() = runBlocking { store.rules.first().rules }

    @Test
    fun everythingStartsOffThenASwitchSavesRulesAndMinutesChangeThem() {
        rule.onNodeWithTag("tab_ALERTS").performClick()
        rule.eventually { rule.onNodeWithTag("alert_switch_ASR").performScrollTo().assertIsOff() }
        assertEquals(emptyList<String>(), savedRules().map { it.id })

        rule.onNodeWithTag("alert_switch_ASR").performClick()
        rule.eventually { rule.onNodeWithTag("alert_switch_ASR").assertIsOn() }
        rule.eventually { assertEquals(listOf("prayer-ASR-before", "prayer-ASR-at"), savedRules().map { it.id }) }
        assertEquals(listOf(-15, 0), savedRules().map { it.offsetMinutes })

        rule.eventually { rule.onNodeWithTag("alert_minutes_ASR_30").performScrollTo().performClick() }
        rule.eventually { assertEquals(listOf(-30, 0), savedRules().map { it.offsetMinutes }) }

        rule.onNodeWithTag("alert_switch_ASR").performClick()
        rule.eventually { assertEquals(emptyList<String>(), savedRules().map { it.id }) }
    }

    @Test
    fun fajrAlsoMakesTheQuestionBeforeSunrise() {
        rule.onNodeWithTag("tab_ALERTS").performClick()
        rule.eventually { rule.onNodeWithTag("alert_switch_FAJR").performScrollTo().performClick() }
        rule.eventually { assertEquals(3, savedRules().size) }
        assertEquals(true, savedRules().any { it.id == "prayer-FAJR-sunrise" })
    }
}
