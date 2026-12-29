package work.ahmedhatem.mawaqit.alerts.window

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.Duration
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.ahmedhatem.mawaqit.alerts.ExactAlarms
import work.ahmedhatem.mawaqit.settings.SaveResult
import work.ahmedhatem.mawaqit.settings.settingsStore

class SystemWindowAlarmBackend(private val context: Context) : WindowAlarmBackend {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override fun schedule(alert: FiredWindowAlert, at: Instant): Boolean = schedule(alert, at, 0)

    /** With no [alert] the alarm only asks for planning again, after the pending one was lost. */
    fun schedule(alert: FiredWindowAlert?, at: Instant, attempt: Int): Boolean {
        val intent = baseIntent().putExtra(WindowAlarmReceiver.EXTRA_ATTEMPT, attempt)
        alert?.toMap()?.forEach { (key, value) -> intent.putExtra(key, value) }
        if (alert == null) intent.putExtra(WindowAlarmReceiver.EXTRA_LOST, true)
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (ExactAlarms.allowed(context)) {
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
     *
     * [lost] means the pending alarm is gone or wrong (restart, clock change). When the saved data cannot be read, the
     * [fired] alarm, or for a lost one a plain "plan again" alarm, is set for later (try number [attempt] + 1) and the
     * error is passed on. This is done under the lock, so it can never replace the alarm of a later, successful plan.
     */
    suspend fun run(
        context: Context,
        fired: FiredWindowAlert? = null,
        catchUp: Boolean = false,
        now: Instant? = null,
        attempt: Int = 0,
        lost: Boolean = false,
    ): FiredWindowAlert? = lock.withLock {
        // Read after the lock is held: a run that waited must not show a window that ended meanwhile.
        val at = now ?: Instant.now()
        try {
            plan(context, fired, catchUp, at)
        } catch (e: IOException) {
            if ((fired != null || lost) && retry(context, fired, attempt, at)) Log.w(TAG, "Planning failed; trying again later")
            throw e
        }
    }

    /**
     * Saves what [button] means, takes down what it answers and plans again, all under the same lock as [run]: a ring
     * being planned at the same moment cannot come back after the answer. Nothing is taken down when saving fails.
     */
    suspend fun answerAndPlan(context: Context, alert: FiredWindowAlert, button: WindowButton): SaveResult = lock.withLock {
        val app = context.applicationContext
        val store = windowAlertStore(app)
        val settings = store.read().settings
        val result = answer(store, settings, alert, button)
        if (result == SaveResult.SAVED) {
            WindowNotifications.cancelAnswered(app, alert, button, settings.isSeries(alert))
            if (button != WindowButton.NOT_YET) plan(app, null, false, Instant.now())
        }
        result
    }

    /** Planning failed: rings the same alert (or asks to plan) again later, a few times (see [retryDelay]). */
    private fun retry(context: Context, alert: FiredWindowAlert?, attempt: Int, now: Instant): Boolean {
        val delay = retryDelay(attempt) ?: return false
        SystemWindowAlarmBackend(context.applicationContext).schedule(alert, now.plus(delay), attempt + 1)
        return true
    }

    /** How long to wait before try number [attempt] + 1; null when enough were made. */
    fun retryDelay(attempt: Int): Duration? = if (attempt in 0 until MAX_RETRIES) Duration.ofMinutes(1L shl attempt) else null

    private const val MAX_RETRIES = 4

    private suspend fun plan(context: Context, fired: FiredWindowAlert?, catchUp: Boolean, now: Instant): FiredWindowAlert? {
        val app = context.applicationContext
        val store = windowAlertStore(app)
        val saved = store.read()
        val place = settingsStore(app).readNow().place
        // An alarm may be delivered a little before its time: its own moment counts as reached.
        val reached = maxOf(now, fired?.at ?: now)
        val since = when {
            fired != null -> fired.at.minusMillis(1)
            catchUp -> saved.handledUntil
            else -> null
        }
        if (since != null) {
            val due = WindowScheduler.due(saved.settings, saved.state, place, since, reached)
            if (due != null && !WindowNotifications.show(app, due, now, flash = due.side in saved.settings.flash, sound = saved.settings.sounds[due.side])) Log.w(TAG, "Notifications are not allowed; ${due.tag} not shown")
        }
        val next = WindowScheduler(SystemWindowAlarmBackend(app)).reschedule(saved.settings, saved.state, place, reached)
        val marked = store.markHandled(reached)
        if (marked != SaveResult.SAVED || store.forgetBefore(WindowScheduler.today(now)) != SaveResult.SAVED) Log.w(TAG, "Could not save after planning")
        return next
    }
}
