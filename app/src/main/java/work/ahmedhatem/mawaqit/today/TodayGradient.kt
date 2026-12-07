package work.ahmedhatem.mawaqit.today

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

/**
 * The rows of the home screen (DEC-074, DEC-075, DEC-076): Fajr (until sunrise), the sunrise time (an instant, no
 * colour), the small discouraged-period row (no prayer, until [Settings.makruhMinutes] after sunrise), then
 * "الصبح والضحى" (the prayer of that period, until Dhuhr), then Dhuhr, Asr, Maghrib and Isha.
 * [isPeriod]: the row is a stretch of time that gets the colour strength; [isPrayerTime]: the countdown card can name it.
 */
enum class DaySlot(val arabicName: String, val prayer: Prayer?, val isPeriod: Boolean = true, val isPrayerTime: Boolean = true) {
    FAJR("الفجر", Prayer.FAJR),
    SUNRISE("الشروق", Prayer.SUNRISE, isPeriod = false, isPrayerTime = false),
    MAKRUH("وقت الكراهة", null, isPrayerTime = false),
    DUHA("الصبح والضحى", null),
    DHUHR("الظهر", Prayer.DHUHR),
    ASR("العصر", Prayer.ASR),
    MAGHRIB("المغرب", Prayer.MAGHRIB),
    ISHA("العشاء", Prayer.ISHA);

    /** The minute of the day this row begins at, given the day's times. */
    fun minuteIn(times: work.ahmedhatem.mawaqit.engine.DayTimes, makruhMinutes: Int): Int = when (this) {
        MAKRUH -> times[Prayer.SUNRISE]
        DUHA -> times[Prayer.SUNRISE] + makruhMinutes
        else -> times[prayer!!]
    }
}

/** The next prayer-time row (the countdown card): after Fajr it is the "الصبح والضحى" row, not Dhuhr (DEC-076). */
data class NextSlot(val slot: DaySlot, val date: LocalDate, val minute: Int, val secondsUntil: Int) {
    /** Whole minutes left, rounded up, so the display never shows 0 before the time itself. */
    val minutesUntil: Int get() = (secondsUntil + 59) / 60
}

/** Where the moment sits between the row that has begun and the next one (DEC-055). */
data class Gradient(
    /** The row that has begun, and how much of it is left: 1 at its start, 0 when the next begins. Null when it is not a row of the day. */
    val current: DaySlot?,
    val currentIntensity: Float,
    /** The coming row, from 0 at the start of the current one to 1 when it begins. Null when it is not a row of the day (tomorrow's Fajr). */
    val next: DaySlot?,
    val nextIntensity: Float,
    /** The row that follows the current one even when it is tomorrow's, and the seconds until it begins. Null with no current row. */
    val following: DaySlot? = null,
    val secondsToFollowing: Int = 0,
) {
    fun intensityOf(slot: DaySlot): Float = when (slot) {
        current -> currentIntensity
        next -> nextIntensity
        else -> 0f
    }

    companion object {
        val NONE = Gradient(null, 0f, null, 0f)
    }
}

object TodayGradient {
    private data class Event(val slot: DaySlot, val date: LocalDate, val minute: Int, val at: Instant)

    private fun events(today: LocalDate, latitude: Double, longitude: Double, makruhMinutes: Int): List<Event> =
        (-1L..1L).flatMap { offset ->
            val date = today.plusDays(offset)
            val times = PrayerCalculator.timesFor(date, latitude, longitude)
            DaySlot.entries.filter { it.isPeriod }.map { slot ->
                val minute = slot.minuteIn(times, makruhMinutes)
                Event(slot, date, minute, EgyptClock.toInstant(date.atStartOfDay().plusMinutes(minute.toLong())))
            }
        }

    /** The next row the countdown names (a prayer time), counting from the start of its minute. */
    fun nextPrayerSlot(instant: Instant, latitude: Double, longitude: Double, makruhMinutes: Int): NextSlot {
        val today = EgyptClock.localDateTime(instant).toLocalDate()
        val e = events(today, latitude, longitude, makruhMinutes).first { it.slot.isPrayerTime && it.at.isAfter(instant) }
        return NextSlot(e.slot, e.date, e.minute, Duration.between(instant, e.at).seconds.toInt())
    }

    /**
     * The colour strength of each row of the live day, by the second: the row that has begun starts at 100% and
     * falls in a straight line to 0% when the next one begins; the next one rises from 0% to 100% over the same
     * time; every other row is 0%. Times count from the start of their minute, as the countdown does.
     */
    fun at(instant: Instant, latitude: Double, longitude: Double, makruhMinutes: Int): Gradient {
        val today = EgyptClock.localDateTime(instant).toLocalDate()
        val events = events(today, latitude, longitude, makruhMinutes)
        val index = events.indexOfLast { !it.at.isAfter(instant) }
        if (index < 0 || index + 1 >= events.size) return Gradient.NONE
        val from = events[index]
        val to = events[index + 1]
        val span = Duration.between(from.at, to.at).seconds.toFloat()
        if (span <= 0f) return Gradient.NONE
        val elapsed = Duration.between(from.at, instant).seconds.coerceIn(0, span.toLong()).toFloat()
        val fraction = elapsed / span
        return Gradient(
            current = from.slot.takeIf { from.date == today },
            currentIntensity = 1f - fraction,
            next = to.slot.takeIf { to.date == today },
            nextIntensity = fraction,
            following = to.slot,
            secondsToFollowing = Duration.between(instant, to.at).seconds.toInt().coerceAtLeast(0),
        )
    }
}
