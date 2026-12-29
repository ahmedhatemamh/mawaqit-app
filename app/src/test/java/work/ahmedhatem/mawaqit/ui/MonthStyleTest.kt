package work.ahmedhatem.mawaqit.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MonthStyleTest {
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
}
