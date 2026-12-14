package work.ahmedhatem.mawaqit.hijri

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.HijriMonthStart

/** The doubtful end of a month (decisions 115, 117, 122): which days are critical and when both dates are shown. */
class HijriDoubtTest {
    private val hour = 60L * 60 * 1000

    // Month 7 official from 2026-12-10, month 9 official from 2027-02-08 (60 days later): month 7 has 30 days, so
    // month 8 starts exactly on 2027-01-09 and is estimated (no official start). Month 7's 30th day is 2027-01-08.
    private val calendar = HijriCalendar(
        listOf(
            HijriMonthStart(1448, 7, LocalDate.of(2026, 12, 10)),
            HijriMonthStart(1448, 9, LocalDate.of(2027, 2, 8)),
        ),
    )
    private val day28 = LocalDate.of(2027, 1, 6)
    private val day29 = LocalDate.of(2027, 1, 7)
    private val day30 = LocalDate.of(2027, 1, 8)
    private val day1 = LocalDate.of(2027, 1, 9)

    private val now = 10_000_000_000L
    private val freshSuccess = HijriSyncState("e", now - 10 * 60 * 1000, now - 10 * 60 * 1000)

    @Test
    fun theTestCalendarIsWhatTheCommentsSay() {
        assertEquals(30, calendar.dateOf(day30).day)
        assertEquals(7, calendar.dateOf(day30).month)
        assertEquals(1, calendar.dateOf(day1).day)
        assertEquals(8, calendar.dateOf(day1).month)
        assertFalse(calendar.dateOf(day30).certain)
    }

    @Test
    fun onlyTheLastTwoDaysWithoutAnOfficialNextMonthAreCritical() {
        assertFalse(HijriDoubt.isCriticalDay(calendar, day28))
        assertTrue(HijriDoubt.isCriticalDay(calendar, day29))
        assertTrue(HijriDoubt.isCriticalDay(calendar, day30))
        assertFalse(HijriDoubt.isCriticalDay(calendar, day1))
    }

    @Test
    fun aDayBeforeAnOfficialNextMonthIsNotCritical() {
        // Month 8 official from 2027-01-09: day 29 and 30 of month 7 are then known.
        val known = HijriCalendar(
            listOf(
                HijriMonthStart(1448, 7, LocalDate.of(2026, 12, 10)),
                HijriMonthStart(1448, 8, LocalDate.of(2027, 1, 9)),
            ),
        )
        assertFalse(HijriDoubt.isCriticalDay(known, day29))
        assertFalse(HijriDoubt.isCriticalDay(known, day30))
    }

    @Test
    fun theLastMonthOfTheYearLooksAtMonthOneOfTheNextYear() {
        // Month 12 of 1448 from 2027-05-07 to 2027-06-05 (30 days); month 1 of 1449 is estimated.
        val december = HijriCalendar(
            listOf(
                HijriMonthStart(1448, 12, LocalDate.of(2027, 5, 7)),
                HijriMonthStart(1449, 2, LocalDate.of(2027, 7, 6)),   // 60 days later: month 12 has 30 days
            ),
        )
        val thirtieth = LocalDate.of(2027, 6, 5)
        assertEquals(30, december.dateOf(thirtieth).day)
        assertTrue(HijriDoubt.isCriticalDay(december, thirtieth))
        val other = HijriDoubt.otherPossibility(december, thirtieth, thirtieth, HijriSyncState(null, null, null), now)
        assertNotNull(other)
        assertEquals(1449, other!!.year)
        assertEquals(1, other.month)
        assertEquals(1, other.day)
        assertFalse(other.certain)
    }

    @Test
    fun syncIsUnconfirmedWhenItNeverSucceededOrTheLastTryFailed() {
        assertTrue(HijriDoubt.syncUnconfirmed(HijriSyncState(null, null, null), now))
        assertTrue(HijriDoubt.syncUnconfirmed(HijriSyncState("e", now - 10 * 60 * 1000, now - 5 * 60 * 1000), now))   // failed after a success
        assertTrue(HijriDoubt.syncUnconfirmed(HijriSyncState(null, null, now - hour), now))                              // only failures
    }

