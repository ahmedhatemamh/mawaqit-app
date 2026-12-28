package work.ahmedhatem.mawaqit.alerts.window

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.ahmedhatem.mawaqit.alerts.SystemAlarmBackend
import work.ahmedhatem.mawaqit.settings.SaveResult
import work.ahmedhatem.mawaqit.settings.settingsStore

class SystemWindowAlarmBackend(private val context: Context) : WindowAlarmBackend {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override fun schedule(alert: FiredWindowAlert, at: Instant): Boolean {
        val intent = baseIntent()
        alert.toMap().forEach { (key, value) -> intent.putExtra(key, value) }
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (SystemAlarmBackend.canScheduleExact(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
                return true
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm refused, using an approximate one", e)
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
        return false
    }

    override fun cancel() {
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, baseIntent(), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pending?.let { alarms.cancel(it); it.cancel() }
    }

    private fun baseIntent() = Intent(context, WindowAlarmReceiver::class.java).setAction(WindowAlarmReceiver.ACTION)

    private companion object {
        const val REQUEST_CODE = 2
        const val TAG = "WindowAlarm"
    }
}

/** The one place that plans the window alarm and shows what is due, one caller at a time. */
object WindowPlanning {
    private const val TAG = "WindowPlanning"
    private val lock = Mutex()

    /**
     * Shows the alert that is due (if its window is still open), then sets the next alarm. [fired] is the alarm that went
     * off; null means the app is catching up (restart, update, clock change) or the settings or answers changed.
     * [catchUp] false never shows anything late.
     */
    suspend fun run(context: Context, fired: FiredWindowAlert? = null, catchUp: Boolean = false, now: Instant = Instant.now()): FiredWindowAlert? = lock.withLock {
        val app = context.applicationContext
        val store = windowAlertStore(app)
        val saved = store.read()
        val place = settingsStore(app).settings.first().place
        // An alarm may be delivered a little before its time: its own moment counts as reached.
        val reached = maxOf(now, fired?.at ?: now)
        val since = when {
            fired != null -> fired.at.minusMillis(1)
            catchUp -> saved.handledUntil
            else -> null
        }
        if (since != null) {
            val due = WindowScheduler.due(saved.settings, saved.state, place, since, reached)
            if (due != null && !WindowNotifications.show(app, due, now)) Log.w(TAG, "Notifications are not allowed; ${due.tag} not shown")
        }
        val next = WindowScheduler(SystemWindowAlarmBackend(app)).reschedule(saved.settings, saved.state, place, reached)
        val marked = store.markHandled(reached)
        if (marked != SaveResult.SAVED || store.forgetBefore(WindowScheduler.today(now)) != SaveResult.SAVED) Log.w(TAG, "Could not save after planning")
        next
    }
}
