package work.ahmedhatem.mawaqit.alerts

import android.Manifest
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import work.ahmedhatem.mawaqit.alerts.window.SilentBuzz
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.UI_WAIT_MS
import work.ahmedhatem.mawaqit.alerts.window.FiredWindowAlert
import work.ahmedhatem.mawaqit.alerts.window.SystemWindowAlarmBackend
import work.ahmedhatem.mawaqit.alerts.window.WindowAlarmReceiver
import work.ahmedhatem.mawaqit.alerts.window.WindowButton
import work.ahmedhatem.mawaqit.alerts.window.Playback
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
    fun whileTheAppPlaysTheNotificationMakesNoSoundOfItsOwn() {
        var asked: Playback? = null
        assertTrue(WindowNotifications.show(context, alert, Instant.ofEpochMilli(now), flash = true) { _, _, p -> asked = p; true })
        assertTrue("nothing to play", asked?.flash == true)
        assertTrue("not shown", waitFor { shown().size == 1 })
        val id = WindowNotifications.liveChannelOf(alert.side)
        assertEquals(id, shown().single().notification.channelId)
        assertEquals(null, notifications.getNotificationChannel(id).sound)
    }

    @Test
    fun eachSideHasItsOwnLoudChannelAndTheNotificationHasThreeButtons() {
        // The path of a phone that refuses the player: the channel rings by itself.
        assertTrue(WindowNotifications.show(context, alert, Instant.ofEpochMilli(now), play = { _, _, _ -> false }))
        for (id in listOf(WindowNotifications.AFTER_CHANNEL, WindowNotifications.BEFORE_CHANNEL)) {
            assertEquals(NotificationManager.IMPORTANCE_HIGH, notifications.getNotificationChannel(id).importance)
        }
        assertTrue("not shown", waitFor { shown().size == 1 })
        val notification = shown().single().notification
        assertEquals(WindowNotifications.BEFORE_CHANNEL, notification.channelId)
        assertEquals(listOf("صليت", "لم أصلِّ", "إلغاء"), notification.actions.map { it.title.toString() })
    }

    @Test
    fun theAdhanChannelPlaysTheRecordingAsANotificationSound() {
        WindowNotifications.createChannels(context)
        val channel = notifications.getNotificationChannel(WindowNotifications.ADHAN_CHANNEL)
        assertEquals(WindowNotifications.adhanSound(context), channel.sound)
        assertEquals(AudioAttributes.USAGE_NOTIFICATION, channel.audioAttributes.usage)
        context.contentResolver.openAssetFileDescriptor(channel.sound, "r")!!.use { assertTrue(it.length > 1_000_000) }
    }

    @Test
    fun onSilentTheAppAsksForTheVibrationItself() {
        // Whether the motor really moves can only be felt on a phone; here: the call is reached without a missing permission.
        WindowNotifications.createChannels(context)
        val channel = WindowNotifications.ADHAN_CHANNEL
        assertTrue(SilentBuzz.buzz(context, channel, AudioManager.RINGER_MODE_SILENT))
        assertFalse(SilentBuzz.buzz(context, channel, AudioManager.RINGER_MODE_VIBRATE))
        assertFalse(SilentBuzz.buzz(context, "no_such_channel", AudioManager.RINGER_MODE_SILENT))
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

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().readText()

    /**
     * Whether an alarm dump lists a pending alarm of ours. The action also shows up in statistics and removal history, so
     * a line only counts under a "pending alarms" heading (headings are found by indentation).
     */
    private fun listsPendingAlarm(dump: String): Boolean {
        val chain = mutableListOf<Pair<Int, String>>()
        for (line in dump.lines()) {
            if (line.isBlank()) continue
            val indent = line.length - line.trimStart().length
            while (chain.isNotEmpty() && chain.last().first >= indent) chain.removeAt(chain.size - 1)
            if (line.contains(WindowAlarmReceiver.ACTION) && chain.any { PENDING_HEADING.containsMatchIn(it.second) }) return true
            chain += indent to line.trim()
        }
        return false
    }

    private fun ourAlarmPending() = listsPendingAlarm(shell("dumpsys alarm"))

    @Test
    fun onlyThePendingSectionOfTheDumpCounts() {
        val ours = WindowAlarmReceiver.ACTION
        assertTrue(listsPendingAlarm("  3 pending alarms: \n    RTC_WAKEUP #0: Alarm{1}\n      tag=*walarm*:$ours"))
        assertFalse(listsPendingAlarm("  0 pending alarms: \n  Alarm Stats:\n    u0a1:app\n      1 wakes: *walarm*:$ours"))
        assertFalse(listsPendingAlarm("  Removal history:\n    u0a1:\n      #1 [Reason=alarm_cancelled] $ours"))
    }

    @Test
    fun theAlarmClockHoldsOneAlarmUntilItIsCancelled() {
        val backend = SystemWindowAlarmBackend(context)
        backend.cancel()
        assertFalse("no alarm of ours before the test", ourAlarmPending())
        val exact = backend.schedule(alert, Instant.now().plus(Duration.ofHours(2)))
        // Android 12 and later: exact only when the user allowed it. Either way an alarm is pending.
        assertEquals(ExactAlarms.allowed(context), exact)
        assertTrue("the alarm is pending", ourAlarmPending())
        backend.cancel()
        assertFalse("the alarm is gone after cancel", ourAlarmPending())
    }

    @Test
    fun aPlanAgainAlarmWithoutAnAlertIsPending() {
        val backend = SystemWindowAlarmBackend(context)
        backend.schedule(null, Instant.now().plus(Duration.ofHours(2)), 1)
        assertTrue("the alarm is pending", ourAlarmPending())
        backend.cancel()
        assertFalse("the alarm is gone after cancel", ourAlarmPending())
    }

    private companion object {
        val PENDING_HEADING = Regex("[0-9]+ pending alarms|Pending alarm batches", RegexOption.IGNORE_CASE)
    }
}