    @Test
    fun syncIsConfirmedForTwoHoursAfterASuccess() {
        assertFalse(HijriDoubt.syncUnconfirmed(freshSuccess, now))
        val old = HijriSyncState("e", now - HijriDoubt.UNCONFIRMED_AFTER_MILLIS + 1, now - HijriDoubt.UNCONFIRMED_AFTER_MILLIS + 1)
        assertFalse(HijriDoubt.syncUnconfirmed(old, now))
        val tooOld = HijriSyncState("e", now - HijriDoubt.UNCONFIRMED_AFTER_MILLIS, now - HijriDoubt.UNCONFIRMED_AFTER_MILLIS)
        assertTrue(HijriDoubt.syncUnconfirmed(tooOld, now))
    }

    @Test
    fun aClockBeforeTheLastSuccessCannotBeTrusted() {
        assertTrue(HijriDoubt.syncUnconfirmed(HijriSyncState("e", now + hour, now + hour), now))
    }

    @Test
    fun bothDatesShowOnTheUncertain30thWhenTheSyncIsUnconfirmed() {
        val failing = HijriSyncState("e", now - 5 * hour, now - 10 * 60 * 1000)
        val other = HijriDoubt.otherPossibility(calendar, day30, day30, failing, now)
        assertNotNull(other)
        assertEquals(1448, other!!.year)
        assertEquals(8, other.month)
        assertEquals(1, other.day)
    }

    @Test
    fun noSecondDateWhenTheSyncWasConfirmed() {
        assertNull(HijriDoubt.otherPossibility(calendar, day30, day30, freshSuccess, now))
    }

    @Test
    fun noSecondDateOnTheOtherDays() {
        val failing = HijriSyncState(null, null, null)
        assertNull(HijriDoubt.otherPossibility(calendar, day29, day29, failing, now))   // 29 is certain
        assertNull(HijriDoubt.otherPossibility(calendar, day28, day28, failing, now))
        assertNull(HijriDoubt.otherPossibility(calendar, day1, day1, failing, now))
    }

    @Test
    fun noSecondDateForADayThatIsNotToday() {
        val failing = HijriSyncState(null, null, null)
        assertNull(HijriDoubt.otherPossibility(calendar, day30, day29, failing, now))   // another row of the year table
        assertNull(HijriDoubt.otherPossibility(calendar, day30, day1, failing, now))
    }

    @Test
    fun noSecondDateWhenTheNextMonthIsOfficial() {
        val known = HijriCalendar(
            listOf(
                HijriMonthStart(1448, 7, LocalDate.of(2026, 12, 10)),
                HijriMonthStart(1448, 8, LocalDate.of(2027, 1, 8)),
            ),
        )
        // With month 8 official from the 8th, the 8th is day 1 of month 8: nothing is doubtful.
        assertNull(HijriDoubt.otherPossibility(known, day30, day30, HijriSyncState(null, null, null), now))
    }

    @Test
    fun theHourlyWindowRunsFromMaghribOfThe29thToTheEndOfThe2nd() {
        val maghrib = 17 * 60 + 5
        assertFalse(HijriDoubt.inSyncWindow(calendar, day28, 23 * 60 + 59, maghrib))
        assertFalse(HijriDoubt.inSyncWindow(calendar, day29, 0, maghrib))
        assertFalse(HijriDoubt.inSyncWindow(calendar, day29, maghrib - 1, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day29, maghrib, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day29, 23 * 60 + 59, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day30, 0, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day30, 23 * 60 + 59, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day1, 0, maghrib))
        assertTrue(HijriDoubt.inSyncWindow(calendar, day1.plusDays(1), 23 * 60 + 59, maghrib))   // the 2nd, to its end
        assertFalse(HijriDoubt.inSyncWindow(calendar, day1.plusDays(2), 0, maghrib))             // the 3rd
    }
}
