package work.ahmedhatem.mawaqit.widget

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun alwaysOnePreviousAndSevenFollowingInTimeOrder() {
        // Every ten minutes over three days, across midnight and the summer-time changes of other dates alike.
        var instant = at(day, 0, 0)
        val end = instant.plus(Duration.ofDays(3))
        while (instant < end) {
            val model = build(instant)
            assertEquals(7, model.following.size)
            val all = listOf(model.previous) + model.following
            assertTrue("in order at $instant", all.zipWithNext().all { (a, b) -> a.instant < b.instant })
            assertTrue("previous is reached at $instant", model.previous.instant <= instant)
            assertTrue("first following is ahead at $instant", model.following.first().instant > instant)
            instant = instant.plus(Duration.ofMinutes(10))
        }
    }

    @Test
    fun theSevenRowsFollowEachOtherAroundTheClock() {
        val order = WidgetSlot.entries
        val model = build(at(day, 15, 0))
        val all = listOf(model.previous) + model.following
        // Each entry is the slot after the one before it, wrapping from the last of one day to the first of the next.
        all.zipWithNext().forEach { (a, b) ->
            assertEquals(order[(a.slot.ordinal + 1) % order.size], b.slot)
        }
    }

    @Test
    fun theForbiddenPeriodIsNamedAsInTheSpec() {
        assertEquals("النهي عن الصلاة", WidgetSlot.MAKRUH.arabicName)
    }

    @Test
    fun theForbiddenPeriodIsTheSecondRowRightAfterTheFajrAsInTheApp() {
        // Decision 139: the widget's second row is the app's second row; the sunrise has no row of its own.
        val model = build(at(day, 3, 0))
        assertEquals(WidgetSlot.FAJR, model.following[0].slot)
        assertEquals(WidgetSlot.MAKRUH, model.following[1].slot)
        assertEquals(WidgetSlot.DUHA, model.following[2].slot)
        assertEquals(WidgetSlot.DHUHR, model.following[3].slot)
        assertEquals(7, WidgetSlot.entries.size)
    }

    @Test
    fun theMorningRowStartsWhereTheForbiddenPeriodEndsAndRunsToDhuhr() {
        // Decision 140: "الصبح والضحى" is the third row, as in the app; it starts when the forbidden period ends.
        for (minutes in listOf(10, 15, 25)) {
            val model = WidgetModel.build(at(day, 3, 0), lat, lon, minutes)
            val forbidden = model.following.first { it.slot == WidgetSlot.MAKRUH }
            val morning = model.following.first { it.slot == WidgetSlot.DUHA }
            assertEquals(forbidden.untilMinute, morning.minute)
            assertNull(morning.untilMinute)
            assertTrue(morning.instant < model.following.first { it.slot == WidgetSlot.DHUHR }.instant)
        }
    }

    @Test
    fun withRoomForOneLineTheComingRowIsShownNotThePassedOne() {
        val model = build(at(day, 6, 0))
        // After the Fajr and before the sunrise (6:00 in Cairo in December): the Fajr has passed, the forbidden period is the coming row.
        assertEquals(listOf(model.following.first()), visibleEntries(model, 1))
        assertEquals(WidgetSlot.MAKRUH, visibleEntries(model, 1).single().slot)
        // Two lines or more keep the passed row first, then the coming ones in order.
        assertEquals(listOf(model.previous) + model.following.take(2), visibleEntries(model, 3))
        assertEquals(listOf(model.previous) + model.following, visibleEntries(model, 8))
    }

    @Test
    fun theForbiddenPeriodStartsAtTheSunriseAndEndsAfterTheChosenMinutes() {
        val model = build(at(day, 3, 0))
        val period = model.following.first { it.slot == WidgetSlot.MAKRUH }
        val sunrise = work.ahmedhatem.mawaqit.engine.PrayerCalculator.timesFor(day, lat, lon)[work.ahmedhatem.mawaqit.engine.Prayer.SUNRISE]
        assertEquals(sunrise, period.minute)
        assertEquals(sunrise + makruh, period.untilMinute)
        assertEquals(day, period.date)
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
        val short = WidgetModel.build(at(day, 3, 0), lat, lon, 10).following.first { it.slot == WidgetSlot.MAKRUH }
        val long = WidgetModel.build(at(day, 3, 0), lat, lon, 25).following.first { it.slot == WidgetSlot.MAKRUH }
        assertEquals(15, long.untilMinute!! - short.untilMinute!!)
        assertEquals(short.minute, long.minute)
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

    @Test
    fun aSmallWidgetIsDrawnAgainAtTheNextMinuteOtherwiseAtTheModelRefresh() {
        val now = at(day, 22, 30)
        val model = build(now)
        assertEquals(WidgetUpdater.nextMinuteStart(now), WidgetUpdater.nextRefresh(model, now, small = true))
        assertEquals(WidgetModel.refreshAt(model, now), WidgetUpdater.nextRefresh(model, now, small = false))
        // In the last minute of the day the next whole minute is midnight itself.
        val late = at(day, 23, 59).plusSeconds(30)
        assertEquals(WidgetModel.nextMidnight(late), WidgetUpdater.nextRefresh(build(late), late, small = true))
    }

    @Test
    fun theAlarmIsMidnightWhenOnlyTheHijriWidgetIsPlacedOtherwiseTheModelRefresh() {
        val now = at(day, 22, 30)
        val model = build(now)
        assertEquals(WidgetModel.nextMidnight(now), WidgetUpdater.nextAlarm(null, now, small = false))
        // With the month's look on, the Hijri widget also draws at a coming Maghrib, never at a passed one.
        assertEquals(now.plusSeconds(60), WidgetUpdater.nextAlarm(null, now, small = false, maghrib = now.plusSeconds(60)))
        assertEquals(WidgetModel.nextMidnight(now), WidgetUpdater.nextAlarm(null, now, small = false, maghrib = now))
        assertEquals(WidgetModel.refreshAt(model, now), WidgetUpdater.nextAlarm(model, now, small = false))
        assertEquals(WidgetUpdater.nextMinuteStart(now), WidgetUpdater.nextAlarm(model, now, small = true))
    }
}

