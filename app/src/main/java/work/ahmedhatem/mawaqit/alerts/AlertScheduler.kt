package work.ahmedhatem.mawaqit.alerts

import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.AlertRule
import work.ahmedhatem.mawaqit.engine.alerts.AlertTarget
import work.ahmedhatem.mawaqit.engine.alerts.Occurrence
import work.ahmedhatem.mawaqit.settings.Settings

/** The phone's alarm clock, as far as the scheduler needs it. One alarm is pending at any time. */
interface AlarmBackend {
    /** Sets the one pending alarm (replacing any other). True when it is exact, false when the phone only allows an approximate time. */
    fun schedule(alert: FiredAlert, at: Instant): Boolean

    fun cancel()
}

sealed interface Plan {
    /** No alert is due in the planner's look-ahead: no alarm is pending. */
    data object None : Plan

    data class Scheduled(val occurrence: Occurrence, val exact: Boolean) : Plan
}

/**
 * Keeps exactly one alarm pending: the next alert. When it fires, the receiver shows it and plans the next one, so the
 * list never has to be larger than one and a change of rules, city or answers just plans again.
 */
class AlertScheduler(private val backend: AlarmBackend) {
    fun reschedule(
        rules: List<AlertRule>,
        settings: Settings,
        prayed: Set<Pair<LocalDate, Prayer>>,
        now: Instant,
    ): Plan {
        val next = nextOccurrence(rules, settings, prayed, now, AlertPlanner.DEFAULT_MAX_DAYS)
            // A one-day or date-range rule can start further ahead than the usual look-ahead; nothing else would plan it later.
            ?: nextOccurrence(rules, settings, prayed, now, FAR_LOOK_AHEAD_DAYS)
        if (next == null) {
            backend.cancel()
            return Plan.None
        }
        return Plan.Scheduled(next, backend.schedule(FiredAlert.of(next), next.at))
    }

    /**
     * The other alerts due together with [fired]: those at its minute, and (when the alarm came late) those that fell
     * due before [until], the moment it was delivered, since the one alarm clock entry could not tell about them.
     * Answers given since then are respected, and so are ended periods: a question whose period ended by [until] is left out.
     */
    fun companionsOf(
        fired: FiredAlert,
        rules: List<AlertRule>,
        settings: Settings,
        prayed: Set<Pair<LocalDate, Prayer>>,
        until: Instant = Instant.ofEpochMilli(fired.atMillis),
    ): List<FiredAlert> {
        val at = Instant.ofEpochMilli(fired.atMillis)
        return AlertPlanner.upcoming(
            rules, at.minusSeconds(1), MAX_SIMULTANEOUS, settings.place.latitude, settings.place.longitude,
            settings.makruhMinutes, prayed, NEAR_LOOK_AHEAD_DAYS, expiredBefore = maxOf(at, until),
        ).filter { it.at <= maxOf(at, until) && !(it.ruleId == fired.ruleId && it.target == fired.target) }.map { FiredAlert.of(it) }
            .let { latestOfEachQuestion(it) }
    }

    /**
     * Alerts that fell due after [handledUntil] and up to [now] but never reached the user (the phone was off or the app
     * was stopped), for planning that catches up. Only those no older than [OVERDUE_MAX_HOURS] hours and not past
     * their own expiry (the next prayer time after them, see [expiryAfter]) are returned, earliest first, so old
     * notifications cannot pile up. Answers already given are respected.
     */
    fun overdue(
        rules: List<AlertRule>,
        settings: Settings,
        prayed: Set<Pair<LocalDate, Prayer>>,
        handledUntil: Instant,
        now: Instant,
    ): List<FiredAlert> {
        // One millisecond earlier, because the planner starts strictly after `from`: an alert exactly at the age limit still counts.
        val from = maxOf(handledUntil, now.minusSeconds(OVERDUE_MAX_HOURS * 3600).minusMillis(1))
        if (from >= now) return emptyList()
        return AlertPlanner.upcoming(
            rules, from, MAX_SIMULTANEOUS, settings.place.latitude, settings.place.longitude,
            settings.makruhMinutes, prayed, NEAR_LOOK_AHEAD_DAYS, expiredBefore = now,
        ).filter { stillOverdue(it.at, settings, now) }.map { FiredAlert.of(it) }.let { latestOfEachQuestion(it) }
    }


