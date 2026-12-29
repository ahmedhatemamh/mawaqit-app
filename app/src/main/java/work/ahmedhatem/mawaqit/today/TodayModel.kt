package work.ahmedhatem.mawaqit.today

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.FastingDays
import work.ahmedhatem.mawaqit.engine.FastingInfo
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.HijriDate
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator
import work.ahmedhatem.mawaqit.settings.Settings

/** One row of the day: a time in minutes after midnight. [isNext] marks the one the countdown is for. */
data class TimeRow(
    val slot: DaySlot,
    val minute: Int,
    val isNext: Boolean,
    /** The prayer whose time has begun (the one marked on the live day). */
    val isCurrent: Boolean = false,
    /** The colour strength from 0 to 1 (DEC-055); 0 on any day other than the live one. */
    val intensity: Float = 0f,
) {
    /** The daily time of this row; null for the rows that are not one of the six times. */
    val prayer: Prayer? get() = slot.prayer
}

/** Everything the "today" screen shows, computed from the instant and the settings. */
data class TodayModel(
    val date: LocalDate,
    val hijri: HijriDate,
    val rows: List<TimeRow>,
    /** The next time with its countdown; null when a chosen day other than the live one is shown. */
    val next: NextSlot?,
    /** The next row and the whole minutes until it (rounded up), the makruh row included (DEC-078); null when no row of the day is current. */
    val remaining: Pair<DaySlot, Int>?,
    /** The end of the period when prayer is discouraged after sunrise, in minutes after midnight. */
    val makruhEndsAt: Int,
    val dstConfirmed: Boolean,
    /** The label of the place the times are for. */
    val placeLabel: String,
    /** Whether this day is a recommended fasting day, and why (DEC-042, DEC-074). */
    val fasting: FastingInfo,
    /** Tomorrow's fasting information; set only on the live day, from Maghrib, and only when tomorrow is recommended. */
    val tomorrowFasting: FastingInfo?,
    /** The Hijri month whose look is shown (DEC-025, DEC-124): it turns at Maghrib, not at midnight. */
    val lookMonth: Int,
) {
    /**
     * This day's fasting line, or null. [other] is the second Hijri date the day may have (decision 122): then only the
     * reasons both dates give are said, and as an estimate.
     */
    fun fastingLine(other: HijriDate?): FastingInfo? {
        val info = if (other == null) fasting else {
            val otherReasons = FastingDays.of(date, other).reasons
            FastingInfo(fasting.reasons.filter { it in otherReasons }, certain = false)
        }
        return info.takeIf { it.recommended }
    }

    /** Tomorrow's line, or null. While today has two possible dates, tomorrow is an estimate too. */
    fun tomorrowFastingLine(other: HijriDate?): FastingInfo? =
        if (other == null) tomorrowFasting else tomorrowFasting?.copy(certain = false)

    companion object {
        /** The live day: the date of [instant] in Egypt, with the countdown measured from the instant itself. */
        fun build(instant: Instant, settings: Settings, calendar: HijriCalendar): TodayModel {
            val place = settings.place
            val next = TodayGradient.nextPrayerSlot(instant, place.latitude, place.longitude, settings.makruhMinutes)
            val gradient = TodayGradient.at(instant, place.latitude, place.longitude, settings.makruhMinutes)
            val local = EgyptClock.localDateTime(instant)
            val maghrib = PrayerCalculator.timesFor(local.toLocalDate(), place.latitude, place.longitude)[Prayer.MAGHRIB]
            val afterMaghrib = local.hour * 60 + local.minute >= maghrib
            return assemble(local.toLocalDate(), settings, calendar, next, gradient, remindTomorrow = afterMaghrib)
        }

        /** [build] for a local time (read with the rule of its date). */
        fun build(now: LocalDateTime, settings: Settings, calendar: HijriCalendar): TodayModel =
            build(EgyptClock.toInstant(now), settings, calendar)

        /** Any other day: its times and dates, with no countdown and nothing marked as next. */
        fun forDate(date: LocalDate, settings: Settings, calendar: HijriCalendar): TodayModel =
            assemble(date, settings, calendar, next = null, gradient = Gradient.NONE)

        /**
         * From Maghrib the next day's month, when that day is certain; a month that is only estimated does not take over
         * on its first day, so the old look stays until it is confirmed (DEC-124).
         */
        private fun lookMonth(date: LocalDate, hijri: HijriDate, calendar: HijriCalendar, afterMaghrib: Boolean): Int {
            if (afterMaghrib) {
                val tomorrow = calendar.dateOf(date.plusDays(1))
                if (tomorrow.certain) return tomorrow.month
            }
            return if (!hijri.certain && hijri.day == 1) calendar.dateOf(date.minusDays(1)).month else hijri.month
        }

        private fun assemble(
            date: LocalDate,
            settings: Settings,
            calendar: HijriCalendar,
            next: NextSlot?,
            gradient: Gradient,
            remindTomorrow: Boolean = false,
        ): TodayModel {
            val place = settings.place
            val times = PrayerCalculator.timesFor(date, place.latitude, place.longitude)
            // The highlighted row is the next time of this day; after the last time of the day it is tomorrow's first,
            // which is not on this list, so nothing is highlighted.
            val nextToday = next?.takeIf { it.date == date }?.slot
            val rows = DaySlot.entries.map { slot ->
                val minute = slot.minuteIn(times, settings.makruhMinutes)
                TimeRow(slot, minute, slot == nextToday, isCurrent = slot == gradient.current, intensity = gradient.intensityOf(slot))
            }
            val hijri = calendar.dateOf(date)
            val tomorrow = date.plusDays(1)
            return TodayModel(
                date = date,
                hijri = hijri,
                rows = rows,
                next = next,
                remaining = next?.takeIf { gradient.current != null }?.let { it.slot to it.minutesUntil },
                makruhEndsAt = times[Prayer.SUNRISE] + settings.makruhMinutes,
                dstConfirmed = times.dstConfirmed,
                placeLabel = place.label,
                fasting = FastingDays.of(date, hijri),
                tomorrowFasting = if (remindTomorrow) {
                    FastingDays.of(tomorrow, calendar.dateOf(tomorrow)).takeIf { it.recommended }
                } else null,
                lookMonth = lookMonth(date, hijri, calendar, afterMaghrib = remindTomorrow),
            )
        }
    }
}
