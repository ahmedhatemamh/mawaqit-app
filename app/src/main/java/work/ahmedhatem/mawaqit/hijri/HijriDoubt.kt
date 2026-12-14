package work.ahmedhatem.mawaqit.hijri

import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.HijriDate

/**
 * The doubtful end of a Hijri month (decisions 115, 117 and 122).
 *
 * On the 29th and 30th the next month may already have started, and the app only knows once the official statement
 * is in the synced data. Until then the app syncs every hour (when it is open) and, if it cannot confirm the day,
 * shows both possibilities: "30 of this month or 1 of the next".
 */
object HijriDoubt {
    /** The last good sync is trusted for this long on a doubtful day: two hourly tries without a success mean "not confirmed". */
    const val UNCONFIRMED_AFTER_MILLIS = 2L * 60 * 60 * 1000

    /** The first day of the month after [date]'s month. */
    private fun firstOfNextMonth(date: HijriDate): HijriDate =
        if (date.month == 12) HijriDate(date.year + 1, 1, 1, certain = false)
        else HijriDate(date.year, date.month + 1, 1, certain = false)

    /** True when [date] is the 29th or 30th of a month whose following month has no official start yet. */
    fun isCriticalDay(calendar: HijriCalendar, date: LocalDate): Boolean {
        val hijri = calendar.dateOf(date)
        if (hijri.day < 29) return false
        val next = firstOfNextMonth(hijri)
        return !calendar.startOfMonth(next.year, next.month).second
    }

    /**
     * True when the app could not confirm the data lately: it never synced, the last attempt failed (a success stores
     * the same time as its attempt, so any other pair means a failure), the last success is older than
     * [UNCONFIRMED_AFTER_MILLIS], or the phone's clock is before it (the time cannot be trusted).
     */
    fun syncUnconfirmed(state: HijriSyncState, nowMillis: Long): Boolean {
        val success = state.lastSuccessMillis ?: return true
        if (state.lastAttemptMillis != success) return true
        return nowMillis < success || nowMillis - success >= UNCONFIRMED_AFTER_MILLIS
    }

    /**
     * The other possible date when [date] is today, an uncertain 30th, the next month has no official start and the
     * sync could not confirm it: the 1st of the next month. Null in every other case (the screens then show the
     * single date, with "(تقديري)" when it is not certain).
     */
    fun otherPossibility(
        calendar: HijriCalendar,
        date: LocalDate,
        today: LocalDate,
        state: HijriSyncState,
        nowMillis: Long,
    ): HijriDate? {
        if (date != today) return null
        val hijri = calendar.dateOf(date)
        if (hijri.certain || hijri.day != 30) return null
        if (!isCriticalDay(calendar, date) || !syncUnconfirmed(state, nowMillis)) return null
        return firstOfNextMonth(hijri)
    }

    /**
     * Whether the background hourly sync runs at this moment (decision 130): from Maghrib of the 29th until the end of
     * the 2nd of the next month, so on the days 30, 1 and 2 all day and on the 29th from [maghribMinute]. [today] is
     * the Cairo date and [minuteOfDay] the Cairo minute of that day; the Hijri day turns at 00:00 (decision 117).
     */
    fun inSyncWindow(calendar: HijriCalendar, today: LocalDate, minuteOfDay: Int, maghribMinute: Int): Boolean =
        when (calendar.dateOf(today).day) {
            30, 1, 2 -> true
            29 -> minuteOfDay >= maghribMinute
            else -> false
        }
}
