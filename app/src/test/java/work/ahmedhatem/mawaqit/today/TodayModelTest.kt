package work.ahmedhatem.mawaqit.today

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.HijriDate
import work.ahmedhatem.mawaqit.engine.FastingReason
import work.ahmedhatem.mawaqit.engine.CityFinder
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator
import work.ahmedhatem.mawaqit.settings.Place
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.ui.dataAgeDays

class TodayModelTest {
    private val calendar = HijriCalendar.bundled()
    private val settings = Settings()
    private fun build(now: LocalDateTime, s: Settings = settings) = TodayModel.build(now, s, calendar)

    @Test
    fun middayShowsSixTimesWithTheNextHighlighted() {
        val m = build(LocalDateTime.of(2026, 11, 25, 12, 30))
        assertEquals(7, m.rows.size)
        assertEquals(DaySlot.entries, m.rows.map { it.slot })
        assertEquals(listOf(DaySlot.ASR), m.rows.filter { it.isNext }.map { it.slot })
        assertEquals(DaySlot.ASR, m.next!!.slot)
        assertEquals(m.rows.map { it.minute }.sorted(), m.rows.map { it.minute })
        assertEquals("القاهرة", m.placeLabel)
        assertTrue(m.dstConfirmed)
    }

    @Test
    fun afterIshaNothingIsHighlightedAndTheNextIsTomorrowsFajr() {
        val m = build(LocalDateTime.of(2026, 11, 25, 23, 0))
        assertTrue(m.rows.none { it.isNext })
        assertEquals(DaySlot.FAJR, m.next!!.slot)
        assertEquals(LocalDate.of(2026, 11, 26), m.next!!.date)
    }

    @Test
    fun afterFajrTheNextIsMakruhThenAfterItTheMorningAndDuhaRow() {
        val times = PrayerCalculator.timesFor(LocalDate.of(2026, 11, 25), CityFinder.DEFAULT)
        val sunrise = times[Prayer.SUNRISE]
        fun at(minute: Int) = build(LocalDateTime.of(2026, 11, 25, minute / 60, minute % 60, 30))
        // from Fajr until sunrise: the next row is the makruh row
        for (minute in listOf(times[Prayer.FAJR] + 1, sunrise - 1)) {
            val m = at(minute)
            assertEquals("minute $minute", DaySlot.MAKRUH, m.next!!.slot)
            assertEquals(listOf(DaySlot.MAKRUH), m.rows.filter { it.isNext }.map { it.slot })
            assertEquals(DaySlot.MAKRUH, m.remaining!!.first)
            assertEquals(m.next!!.minutesUntil, m.remaining!!.second)
        }
        // while the makruh period runs: the next row is "الصبح والضحى"
        for (minute in listOf(sunrise, sunrise + 1)) {
            val m = at(minute)
            assertEquals("minute $minute", DaySlot.DUHA, m.next!!.slot)
            assertEquals(DaySlot.DUHA, m.remaining!!.first)
        }
        // then Dhuhr
        assertEquals(DaySlot.DHUHR, at(sunrise + Settings().makruhMinutes + 5).next!!.slot)
    }

    @Test
    fun fastingDayShowsItsReasonAndTomorrowOnlyFromMaghrib() {
        // 2026-11-25 is Wednesday 15 Jumada I 1448: a white day; tomorrow is Thursday.
        val noon = build(LocalDateTime.of(2026, 11, 25, 12, 0))
        assertEquals(listOf(FastingReason.WHITE_DAY), noon.fasting.reasons)
        assertTrue(noon.fasting.certain)
        assertNull(noon.tomorrowFasting)
        val maghrib = PrayerCalculator.timesFor(LocalDate.of(2026, 11, 25), CityFinder.DEFAULT)[Prayer.MAGHRIB]
        val before = build(LocalDateTime.of(2026, 11, 25, (maghrib - 1) / 60, (maghrib - 1) % 60))
        assertNull(before.tomorrowFasting)
        val at = build(LocalDateTime.of(2026, 11, 25, maghrib / 60, maghrib % 60))
        assertEquals(listOf(FastingReason.THURSDAY), at.tomorrowFasting!!.reasons)
    }

