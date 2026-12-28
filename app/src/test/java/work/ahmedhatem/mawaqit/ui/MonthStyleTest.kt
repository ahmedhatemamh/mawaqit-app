package work.ahmedhatem.mawaqit.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.HijriDate

class MonthStyleTest {
    private fun date(month: Int, day: Int = 10) = HijriDate(1448, month, day, certain = true)

    @Test
    fun eachMonthHasItsLook() {
        val expected = mapOf(
            1 to MonthStyle.MUHARRAM,
            7 to MonthStyle.SACRED,
            9 to MonthStyle.RAMADAN,
            11 to MonthStyle.SACRED,
            12 to MonthStyle.DHUL_HIJJAH,
        )
        for (month in 1..12) assertEquals("month $month", expected[month] ?: MonthStyle.NORMAL, MonthStyle.of(month))
    }

    @Test
    fun aDayThatMayBeInEitherOfTwoLooksClaimsNeither() {
        assertEquals(MonthStyle.NORMAL, MonthStyle.of(date(8, 30), date(9, 1)))
        assertEquals(MonthStyle.RAMADAN, MonthStyle.of(date(9, 30), null))
        // Two months with the same look keep it.
        assertEquals(MonthStyle.NORMAL, MonthStyle.of(date(2, 30), date(3, 1)))
    }
}
