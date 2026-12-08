package work.ahmedhatem.mawaqit.alerts

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertPlanner
import work.ahmedhatem.mawaqit.settings.SaveResult
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.settings.settingsStore

/**
 * The one place that plans the alarm. The receivers and the running app all come through here, one at a time, and each
 * reads what is saved inside the lock, so the last plan always comes from the latest saved rules and answers.
 */
object AlertPlanning {
    private val lock = Mutex()

    /**
     * [companions] are the alerts due together with the fired one; they are found before the alarm is set, so a failure to
     * set it does not lose them. [overdue] are alerts that never reached the user (see [AlertScheduler.overdue]); only a
     * catching-up plan fills it.
     */
    class Outcome(
        val settings: Settings,
        val firedStillWanted: Boolean,
        val companions: List<FiredAlert>,
        val plan: Result<Plan>,
        val overdue: List<FiredAlert> = emptyList(),
    )

    /**
     * The saved answers whose period has not ended at [now]. Those that ended are forgotten (DEC-066, DEC-067): this runs
     * when the app opens and at every planning, so no old answer outlives its period. If forgetting fails, the ended
     * answers are still left out of what is planned from, and the failure is reported; it is tried again at the next plan.
     */
    private suspend fun withoutEndedAnswers(alerts: AlertStore, settings: Settings, now: Instant): Set<Pair<LocalDate, Prayer>> {
        val saved = alerts.prayed.first()
        val ended = AlertPlanner.endedAnswers(saved, now, settings.place.latitude, settings.place.longitude)
        if (alerts.removeEnded(ended) != SaveResult.SAVED) Log.w("AlertPlanning", "Could not forget the answers whose period ended; they are tried again at the next plan")
        return saved - ended
    }

    /**
     * [catchUp] is true when the app starts or the phone says the alarm may have been lost (restart, update, clock or
     * exact-alarm change): alerts that fell due meanwhile are returned in [Outcome.overdue] and the caller shows them,
     * then calls [markHandled]. Any other plan (a rule, an answer or the city changed) leaves old alerts out: the moment
     * handled is moved to [now] at once. With nothing saved yet there is nothing older to show.
     */
    suspend fun run(context: Context, now: Instant, fired: FiredAlert?, catchUp: Boolean = false): Outcome = lock.withLock {
        val app = context.applicationContext
        val alerts = alertStore(app)
        val rules = alerts.rules.first().rules
        val settings = settingsStore(app).settings.first()
        val prayed = withoutEndedAnswers(alerts, settings, now)
        val handled = alerts.handledUntil.first()
        val scheduler = AlertScheduler(SystemAlarmBackend(app))
        val companions = fired?.let { scheduler.companionsOf(it, rules, settings, prayed, until = now) } ?: emptyList()
        val wanted = fired == null || !(scheduler.isAnswered(fired, prayed) || scheduler.isExpiredQuestion(fired, now))
        val overdue = if (fired == null && catchUp && handled != null) scheduler.overdue(rules, settings, prayed, handled, now) else emptyList()
        val planned = runCatching { scheduler.reschedule(rules, settings, prayed, now) }
        // Marked even when setting the alarm failed, or the next catch-up would show alerts this change meant to leave out.
        val marked = if (fired == null && (!catchUp || handled == null)) runCatching { check(alerts.markHandled(now) == SaveResult.SAVED) { "Could not save the handled moment" } } else Result.success(Unit)
        Outcome(settings, wanted, companions, if (planned.isFailure) planned else marked.fold({ planned }, { Result.failure(it) }), overdue)
    }

    /** Remembers that alerts up to [at] were handled. Called after they were shown, so a crash in between shows them again instead of losing them. */
    suspend fun markHandled(context: Context, at: Instant, onlyForward: Boolean = false): SaveResult =
        lock.withLock { alertStore(context.applicationContext).markHandled(at, onlyForward) }
}

/**
 * Plans the next alarm from what is saved on the phone. With [catchUp] it also shows the alerts that fell due while the
 * phone was off or the app stopped (at most [AlertScheduler.OVERDUE_MAX_HOURS] hours old, each gone at its own next prayer time).
 */
