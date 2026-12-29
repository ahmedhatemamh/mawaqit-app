package work.ahmedhatem.mawaqit.widget

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.ui.MonthStyle

class MonthSurfaceTest {
    private fun calendar() = HijriCalendar.bundled()

    // 2025-03-10 is in Ramadan 1446.
    private val ramadan = EgyptClock.toInstant(LocalDateTime.of(2025, 3, 10, 12, 0))

    @Test
    fun theWidgetsTakeTheMonthsLookUnlessTheSettingIsOff() {
        assertEquals(MonthStyle.RAMADAN, widgetMonthStyle(ramadan, Settings()) { calendar() })
        assertEquals(MonthStyle.NORMAL, widgetMonthStyle(ramadan, Settings(monthStyle = false)) { calendar() })
    }

    @Test
    fun unreadableDataLeavesTheUsualLook() {
        val reported = mutableListOf<Throwable>()
        assertEquals(MonthStyle.NORMAL, widgetMonthStyle(ramadan, Settings(), { reported += it }) { error("damaged") })
        assertEquals("damaged", reported.single().message)
    }

    @Test
    fun theDrawingHidesBeforeItCanCoverTheDate() {
        val short = "20 رجب 1448".length
        val long = "20 ربيع الآخر 1448 (تقديري)".length
        assertTrue(ornamentFits(200f, 136f, 1f, short, DATE_SP, 28))
        assertFalse(ornamentFits(200f, 136f, 1f, long, DATE_SP, 28))
        assertFalse(ornamentFits(200f, 136f, 2f, short, DATE_SP, 28)) // a large font widens the line
        assertFalse(ornamentFits(199f, 136f, 1f, short, DATE_SP, 28))
        assertFalse(ornamentFits(200f, 109f, 1f, short, DATE_SP, 28))
    }
}
