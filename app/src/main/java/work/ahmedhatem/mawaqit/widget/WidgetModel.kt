package work.ahmedhatem.mawaqit.widget

import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

/**
 * The seven rows of a day a widget lists, in the app's order (decisions 139 and 140): the prohibited period starts at the sunrise
 * and is one row, as on the app's home screen, so the sunrise has no row of its own; "الصبح والضحى" follows it until Dhuhr.
 */
enum class WidgetSlot(val arabicName: String) {
    FAJR(Prayer.FAJR.arabicName),
    MAKRUH("النهي عن الصلاة"),
    DUHA("الصبح والضحى"),
    DHUHR(Prayer.DHUHR.arabicName),
    ASR(Prayer.ASR.arabicName),
    MAGHRIB(Prayer.MAGHRIB.arabicName),
    ISHA(Prayer.ISHA.arabicName),
}

/**
 * One line of a widget: a moment of [date], [minute] minutes after midnight. A period (the forbidden one) also has
 * [untilMinute], where it ends, and the line shows it as "from [minute] to ...".
 */
data class WidgetEntry(val slot: WidgetSlot, val date: LocalDate, val minute: Int, val untilMinute: Int? = null) {
    val instant: Instant get() = EgyptClock.toInstant(date.atStartOfDay().plusMinutes(minute.toLong()))
}

/**
 * What the tall widget shows (spec 8.1): the row that just began, then the seven that follow, always in order and
 * moving on at each moment, across midnight too.
 */
data class WidgetModel(val previous: WidgetEntry, val following: List<WidgetEntry>) {
    /** The instant the list changes next, so the widget is updated exactly then. */
    val changesAt: Instant get() = following.first().instant

    companion object {
        const val FOLLOWING = 7

        /** The Hijri line above the list (decision 124): the day's date, with "(تقديري)" when its month is not official. */
        fun hijriText(calendar: HijriCalendar, instant: Instant, estimatedLabel: String): String {
            val date = calendar.dateOf(EgyptClock.localDateTime(instant).toLocalDate())
            val text = work.ahmedhatem.mawaqit.ui.ArabicFormat.hijri(date)
            return if (date.certain) text else "$text $estimatedLabel"
        }

        /** The small line of the Hijri widget: the weekday and the Gregorian date. */
        fun gregorianText(instant: Instant): String {
            val date = EgyptClock.localDateTime(instant).toLocalDate()
            return "${work.ahmedhatem.mawaqit.ui.ArabicFormat.weekday(date)} ${work.ahmedhatem.mawaqit.ui.ArabicFormat.gregorian(date)}"
        }

        /** The next civil midnight in Cairo: the Hijri date flips then (decision 117). */
        fun nextMidnight(instant: Instant): Instant =
            EgyptClock.toInstant(EgyptClock.localDateTime(instant).toLocalDate().plusDays(1).atStartOfDay())

        /** The instant a widget must draw again: the next prayer moment or the next midnight, whichever is first. */
        fun refreshAt(model: WidgetModel, now: Instant): Instant = minOf(model.changesAt, nextMidnight(now))

        fun build(instant: Instant, latitude: Double, longitude: Double, makruhMinutes: Int): WidgetModel {
            val today = EgyptClock.localDateTime(instant).toLocalDate()
            // Yesterday, today and tomorrow are enough: the list reaches 7 rows ahead, never past the next day's end.
            val all = (-1L..2L).flatMap { entriesOf(today.plusDays(it), latitude, longitude, makruhMinutes) }
                .sortedBy { it.instant }
            // A moment counts as reached from the start of its minute, as in Schedule.next: the tables have no seconds.
            val firstAhead = all.indexOfFirst { it.instant > instant }
            return WidgetModel(all[firstAhead - 1], all.subList(firstAhead, firstAhead + FOLLOWING))
        }

        private fun entriesOf(date: LocalDate, latitude: Double, longitude: Double, makruhMinutes: Int): List<WidgetEntry> {
            val times = PrayerCalculator.timesFor(date, latitude, longitude)
            return listOf(
                WidgetEntry(WidgetSlot.FAJR, date, times[Prayer.FAJR]),
                WidgetEntry(WidgetSlot.MAKRUH, date, times[Prayer.SUNRISE], untilMinute = times[Prayer.SUNRISE] + makruhMinutes),
                WidgetEntry(WidgetSlot.DUHA, date, times[Prayer.SUNRISE] + makruhMinutes),
                WidgetEntry(WidgetSlot.DHUHR, date, times[Prayer.DHUHR]),
                WidgetEntry(WidgetSlot.ASR, date, times[Prayer.ASR]),
                WidgetEntry(WidgetSlot.MAGHRIB, date, times[Prayer.MAGHRIB]),
                WidgetEntry(WidgetSlot.ISHA, date, times[Prayer.ISHA]),
            )
        }
    }
}
