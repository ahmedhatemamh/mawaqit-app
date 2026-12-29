package work.ahmedhatem.mawaqit.alerts.window

import java.time.Duration
import java.time.Instant
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlert
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertState
import work.ahmedhatem.mawaqit.settings.Place

/** The phone's alarm clock for the window alerts: one alarm pending at any time. */
interface WindowAlarmBackend {
    /** Replaces the pending alarm. True when it is exact. */
    fun schedule(alert: FiredWindowAlert, at: Instant): Boolean

    fun cancel()
}

class WindowScheduler(private val backend: WindowAlarmBackend) {
    /** Sets the alarm for the next alert after [now], or cancels it when nothing is on. Returns the alert planned. */
    fun reschedule(settings: WindowAlertSettings, state: WindowAlertState, place: Place, now: Instant): FiredWindowAlert? {
        val next = WindowAlertPlanner.upcoming(now, 1, settings, state, place.latitude, place.longitude)
            .firstOrNull()?.let(FiredWindowAlert::of)
        if (next == null) backend.cancel() else backend.schedule(next, next.at)
        return next
    }

    companion object {
        /**
         * The alert to show now among those due after [since] and up to [now]: the latest one whose window is still open
         * (DEC-146, 3أ). Windows do not overlap, so there is never more than one.
         */
        fun due(settings: WindowAlertSettings, state: WindowAlertState, place: Place, since: Instant, now: Instant): FiredWindowAlert? {
            // No window is longer than a day, so nothing older than that can still be open.
            val from = maxOf(since, now.minus(Duration.ofDays(1)))
            if (from >= now) return null
            // Start of the earliest day that can matter, so every alert up to now is in the list.
            return WindowAlertPlanner.upcoming(from, MAX_PER_DAY, settings, state, place.latitude, place.longitude, maxDays = 2)
                .lastOrNull { it.at <= now && it.windowEnd > now && !tooLate(it, now) }
                ?.let(FiredWindowAlert::of)
        }

        /** An adhan heard long after its time would mislead, so a late one is dropped (a restart, a phone that was off). */
        private fun tooLate(alert: WindowAlert, now: Instant) =
            alert.side == AlertSide.ADHAN && Duration.between(alert.at, now) > LATE_ADHAN

        private val LATE_ADHAN: Duration = Duration.ofMinutes(10)

        fun today(now: Instant) = EgyptClock.localDateTime(now).toLocalDate()

        /** More than one day can hold: five windows, each at most one ring a minute. */
        private const val MAX_PER_DAY = 10_000
    }
}