class WidgetTextTest {
    @Test
    fun aSingleMomentShowsOneTimeAndAPeriodShowsFromAndTo() {
        val day = LocalDate.of(2026, 12, 7)
        assertEquals("4:35 م", WidgetEntry(WidgetSlot.ASR, day, 16 * 60 + 35).timeText())
        assertEquals("6:00 ص - 6:25 ص", WidgetEntry(WidgetSlot.MAKRUH, day, 6 * 60, untilMinute = 6 * 60 + 25).timeText())
    }

    @Test
    fun aWideWidgetAtTheSmallestHeightFitsTheNormalDateAndThreeLines() {
        val layout = tallLayout(300f, 136f, fontScale = 1f, dateChars = ESTIMATED_DATE_CHARS)
        assertEquals(ENTRY_SP, layout.entrySp, 0.001f)
        assertEquals(DATE_SP, layout.dateSp!!, 0.001f)
        assertEquals(3, layout.lines)
    }

    @Test
    fun aTallerWidgetShowsMoreLinesAtTheNormalSizeUpToEight() {
        assertEquals(4, tallLayout(300f, 180f, 1f, ESTIMATED_DATE_CHARS).lines)
        assertEquals(5, tallLayout(300f, 180f, 1f, dateChars = 0).lines)
        assertEquals(8, tallLayout(300f, 1000f, 1f, ESTIMATED_DATE_CHARS).lines)
        assertEquals(ENTRY_SP, tallLayout(300f, 1000f, 1f, ESTIMATED_DATE_CHARS).entrySp, 0.001f)
    }

    @Test
    fun aLargerFontShrinksTheTextBeforeAnythingIsCutOff() {
        val layout = tallLayout(300f, 136f, fontScale = 1.3f, dateChars = ESTIMATED_DATE_CHARS)
        assertTrue("shrunk", layout.entrySp < ENTRY_SP && layout.entrySp >= MIN_ENTRY_SP)
        assertTrue("date kept", layout.dateSp != null)
        assertEquals(3, layout.lines)
    }

    @Test
    fun theDateGoesOnlyWhenEvenTheSmallestTextCannotHoldIt() {
        val layout = tallLayout(300f, 136f, fontScale = 2f, dateChars = ESTIMATED_DATE_CHARS)
        assertEquals(null, layout.dateSp)
        assertEquals(MIN_ENTRY_SP, layout.entrySp, 0.001f)
        assertEquals(3, layout.lines)
    }

    @Test
    fun aNarrowWidgetWrapsTheDateSoItNeedsMoreHeight() {
        // At 110 dp the date has 78 dp of room: three lines at 14 sp, so the smallest size has no room for it.
        assertEquals(3, tallDateLines(ESTIMATED_DATE_CHARS, DATE_SP, 1f, 110f))
        assertEquals(null, tallLayout(110f, 136f, 1f, ESTIMATED_DATE_CHARS).dateSp)
        // The same height with room for the date on one line keeps it.
        assertTrue(tallLayout(300f, 136f, 1f, ESTIMATED_DATE_CHARS).dateSp != null)
        // A little taller and a little wider: the date wraps to two lines and stays.
        assertEquals(2, tallDateLines(ESTIMATED_DATE_CHARS, DATE_SP, 1f, 150f))
        assertTrue(tallLayout(150f, 220f, 1f, ESTIMATED_DATE_CHARS).dateSp != null)
        // The official date is shorter than the estimated one, so it wraps less.
        assertTrue(tallDateLines(OFFICIAL_DATE_CHARS, DATE_SP, 1f, 110f) < tallDateLines(ESTIMATED_DATE_CHARS, DATE_SP, 1f, 110f))
    }