suspend fun rescheduleFromStores(context: Context, now: Instant = Instant.now(), catchUp: Boolean = false): Plan {
    val outcome = AlertPlanning.run(context, now, null, catchUp)
    var failure = outcome.plan.exceptionOrNull()
    if (catchUp) {
        // The answers are read again here: one may have been saved after planning, and its notifications were taken down already.
        val answered = runCatching { alertStore(context).prayed.first() }.onFailure { Log.w("AlertPlanning", "Could not read the answers before showing late alerts", it) }.getOrDefault(emptySet())
        for (a in outcome.overdue) {
            if (AlertScheduler.questionKey(a)?.let { it in answered } == true) continue
            // Planning and the lock may have taken a while: decide again at the moment of showing whether it is still worth showing.
            val shownAt = Instant.now()
            val at = Instant.ofEpochMilli(a.atMillis)
            // Whether to show it depends on its own time (so an expired one never comes back); it goes away at the next prayer after its own time, but stays at least the minimum visible time from now.
            if (!AlertScheduler.stillOverdue(at, outcome.settings, shownAt)) continue
            // A question whose period ended while we waited is not asked, even though its answer may have been forgotten meanwhile.
            if (AlertScheduler(SystemAlarmBackend(context.applicationContext)).isExpiredQuestion(a, shownAt)) continue
            if (!AlertNotifications.show(context, a, shownAt, AlertScheduler.overdueExpiry(at, shownAt, outcome.settings))) Log.w("AlertPlanning", "Notifications are not allowed; late alert ${a.ruleId} not shown")
        }
        takeDownAnswered(context, outcome.overdue)
        if (failure == null && AlertPlanning.markHandled(context, now) != SaveResult.SAVED) failure = IllegalStateException("Could not save the handled moment")
    }
    failure?.let { throw it }
    return outcome.plan.getOrThrow()
}

/**
 * An "I prayed" button may have saved its answer while [shown] were being shown (and taken down what was there then):
 * look at the answers again and take down what is already answered.
 */
private suspend fun takeDownAnswered(context: Context, shown: List<FiredAlert>) {
    runCatching {
        val answers = alertStore(context).prayed.first()
        for (a in shown) if (AlertScheduler.questionKey(a)?.let { it in answers } == true) AlertNotifications.cancelGroupExcept(context, AlertScheduler.groupKey(a), null)
    }.onFailure { Log.w("AlertPlanning", "Could not look at the answers again after showing", it) }
}

/**
 * The alarm went off: plan the next one first (so a failure while showing cannot stop the chain), then show this one and
 * the other alerts that are due (same minute, or fell due while the alarm was late). If planning fails the alerts are
 * still shown, and then the failure is thrown (not hidden), so a problem in planning never costs a prayer's notification.
 */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SystemAlarmBackend.ACTION_FIRE) return
        val alert = FiredAlert.fromMap(
            listOf(FiredAlert.ID, FiredAlert.KIND, FiredAlert.TARGET, FiredAlert.ROLE, FiredAlert.OFFSET, FiredAlert.QUESTION, FiredAlert.AT)
                .associateWith { intent.getStringExtra(it) },
        )
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val now = Instant.now()
                val from = maxOf(now, alert?.let { Instant.ofEpochMilli(it.atMillis) } ?: Instant.EPOCH)
                val outcome = runCatching { AlertPlanning.run(context, from, alert) }
                if (alert == null) Log.w(TAG, "Alarm fired with a damaged alert; nothing shown")
                // `from` is only where planning starts. The words and the expiry count from the moment of showing, which is
                // after planning (it waited for the lock and read the stores). Each notification goes away at the next prayer
                // time (never sooner than the minimum); if the saved settings could not be read, the default place is used.
                val shownAt = Instant.now()
                val expiresAt = AlertScheduler.expiryAfter(shownAt, outcome.getOrNull()?.settings ?: Settings())
                // The fired alert is dropped only when the saved answers say its question was already answered.
                val firedToShow = alert.takeIf { outcome.getOrNull()?.firedStillWanted ?: true }
                // One notification per question: a companion may repeat the very question the fired alert asks (another rule, same minute).
                val scheduler = AlertScheduler(SystemAlarmBackend(context.applicationContext))
                // Decided again at the moment of showing: a question whose period ended while planning waited is not asked.
                // The expired ones are left out before the choice, so an expired alarm cannot take the place of a companion that is still valid.
                val toShow = AlertScheduler.latestOfEachQuestion(
                    (listOfNotNull(firedToShow) + (outcome.getOrNull()?.companions ?: emptyList())).filterNot { scheduler.isExpiredQuestion(it, shownAt) },
                )
                for (a in toShow) {
                    if (!AlertNotifications.show(context, a, shownAt, expiresAt)) Log.w(TAG, "Notifications are not allowed; alert ${a.ruleId} not shown")
                }
                // An "I prayed" button may have saved its answer while these were being shown (and taken down what was there then):
                // look at the answers again and take down what is already answered.
                takeDownAnswered(context, toShow)
                // The alerts are shown; now remember it, so the next catch-up does not show them again.
                val marked = runCatching { check(AlertPlanning.markHandled(context, from, onlyForward = true) == SaveResult.SAVED) { "Could not save the handled moment" } }
                (outcome.exceptionOrNull() ?: outcome.getOrNull()?.plan?.exceptionOrNull() ?: marked.exceptionOrNull())?.let { throw it }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "AlertReceiver"
    }
}

/** The phone restarted, the app was updated, the clock or time zone changed, or exact alarms were allowed: the pending alarm is gone or wrong, plan again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    rescheduleFromStores(context, catchUp = true)
                } finally {
                    // The widgets' alarm is lost the same way: set it again even when the alert recovery fails.
                    work.ahmedhatem.mawaqit.widget.WidgetUpdater.refresh(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // Sent when the user allows exact alarms: an approximate alarm set meanwhile is replaced by an exact one.
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
