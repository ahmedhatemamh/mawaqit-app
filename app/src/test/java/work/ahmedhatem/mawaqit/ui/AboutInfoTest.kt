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
    fun theUpdateDayIsTheCairoDayNotTheUtcDay() {
        // 22:30 UTC on 10 Dec is already 11 Dec in Cairo (UTC+2 in winter).
        val millis = Instant.parse("2026-12-10T22:30:00Z").toEpochMilli()
        assertEquals("11 ديسمبر 2026", AboutInfo("v", "c", millis, null).lastUpdateText())
    }
}
