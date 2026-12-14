package work.ahmedhatem.mawaqit.widget

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.EgyptClock

class WidgetModelTest {
    // Cairo.
    private val lat = 30.0444
    private val lon = 31.2357
    private val makruh = 25

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant =
        EgyptClock.toInstant(LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)))

    private fun build(instant: Instant) = WidgetModel.build(instant, lat, lon, makruh)

    private val day = LocalDate.of(2026, 12, 7)

    @Test
    fun alwaysOnePreviousAndSixFollowingInTimeOrder() {
        // Every ten minutes over three days, across midnight and the summer-time changes of other dates alike.
        var instant = at(day, 0, 0)
        val end = instant.plus(Duration.ofDays(3))
        while (instant < end) {
            val model = build(instant)
            assertEquals(6, model.following.size)
            val all = listOf(model.previous) + model.following
            assertTrue("in order at $instant", all.zipWithNext().all { (a, b) -> a.instant < b.instant })
            assertTrue("previous is reached at $instant", model.previous.instant <= instant)
            assertTrue("first following is ahead at $instant", model.following.first().instant > instant)
            instant = instant.plus(Duration.ofMinutes(10))
        }
    }

    @Test
    fun theSevenMomentsFollowEachOtherAroundTheClock() {
        val order = WidgetSlot.entries
        val model = build(at(day, 15, 0))
        val all = listOf(model.previous) + model.following
        // Each entry is the slot after the one before it, wrapping from the last of one day to the first of the next.
        all.zipWithNext().forEach { (a, b) ->
            assertEquals(order[(a.slot.ordinal + 1) % order.size], b.slot)
        }
    }

    @Test
    fun theDhuhrIsListedAfterTheForbiddenPeriod() {
        val model = build(at(day, 5, 0))
        val slots = model.following.map { it.slot }
        assertTrue(slots.indexOf(WidgetSlot.MAKRUH) < slots.indexOf(WidgetSlot.DHUHR))
        assertTrue(slots.indexOf(WidgetSlot.SUNRISE) < slots.indexOf(WidgetSlot.MAKRUH))
    }

    @Test
    fun theForbiddenPeriodEndsAtSunrisePlusTheChosenMinutes() {
        val model = build(at(day, 5, 0))
        val sunrise = model.following.first { it.slot == WidgetSlot.SUNRISE }
        val end = model.following.first { it.slot == WidgetSlot.MAKRUH }
        assertEquals(sunrise.minute + makruh, end.minute)
        // It is shown as a period: from the sunrise to that end.
        assertEquals(sunrise.minute, end.fromMinute)
        assertEquals(sunrise.date, end.date)
    }

    @Test
    fun afterTheLastTimeOfTheDayTheListContinuesIntoTomorrow() {
        val model = build(at(day, 23, 59))
        assertEquals(WidgetSlot.ISHA, model.previous.slot)
        assertEquals(day.plusDays(1), model.following.first().date)
        assertEquals(WidgetSlot.FAJR, model.following.first().slot)
    }

    @Test
    fun aMomentCountsAsReachedFromTheStartOfItsMinute() {
        val before = build(at(day, 12, 0))
        val dhuhr = (listOf(before.previous) + before.following).first { it.slot == WidgetSlot.DHUHR }
        val atStart = build(dhuhr.instant)
        assertEquals(WidgetSlot.DHUHR, atStart.previous.slot)
        val justBefore = build(dhuhr.instant.minusSeconds(1))
        assertEquals(WidgetSlot.DHUHR, justBefore.following.first().slot)
    }

    @Test
    fun theWidgetChangesAtTheFirstFollowingMoment() {
        val model = build(at(day, 10, 30))
        assertEquals(model.following.first().instant, model.changesAt)
        assertTrue(model.changesAt > at(day, 10, 30))
    }

    @Test
    fun aLongerForbiddenPeriodMovesItsEndLater() {
        val short = WidgetModel.build(at(day, 5, 0), lat, lon, 10).following.first { it.slot == WidgetSlot.MAKRUH }
        val long = WidgetModel.build(at(day, 5, 0), lat, lon, 25).following.first { it.slot == WidgetSlot.MAKRUH }
        assertEquals(15, long.minute - short.minute)
    }

    // Month 7 official from 2026-12-10; month 9 official from 2027-02-08, so month 8 (from 2027-01-09) is estimated.
    private val calendar = work.ahmedhatem.mawaqit.engine.HijriCalendar(
        listOf(
            work.ahmedhatem.mawaqit.engine.HijriMonthStart(1448, 7, LocalDate.of(2026, 12, 10)),
            work.ahmedhatem.mawaqit.engine.HijriMonthStart(1448, 9, LocalDate.of(2027, 2, 8)),
        ),
    )

    @Test
    fun theHijriLineShowsTheOfficialDateWithoutALabel() {
        assertEquals("1 رجب 1448", WidgetModel.hijriText(calendar, at(LocalDate.of(2026, 12, 10), 12, 0), "(تقديري)"))
    }

    @Test
    fun theHijriLineMarksAnEstimatedMonth() {
        val text = WidgetModel.hijriText(calendar, at(LocalDate.of(2027, 1, 9), 12, 0), "(تقديري)")
        assertEquals("1 شعبان 1448 (تقديري)", text)
    }

    @Test
    fun theHijriDateFlipsAtMidnightNotAtMaghrib() {
        // Day 30 of month 7 is 2027-01-08: still the 30th at 23:59, the 1st of the next month at 00:00.
        assertEquals(30, calendar.dateOf(LocalDate.of(2027, 1, 8)).day)
        assertTrue(WidgetModel.hijriText(calendar, at(LocalDate.of(2027, 1, 8), 23, 59), "x").startsWith("30 "))
        assertTrue(WidgetModel.hijriText(calendar, at(LocalDate.of(2027, 1, 9), 0, 0), "x").startsWith("1 "))
    }

    @Test
    fun theGregorianLineHasTheWeekdayAndTheDate() {
        // 2026-12-14 is a Monday.
        assertEquals("الاثنين 14 ديسمبر 2026", WidgetModel.gregorianText(at(LocalDate.of(2026, 12, 14), 12, 0)))
    }

    @Test
    fun theNextMidnightIsTheStartOfTheNextCairoDay() {
        assertEquals(at(LocalDate.of(2026, 12, 8), 0, 0), WidgetModel.nextMidnight(at(day, 23, 59)))
        assertEquals(at(LocalDate.of(2026, 12, 8), 0, 0), WidgetModel.nextMidnight(at(day, 0, 0)))
    }

    @Test
    fun theWidgetIsDrawnAgainAtMidnightWhenThatComesBeforeThePrayer() {
        // After Isha the next moment is tomorrow's Fajr, so midnight comes first.
        val now = at(day, 22, 30)
        val model = build(now)
        assertTrue(model.changesAt > WidgetModel.nextMidnight(now))
        assertEquals(WidgetModel.nextMidnight(now), WidgetModel.refreshAt(model, now))
        // At noon the next prayer comes first.
        val noon = at(day, 9, 0)
        val m2 = build(noon)
        assertEquals(m2.changesAt, WidgetModel.refreshAt(m2, noon))
    }
}

class WidgetTextTest {
    @Test
    fun aSingleMomentShowsOneTimeAndAPeriodShowsFromAndTo() {
        val day = LocalDate.of(2026, 12, 7)
        assertEquals("4:35 م", WidgetEntry(WidgetSlot.ASR, day, 16 * 60 + 35).timeText())
        assertEquals("6:00 ص - 6:25 ص", WidgetEntry(WidgetSlot.MAKRUH, day, 6 * 60 + 25, fromMinute = 6 * 60).timeText())
    }

    @Test
    fun theLinesThatFitStayBetweenThreeAndSeven() {
        assertEquals(3, linesThatFit(0f))
        assertEquals(3, linesThatFit(90f))
        assertEquals(7, linesThatFit(1000f))
        assertTrue(linesThatFit(180f) in 3..7)
        // A larger font makes each line taller, so fewer lines fit the same height; the 3-line floor stays.
        assertEquals(5, linesThatFit(180f, fontScale = 1f))
        assertEquals(3, linesThatFit(180f, fontScale = 2f))
        assertEquals(3, linesThatFit(60f, fontScale = 2f))
        // A scale below 1 is not trusted to shrink a line.
        assertEquals(linesThatFit(300f, 1f), linesThatFit(300f, 0.5f))
    }
}
