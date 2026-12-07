package work.ahmedhatem.mawaqit.today

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

/** Where the moment sits between the time that has begun and the next one (DEC-055). */
data class Gradient(
    /** The prayer whose time has begun, and how much of it is left: 1 at its start, 0 when the next begins. Null when it is not a row of [date]. */
    val current: Prayer?,
    val currentIntensity: Float,
    /** The coming one, from 0 at the start of the current one to 1 when it begins. Null when it is not a row of [date] (tomorrow's Fajr). */
    val next: Prayer?,
    val nextIntensity: Float,
) {
    fun intensityOf(prayer: Prayer): Float = when (prayer) {
        current -> currentIntensity
        next -> nextIntensity
        else -> 0f
    }

    companion object {
        val NONE = Gradient(null, 0f, null, 0f)
    }
}

object TodayGradient {
    private data class Event(val prayer: Prayer, val date: LocalDate, val at: Instant)

    /**
     * The colour strength of each row of the live day, by the second: the prayer that has begun starts at 100% and
     * falls in a straight line to 0% when the next one begins; the next one rises from 0% to 100% over the same
     * time; every other row is 0%. Times count from the start of their minute, as the countdown does.
     */
    fun at(instant: Instant, latitude: Double, longitude: Double): Gradient {
        val today = EgyptClock.localDateTime(instant).toLocalDate()
        val events = (-1L..1L).flatMap { offset ->
            val date = today.plusDays(offset)
            val times = PrayerCalculator.timesFor(date, latitude, longitude)
            Prayer.entries.map { Event(it, date, EgyptClock.toInstant(date.atStartOfDay().plusMinutes(times[it].toLong()))) }
        }
        val index = events.indexOfLast { !it.at.isAfter(instant) }
        if (index < 0 || index + 1 >= events.size) return Gradient.NONE
        val from = events[index]
        val to = events[index + 1]
        val span = Duration.between(from.at, to.at).seconds.toFloat()
        if (span <= 0f) return Gradient.NONE
        val elapsed = Duration.between(from.at, instant).seconds.coerceIn(0, span.toLong()).toFloat()
        val fraction = elapsed / span
        return Gradient(
            current = from.prayer.takeIf { from.date == today },
            currentIntensity = 1f - fraction,
            next = to.prayer.takeIf { to.date == today },
            nextIntensity = fraction,
        )
    }
}
