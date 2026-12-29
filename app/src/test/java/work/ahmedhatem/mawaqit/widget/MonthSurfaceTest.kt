package work.ahmedhatem.mawaqit.widget

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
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
}