    @Test
    fun theFontScaleWrapsTheDateMoreAndWithoutADateTheLimitsHold() {
        assertTrue(tallDateLines(ESTIMATED_DATE_CHARS, DATE_SP, 2f, 200f) > tallDateLines(ESTIMATED_DATE_CHARS, DATE_SP, 1f, 200f))
        assertEquals(3, tallLayout(300f, 0f, 1f, dateChars = 0).lines)
        assertEquals(8, tallLayout(300f, 1000f, 1f, dateChars = 0).lines)
        // A scale below 1 is not trusted to shrink a line.
        assertEquals(tallLayout(300f, 300f, 1f, ESTIMATED_DATE_CHARS), tallLayout(300f, 300f, 0.5f, ESTIMATED_DATE_CHARS))
    }

    @Test
    fun nothingOverflowsFromTheMinimumResizeSizeUp() {
        for (chars in listOf(OFFICIAL_DATE_CHARS, ESTIMATED_DATE_CHARS)) {
            var width = 110f
            while (width <= 320f) {
                var height = 136f
                while (height <= 600f) {
                    var scale = 1f
                    while (scale <= 2f) {
                        val layout = tallLayout(width, height, scale, chars)
                        val dateRow = layout.dateSp?.let { tallDateRowDp(chars, it, scale, width) } ?: 0f
                        val needed = 16f + dateRow + layout.lines * tallEntryRowDp(layout.entrySp, scale, width)
                        assertTrue("width $width height $height scale $scale chars $chars needs $needed", needed <= height + 0.01f)
                        // A narrow widget stacks the rows (decision 144) and may hold fewer than three.
                        assertTrue(layout.lines in (if (layout.stacked) 1 else 3)..8)
                        scale += 0.1f
                    }
                    height += 6f
                }
                width += 10f
            }
        }
    }

    @Test
    fun theProhibitedTimeRowIsTallerThanANormalRowAndGrowsWhenTheWidgetGetsNarrower() {
        assertTrue(tallMakruhRowDp(ENTRY_SP, 1f, 300f) > tallRowDp(ENTRY_SP, 1f))
        assertTrue(tallMakruhRowDp(ENTRY_SP, 1f, 110f) > tallMakruhRowDp(ENTRY_SP, 1f, 300f))
        assertTrue(tallMakruhRowDp(ENTRY_SP, 2f, 200f) > tallMakruhRowDp(ENTRY_SP, 1f, 200f))
    }

    @Test
    fun aMakruhRowInTheListLeavesRoomForItSoNothingOverflows() {
        // The makruh row can be the passed row or any of the seven coming ones (decisions 138 and 140).
        for (position in -1..7) {
            val flags = List(8) { it == position }
            for (chars in listOf(0, OFFICIAL_DATE_CHARS, ESTIMATED_DATE_CHARS)) {
                var width = 110f
                while (width <= 320f) {
                    var height = 136f
                    while (height <= 600f) {
                        var scale = 1f
                        while (scale <= 2f) {
                            val layout = tallLayout(width, height, scale, chars, flags)
                            val dateRow = layout.dateSp?.let { tallDateRowDp(chars, it, scale, width) } ?: 0f
                            // One line is the coming row in the normal one-line form, whatever kind it is (visibleEntries).
                            val rows = if (layout.lines == 1) tallEntryRowDp(layout.entrySp, scale, width, flags[1]).toDouble() else flags.take(layout.lines).sumOf {
                                (if (it) tallMakruhRowDp(layout.entrySp, scale, width) else tallEntryRowDp(layout.entrySp, scale, width)).toDouble()
                            }
                            val needed = 16f + dateRow + rows.toFloat()
                            assertTrue(
                                "makruh at $position width $width height $height scale $scale chars $chars lines ${layout.lines} needs $needed",
                                needed <= height + 0.01f,
                            )
                            assertTrue(layout.lines in 1..8)
                            // Three rows are kept from 200 x 240 dp up with a font up to 150%; below that the tall row may leave fewer.
                            if (!layout.stacked && scale <= 1.5f && width >= 200f && height >= 240f) assertTrue("only ${layout.lines} rows at $width x $height scale $scale", layout.lines >= 3)
                            scale += 0.25f
                        }
                        height += 12f
                    }
                    width += 10f
                }
            }
        }
    }

    private companion object {
        /** "10 جمادى الآخرة 1448" and the same with " (تقديري)". */
        const val OFFICIAL_DATE_CHARS = 20
        const val ESTIMATED_DATE_CHARS = 29
    }
}
