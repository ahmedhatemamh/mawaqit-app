package work.ahmedhatem.mawaqit.alerts

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.UI_WAIT_MS
import work.ahmedhatem.mawaqit.alerts.window.FiredWindowAlert
import work.ahmedhatem.mawaqit.alerts.window.WindowButton
import work.ahmedhatem.mawaqit.alerts.window.WindowNotifications
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/** The notification of a window alert as a real phone shows it. */
@RunWith(AndroidJUnit4::class)
class WindowAlertsOnDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val now = System.currentTimeMillis()
    private val alert = FiredWindowAlert(
        AlertPrayer.ASR, LocalDate.of(2026, 6, 1), AlertSide.BEFORE, now, now + 3_600_000, now + 1_800_000,
    )

    @Before
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After
    fun clean() = WindowNotifications.cancel(context, alert.tag)

    private fun shown() = notifications.activeNotifications.filter { it.tag == alert.tag }

    private fun waitFor(condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + UI_WAIT_MS
        while (System.currentTimeMillis() < end) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    @Test
    fun eachSideHasItsOwnLoudChannelAndTheNotificationHasThreeButtons() {
        assertTrue(WindowNotifications.show(context, alert, Instant.ofEpochMilli(now)))
        for (id in listOf(WindowNotifications.AFTER_CHANNEL, WindowNotifications.BEFORE_CHANNEL)) {
            assertEquals(NotificationManager.IMPORTANCE_HIGH, notifications.getNotificationChannel(id).importance)
        }
        assertTrue("not shown", waitFor { shown().size == 1 })
        val notification = shown().single().notification
        assertEquals(WindowNotifications.BEFORE_CHANNEL, notification.channelId)
        assertEquals(listOf("صليت", "لم أصلِّ", "إلغاء"), notification.actions.map { it.title.toString() })
    }

    private fun post(ring: FiredWindowAlert) {
        assertTrue(WindowNotifications.show(context, ring, Instant.ofEpochMilli(now)))
        assertTrue("not shown", waitFor { shown().map { it.id } == listOf(ring.notificationId) })
    }

    private fun assertStays() {
        Thread.sleep(1_000)
        assertEquals(1, shown().size)
    }

    @Test
    fun notYetRemovesTheTappedRing() {
        post(alert)
        WindowNotifications.cancelAnswered(context, alert, WindowButton.NOT_YET, series = true)
        assertTrue("still shown", waitFor { shown().isEmpty() })
    }

    @Test
    fun stoppingASeriesAlsoRemovesANewerRingOfTheSameSideOnly() {
        post(alert.copy(atMillis = now + 1))
        WindowNotifications.cancelAnswered(context, alert, WindowButton.CANCEL, series = true)
        assertTrue("still shown", waitFor { shown().isEmpty() })
        post(alert.copy(side = AlertSide.AFTER, atMillis = now + 2))
        WindowNotifications.cancelAnswered(context, alert, WindowButton.CANCEL, series = true)
        assertStays()
    }

    @Test
    fun aLateAnswerLeavesTheNewerRingAndPrayedRemovesAll() {
        val newer = alert.copy(atMillis = now + 1)
        assertTrue(WindowNotifications.show(context, newer, Instant.ofEpochMilli(now)))
        assertTrue("not shown", waitFor { shown().size == 1 })
        WindowNotifications.cancelAnswered(context, alert, WindowButton.NOT_YET, series = true)
        Thread.sleep(1_000)
        assertEquals(1, shown().size)
        WindowNotifications.cancelAnswered(context, alert, WindowButton.PRAYED, series = false)
        assertTrue("still shown", waitFor { shown().isEmpty() })
    }
}