    /** True when the user already answered "I prayed" for the question [fired] asks, so it must not be shown (the answer may arrive after the alarm was set). */
    fun isAnswered(fired: FiredAlert, prayed: Set<Pair<LocalDate, Prayer>>): Boolean = questionKey(fired)?.let { it in prayed } ?: false

    /** True when [fired] asks a question whose period had already ended at [now]: its answer is forgotten by then, and asking it is too late (DEC-066). */
    fun isExpiredQuestion(fired: FiredAlert, now: Instant): Boolean = fired.question != null && fired.targetAtMillis <= now.toEpochMilli()

    private fun nextOccurrence(rules: List<AlertRule>, settings: Settings, prayed: Set<Pair<LocalDate, Prayer>>, now: Instant, maxDays: Int) =
        AlertPlanner.upcoming(
            rules, now, 1, settings.place.latitude, settings.place.longitude, settings.makruhMinutes, prayed, maxDays,
        ).firstOrNull()

    companion object {
        /** The (day, prayer) an alarm's "did you pray?" is about: what "I prayed" saves. Null for an alert with no question. */
        fun questionKey(fired: FiredAlert): Pair<LocalDate, Prayer>? {
            val question = fired.question ?: return null
            val date = EgyptClock.localDateTime(Instant.ofEpochMilli(fired.targetAtMillis)).toLocalDate()
            val questionDate = if (fired.target == AlertTarget.FAJR) date.minusDays(1) else date
            return questionDate to AlertPlanner.questionPrayer(question)
        }

        /**
         * What a notification is filed under: every alert that asks the same question (the repeats of one rule and the other
         * rules asking it too) shares the question's key, so one answer takes all of them down; any other alert is its own.
         */
        fun groupKey(fired: FiredAlert): String =
            questionKey(fired)?.let { (date, prayer) -> "q|$date|${prayer.name}" } ?: "${fired.ruleId}|${fired.target.name}|${fired.targetAtMillis}"

        /** Of the repeats of one question only the latest is kept, so a late phone shows it once. */
        fun latestOfEachQuestion(alerts: List<FiredAlert>): List<FiredAlert> =
            alerts.groupBy { groupKey(it) }.map { (_, repeats) -> repeats.maxBy { it.atMillis } }.sortedBy { it.atMillis }

        /** When a late alert shown at [shownAt] disappears: at the next prayer time after its own time, but never sooner than [MIN_VISIBLE_MINUTES] after it is shown. */
        fun overdueExpiry(at: Instant, shownAt: Instant, settings: Settings): Instant =
            maxOf(expiryAfter(at, settings), shownAt.plusSeconds(MIN_VISIBLE_MINUTES * 60))

        /** True when an alert due at [at] may still be shown at [now]: already due, at most [OVERDUE_MAX_HOURS] hours old, and before its own expiry. Checked again at the moment of showing. */
        fun stillOverdue(at: Instant, settings: Settings, now: Instant): Boolean =
            at <= now && !at.isBefore(now.minusSeconds(OVERDUE_MAX_HOURS * 3600)) && expiryAfter(at, settings) > now

        /** A shown alert stays at least this long, even when the next prayer is very near. */
        const val MIN_VISIBLE_MINUTES = 15L

        /** An alert shown at [shownAt] disappears at the next prayer time, but not before [MIN_VISIBLE_MINUTES]. */
        fun expiryAfter(shownAt: Instant, settings: Settings): Instant = maxOf(
            AlertPlanner.nextDailyTimeAfter(shownAt, settings.place.latitude, settings.place.longitude),
            shownAt.plusSeconds(MIN_VISIBLE_MINUTES * 60),
        )

        /** An alert that never reached the user is shown late only when it fell due at most this many hours ago. */
        const val OVERDUE_MAX_HOURS = 2L

        private const val FAR_LOOK_AHEAD_DAYS = 400
        private const val NEAR_LOOK_AHEAD_DAYS = 2

        /**
         * More than the planner can find in a window of a few hours: at most 3 alarms per side for each of the 7 times, each
         * asking again every minute for up to 180 minutes. The planner stops early, so a large number costs nothing.
         */
        private const val MAX_SIMULTANEOUS = 5_000
    }
}
