package work.ahmedhatem.mawaqit.ui

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.HijriMonthStart

class AboutInfoTest {
    @Test
    fun normalCase() {
        val millis = Instant.parse("2026-12-10T10:00:00Z").toEpochMilli()
        val info = AboutInfo("0.1.0", "a1b2c3d", millis, HijriMonthStart(1448, 12, LocalDate.of(2027, 5, 9)))
        assertEquals("0.1.0 (a1b2c3d)", info.versionLine())
        assertEquals("10 ديسمبر 2026", info.lastUpdateText())
        assertEquals("ذو الحجة 1448", info.lastMonthText())
    }

    @Test
    fun neverUpdatedAndNoMonthsShowNothing() {
        val info = AboutInfo("0.1.0", "dev", null, null)
        assertEquals("0.1.0 (dev)", info.versionLine())
        assertNull(info.lastUpdateText())
        assertNull(info.lastMonthText())
    }

    @Test
    fun latestMonthIsChosenByValueNotByPosition() {
        val a = HijriMonthStart(1447, 12, LocalDate.of(2026, 5, 17))
        val b = HijriMonthStart(1448, 1, LocalDate.of(2026, 6, 16))
        val c = HijriMonthStart(1448, 2, LocalDate.of(2026, 7, 16))
        assertEquals(c, AboutInfo.latestMonth(listOf(a, b, c)))
        assertEquals(c, AboutInfo.latestMonth(listOf(c, b, a)))   // reversed order
        assertNull(AboutInfo.latestMonth(emptyList()))
    }

    @Test
    fun theUpdateDayIsTheCairoDayNotTheUtcDay() {
        // 22:30 UTC on 10 Dec is already 11 Dec in Cairo (UTC+2 in winter).
        val millis = Instant.parse("2026-12-10T22:30:00Z").toEpochMilli()
        assertEquals("11 ديسمبر 2026", AboutInfo("v", "c", millis, null).lastUpdateText())
    }
}