    @Test
    fun theLookOfAConfirmedMonthStartsAtMaghribOfTheEveningBefore() {
        // 2025-03-01 is the official 1 Ramadan 1446.
        val eve = LocalDate.of(2025, 2, 28)
        val maghrib = PrayerCalculator.timesFor(eve, CityFinder.DEFAULT)[Prayer.MAGHRIB]
        assertEquals(8, build(eve.atTime((maghrib - 1) / 60, (maghrib - 1) % 60)).lookMonth)
        assertEquals(9, build(eve.atTime(maghrib / 60, maghrib % 60)).lookMonth)
        assertEquals(8, TodayModel.forDate(eve, settings, calendar).lookMonth)
    }

    @Test
    fun anEstimatedMonthDoesNotTakeOverOnItsFirstDay() {
        val first = generateSequence(LocalDate.of(2030, 3, 1)) { it.plusDays(1) }.first { calendar.dateOf(it).day == 1 }
        val old = calendar.dateOf(first.minusDays(1)).month
        assertEquals(old, build(first.minusDays(1).atTime(23, 0)).lookMonth)
        assertEquals(old, build(first.atTime(12, 0)).lookMonth)
        assertEquals(calendar.dateOf(first).month, build(first.plusDays(1).atTime(12, 0)).lookMonth)
    }

    @Test
    fun noFastingLineWhenTheDayAndTomorrowAreNotRecommended() {
        // 2026-11-27 is Friday 17 Jumada I and tomorrow is Saturday 18: neither is recommended.
        val m = build(LocalDateTime.of(2026, 11, 27, 21, 0))
        assertNull(m.fastingLine(null))
        assertNull(m.tomorrowFastingLine(null))
    }

    @Test
    fun anUncertainHijriDayMakesTheFastingInfoUncertain() {
        val m = build(LocalDateTime.of(2030, 3, 4, 12, 0)) // a Monday, far outside the bundled data
        assertFalse(m.hijri.certain)
        assertFalse(m.fasting.certain)
        assertTrue(FastingReason.MONDAY in m.fasting.reasons)
    }

    @Test
    fun aDayWithTwoPossibleDatesSaysOnlyWhatBothGiveAndAsAnEstimate() {
        val m = build(LocalDateTime.of(2026, 11, 25, 12, 0))
        // The other date is not a white day, so nothing is left of Wednesday's reasons.
        assertNull(m.fastingLine(HijriDate(1448, 6, 1, certain = false)))
        // Both dates are white days: the reason stays, marked as an estimate.
        val both = m.fastingLine(HijriDate(1448, 6, 14, certain = false))!!
        assertEquals(listOf(FastingReason.WHITE_DAY), both.reasons)
        assertFalse(both.certain)
        // The other date may be a forbidden one (1 Shawwal): no line at all.
        assertNull(m.fastingLine(HijriDate(1448, 10, 1, certain = false)))
    }

    @Test
    fun aChosenDayHasNoTomorrowReminder() {
        val m = TodayModel.forDate(LocalDate.of(2026, 11, 25), settings, calendar)
        assertTrue(m.fasting.recommended)
        assertNull(m.tomorrowFasting)
    }

    @Test
    fun hijriDateMatchesTheOfficialOne() {
        val m = build(LocalDateTime.of(2026, 11, 23, 12, 0))
        assertEquals(13, m.hijri.day)
        assertEquals(6, m.hijri.month)
        assertEquals(1448, m.hijri.year)
        assertTrue(m.hijri.certain)
        assertFalse(build(LocalDateTime.of(2030, 3, 1, 12, 0)).hijri.certain)
    }

    @Test
    fun makruhEndsAfterSunriseByTheChosenMinutes() {
        val sunrise = PrayerCalculator.timesFor(LocalDate.of(2026, 11, 25), CityFinder.DEFAULT)[Prayer.SUNRISE]
        for (minutes in Settings.MAKRUH_CHOICES) {
            val m = build(LocalDateTime.of(2026, 11, 25, 9, 0), Settings(makruhMinutes = minutes))
            assertEquals(sunrise + minutes, m.makruhEndsAt)
        }
    }

