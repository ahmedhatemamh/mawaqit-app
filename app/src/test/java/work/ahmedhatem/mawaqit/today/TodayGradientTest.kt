package work.ahmedhatem.mawaqit.today

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

class TodayGradientTest {
    private val MAKRUH = work.ahmedhatem.mawaqit.settings.Settings().makruhMinutes
    private val place = work.ahmedhatem.mawaqit.settings.Settings().place
    private val day = LocalDate.of(2026, 11, 25)
    private val times = PrayerCalculator.timesFor(day, place.latitude, place.longitude)

    private fun at(minute: Int, seconds: Int = 0): Instant = EgyptClock.toInstant(day.atStartOfDay().plusMinutes(minute.toLong()).plusSeconds(seconds.toLong()))
    private fun gradient(instant: Instant) = TodayGradient.at(instant, place.latitude, place.longitude, MAKRUH)

    @Test
    fun atTheAdhanTheCurrentIsFullAndTheNextIsEmpty() {
        val g = gradient(at(times[Prayer.ASR]))
        assertEquals(DaySlot.ASR, g.current)
        assertEquals(DaySlot.MAGHRIB, g.next)
        assertEquals(1f, g.currentIntensity, 0.001f)
        assertEquals(0f, g.nextIntensity, 0.001f)
        assertEquals(1f, g.intensityOf(DaySlot.ASR), 0.001f)
        assertEquals(0f, g.intensityOf(DaySlot.ISHA), 0.001f)
    }

    @Test
    fun halfwayTheTwoAreHalfEach() {
        val start = times[Prayer.ASR]
        val end = times[Prayer.MAGHRIB]
        val g = gradient(at(start, (end - start) * 30))
        assertEquals(0.5f, g.currentIntensity, 0.001f)
        assertEquals(0.5f, g.nextIntensity, 0.001f)
    }

    @Test
    fun theStrengthsAlwaysAddUpToOneAndFollowTheSpecExamples() {
        val start = times[Prayer.ASR]
        val span = (times[Prayer.MAGHRIB] - start) * 60
        for (elapsed in listOf(0, 1, span / 4, span / 2, span - 1)) {
            val g = gradient(at(start, elapsed))
            assertEquals(1f, g.currentIntensity + g.nextIntensity, 0.001f)
        }
        // 125 of 139 minutes left is about 90% (the request rounds its examples).
        val g = gradient(at(start, span * (139 - 125) / 139))
        assertEquals(0.9f, g.currentIntensity, 0.01f)
    }

    @Test
    fun oneSecondBeforeTheNextTheCurrentIsNearlyEmpty() {
        val g = gradient(at(times[Prayer.MAGHRIB], -1))
        assertEquals(DaySlot.ASR, g.current)
        assertTrue(g.currentIntensity < 0.01f)
        assertTrue(g.nextIntensity > 0.99f)
    }

    @Test
    fun beforeFajrFajrRisesAndYesterdaysIshaIsStillCurrent() {
        val g = gradient(at(times[Prayer.FAJR] - 30))
        assertEquals(DaySlot.ISHA, g.current)
        assertEquals(DaySlot.FAJR, g.next)
        assertTrue(g.nextIntensity > 0f && g.nextIntensity < 1f)
        assertTrue(g.intensityOf(DaySlot.ISHA) > 0f)
        assertEquals(1f, g.currentIntensity + g.nextIntensity, 0.001f)
    }

    @Test
    fun justAfterMidnightIshaIsStillCurrent() {
        val g = gradient(at(1))
        assertEquals(DaySlot.ISHA, g.current)
        assertEquals(DaySlot.FAJR, g.next)
    }

    @Test
    fun lessThanASecondBeforeARowStillCountsOneMinute() {
        val start = at(times[Prayer.DHUHR])
        val next = TodayGradient.nextPrayerSlot(start.minusMillis(980), place.latitude, place.longitude, MAKRUH)
        assertEquals(DaySlot.DHUHR, next.slot)
        assertEquals(1, next.secondsUntil)
        assertEquals(1, next.minutesUntil)
        val atStart = TodayGradient.nextPrayerSlot(start, place.latitude, place.longitude, MAKRUH)
        assertEquals(DaySlot.ASR, atStart.slot)
    }

    @Test
    fun afterIshaOnlyIshaFallsAndNothingRises() {
        val g = gradient(at(times[Prayer.ISHA] + 30))
        assertEquals(DaySlot.ISHA, g.current)
        assertNull(g.next)
        assertTrue(g.currentIntensity in 0.01f..0.99f)
    }

    @Test
    fun otherDaysHaveNoStrength() {
        val m = TodayModel.forDate(day, work.ahmedhatem.mawaqit.settings.Settings(), work.ahmedhatem.mawaqit.engine.HijriCalendar.bundled())
        assertTrue(m.rows.all { !it.isCurrent && it.intensity == 0f })
    }

    @Test
    fun makruhRowRunsUntilTheEndOfTheDiscouragedPeriodThenDuhaUntilDhuhr() {
        val sunrise = times[Prayer.SUNRISE]
        val during = gradient(at(sunrise + MAKRUH / 2))
        assertEquals(DaySlot.MAKRUH, during.current)
        assertEquals(DaySlot.DUHA, during.next)
        val afterEnd = gradient(at(sunrise + MAKRUH))
        assertEquals(DaySlot.DUHA, afterEnd.current)
        assertEquals(DaySlot.DHUHR, afterEnd.next)
        assertEquals(1f, afterEnd.currentIntensity, 0.001f)
    }

    @Test
    fun afterIshaTheFollowingRowIsTomorrowsFajrWithTheSecondsLeft() {
        val g = gradient(at(times[Prayer.ISHA] + 30))
        assertEquals(DaySlot.FAJR, g.following)
        assertTrue(g.secondsToFollowing > 3600)
    }
}
