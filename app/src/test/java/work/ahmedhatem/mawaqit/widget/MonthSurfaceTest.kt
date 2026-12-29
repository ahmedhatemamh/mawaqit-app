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

    @Test
    fun theDrawingIsMeasuredAgainstTheDateLineActuallyDrawn() {
        assertEquals(TopLine(11, 20f), hijriTopLine(HijriLayout(20f, 12f, null, null), 11, 23))
        assertEquals(TopLine(23, 12f), hijriTopLine(HijriLayout(null, 12f, null, null), 11, 23))
        assertEquals(TopLine(23, 12f), hijriTopLine(HijriLayout(20f, 12f, null, null), 0, 23)) // no Hijri date
        assertEquals(null, hijriTopLine(HijriLayout(null, null, null, null), 11, 23))
        assertEquals(TopLine(11, 13f), tallTopLine(TallLayout(16f, 13f, 3), 11))
        assertEquals(null, tallTopLine(TallLayout(16f, null, 3), 11))
        assertEquals(null, tallTopLine(TallLayout(16f, 13f, 3), 0))
        val texts = LargeTexts(11, 23, 14, 12)
        assertEquals(TopLine(11, 14f), largeTopLine(LargeLayout(LargeMode.SHORT, 16f, true, true), texts))
        assertEquals(TopLine(23, 14f), largeTopLine(LargeLayout(LargeMode.SHORT, 16f, false, true), texts))
        assertEquals(null, largeTopLine(LargeLayout(LargeMode.SHORT, 16f, false, false), texts))
    }
}