    @Test
    fun anotherPlaceChangesTheTimes() {
        val aswan = Settings(place = Place.ofCity("أسوان")!!)
        val a = build(LocalDateTime.of(2026, 11, 25, 9, 0), aswan)
        val c = build(LocalDateTime.of(2026, 11, 25, 9, 0))
        assertEquals("أسوان", a.placeLabel)
        assertTrue(a.rows.map { it.minute } != c.rows.map { it.minute })
        val point = Settings(place = Place.ofPoint(30.46, 31.18)!!)
        assertTrue(build(LocalDateTime.of(2026, 11, 25, 9, 0), point).placeLabel.startsWith("قريب من"))
    }

    @Test
    fun summerRuleOfAnUnconfirmedYearIsFlagged() {
        assertFalse(build(LocalDateTime.of(2031, 7, 1, 12, 0)).dstConfirmed)
        assertTrue(build(LocalDateTime.of(2026, 7, 1, 12, 0)).dstConfirmed)
    }

    @Test
    fun anInstantIsReadInEgyptTimeAndIsNotTiedToThePhoneZone() {
        val saved = java.util.TimeZone.getDefault()
        try {
            for (zone in listOf("UTC", "America/Los_Angeles", "Asia/Tokyo")) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
                val m = TodayModel.build(Instant.parse("2026-11-25T22:30:00Z"), settings, calendar)   // 00:30 on the 26th in Egypt
                assertEquals(zone, LocalDate.of(2026, 11, 26), m.date)
            }
        } finally {
            java.util.TimeZone.setDefault(saved)
        }
    }

    @Test
    fun theDayChangesAtMidnightWithItsOwnTimes() {
        val before = build(LocalDateTime.of(2026, 11, 25, 23, 59, 59))
        val after = build(LocalDateTime.of(2026, 11, 26, 0, 0, 0))
        assertEquals(LocalDate.of(2026, 11, 25), before.date)
        assertEquals(LocalDate.of(2026, 11, 26), after.date)
        assertEquals(DaySlot.FAJR, after.next!!.slot)
        assertTrue(after.rows.first().isNext)
    }

    @Test
    fun dataAgeShowsOnlyWhenOlderThanAMonth() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(null, dataAgeDays(null, 5 * day))
        assertEquals(null, dataAgeDays(0, 30 * day))
        assertEquals(31, dataAgeDays(0, 31 * day))
        assertEquals(100, dataAgeDays(0, 100 * day))
        assertEquals(null, dataAgeDays(10 * day, 0))   // the clock went back
    }

    @Test
    fun aChosenDayHasNoCountdownAndNothingHighlighted() {
        val m = TodayModel.forDate(LocalDate.of(2025, 3, 1), settings, calendar)
        assertNull(m.next)
        assertTrue(m.rows.none { it.isNext })
        assertEquals(7, m.rows.size)
        assertEquals(1, m.hijri.day)
        assertEquals(9, m.hijri.month)
        assertEquals(1446, m.hijri.year)
    }

    @Test
    fun countdownAcrossTheRepeatedOctoberHourUsesRealElapsedTime() {
        // 2026-10-29 is the last Thursday of October: clocks go back at 24:00 -> 23:00 local, so that hour happens twice.
        // 20:30Z is 23:30 summer time (first pass); 21:30Z is 23:30 winter time (second pass).
        for (text in listOf("2026-10-29T20:30:00Z", "2026-10-29T21:30:00Z")) {
            val before = Instant.parse(text)
            val n = TodayModel.build(before, settings, calendar).next!!
            val target = work.ahmedhatem.mawaqit.engine.EgyptClock.toInstant(n.date.atStartOfDay().plusMinutes(n.minute.toLong()))
            assertEquals(DaySlot.FAJR, n.slot)
            assertEquals(text, java.time.Duration.between(before, target).seconds, n.secondsUntil.toLong())
        }
    }

    @Test
    fun liveDayMarksTheCurrentRowWithItsStrength() {
        val m = build(LocalDateTime.of(2026, 11, 25, 12, 30))
        val current = m.rows.single { it.isCurrent }
        assertEquals(DaySlot.DHUHR, current.slot)
        assertTrue(current.intensity > 0f && current.intensity < 1f)
        assertEquals(1f, m.rows.sumOf { it.intensity.toDouble() }.toFloat(), 0.001f)
    }
}
