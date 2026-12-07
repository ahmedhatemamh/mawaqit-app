package work.ahmedhatem.mawaqit.engine

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastingDaysTest {
    // A fixed Monday and Thursday; the Hijri month and day are given by the test.
    private val monday = LocalDate.of(2026, 11, 23)
    private val tuesday = monday.plusDays(1)
    private val thursday = monday.plusDays(3)

    private fun info(date: LocalDate, month: Int, day: Int, certain: Boolean = true) =
        FastingDays.of(date, HijriDate(1448, month, day, certain))

    @Test fun datesAreWhatTheTestsAssume() {
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        assertEquals(DayOfWeek.THURSDAY, thursday.dayOfWeek)
    }

    @Test fun mondayAndThursdayAreRecommended() {
        assertEquals(listOf(FastingReason.MONDAY), info(monday, 6, 5).reasons)
        assertEquals(listOf(FastingReason.THURSDAY), info(thursday, 6, 8).reasons)
    }

    @Test fun anOrdinaryDayIsNot() {
        assertFalse(info(tuesday, 6, 5).recommended)
    }

    @Test fun whiteDaysAreRecommendedOnAnyWeekday() {
        for (day in 13..15) assertEquals(listOf(FastingReason.WHITE_DAY), info(tuesday, 6, day).reasons)
        assertFalse(info(tuesday, 6, 12).recommended)
        assertFalse(info(tuesday, 6, 16).recommended)
    }

    @Test fun mondayAndWhiteDayTogetherGiveBothReasons() {
        assertEquals(listOf(FastingReason.MONDAY, FastingReason.WHITE_DAY), info(monday, 6, 14).reasons)
    }

    @Test fun allOfRamadanIsNeverRecommended() {
        for (day in listOf(1, 13, 14, 15, 29, 30)) assertFalse(info(monday, 9, day).recommended)
    }

    @Test fun firstOfShawwalIsNotButTheRestAreSixDays() {
        assertFalse(info(monday, 10, 1).recommended)
        assertEquals(listOf(FastingReason.SHAWWAL_SIX), info(tuesday, 10, 2).reasons)
        assertEquals(listOf(FastingReason.MONDAY, FastingReason.SHAWWAL_SIX), info(monday, 10, 6).reasons)
    }

    @Test fun tenToThirteenDhulHijjahAreNeverRecommendedEvenOnWhiteDayOrMonday() {
        for (day in 10..13) assertFalse(info(monday, 12, day).recommended)
    }

    @Test fun firstNineDaysOfDhulHijjahWithArafaOnTheNinth() {
        for (day in 1..8) assertEquals(listOf(FastingReason.DHUL_HIJJAH_TEN), info(tuesday, 12, day).reasons)
        assertEquals(listOf(FastingReason.ARAFA), info(tuesday, 12, 9).reasons)
    }

    @Test fun ninthAndTenthOfMuharram() {
        assertEquals(listOf(FastingReason.TASUA), info(tuesday, 1, 9).reasons)
        assertEquals(listOf(FastingReason.ASHURA), info(tuesday, 1, 10).reasons)
    }

    @Test fun twentyNinthAndThirtiethOfShabanAreNotRecommendedEvenOnMondayOrThursday() {
        assertFalse(info(monday, 8, 29).recommended)
        assertFalse(info(thursday, 8, 30).recommended)
        // 28 Shaban is not excluded by the rule (DEC-074): a Monday there is recommended.
        assertEquals(listOf(FastingReason.MONDAY), info(monday, 8, 28).reasons)
    }

    @Test fun uncertaintyIsCarriedThrough() {
        assertFalse(info(monday, 6, 5, certain = false).certain)
        assertFalse(info(monday, 9, 5, certain = false).certain)
        assertTrue(info(monday, 6, 5).certain)
    }
}
