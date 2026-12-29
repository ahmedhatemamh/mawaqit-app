package work.ahmedhatem.mawaqit.widget

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.FastingReason
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.settings.Settings

class WidgetFastingTest {
    private fun of(day: Int, hour: Int) =
        WidgetFasting.of(EgyptClock.toInstant(LocalDateTime.of(2026, 11, day, hour, 0)), Settings(), HijriCalendar.bundled())

    @Test
    fun todaysLineUntilMaghribThenTomorrows() {
        // 2026-11-25 is Wednesday 15 Jumada I 1448, a white day; the 26th is a Thursday.
        val noon = of(25, 12)!!
        assertEquals(false, noon.tomorrow)
        assertEquals(listOf(FastingReason.WHITE_DAY), noon.info.reasons)
        val night = of(25, 21)!!
        assertEquals(true, night.tomorrow)
        assertEquals(listOf(FastingReason.THURSDAY), night.info.reasons)
    }

    @Test
    fun nothingOnAnOrdinaryDay() {
        // 2026-11-27 is a Friday and the 28th a Saturday, neither recommended.
        assertNull(of(27, 21))
    }
}
