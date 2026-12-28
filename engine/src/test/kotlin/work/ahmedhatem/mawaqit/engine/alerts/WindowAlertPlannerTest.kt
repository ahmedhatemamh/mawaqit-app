package work.ahmedhatem.mawaqit.engine.alerts

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.CityFinder
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.EgyptDst
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

class WindowAlertPlannerTest {
    private val cairo = CityFinder.DEFAULT
    private val day = LocalDate.of(2026, 11, 25)
    private fun windows(date: LocalDate = day) = WindowAlertPlanner.windowsOf(date, cairo.latitude, cairo.longitude)
    private fun window(prayer: AlertPrayer, date: LocalDate = day) = windows(date).first { it.prayer == prayer }
    private val dhuhr get() = window(AlertPrayer.DHUHR)
    private fun minutesFromStart(w: PrayerWindow, at: Instant) = Duration.between(w.start, at).toMinutes()

    private fun plan(
        w: PrayerWindow,
        after: AlertGroup = AlertGroup(),
        before: AlertGroup = AlertGroup(),
        prayed: Boolean = false,
        afterCancelled: Boolean = false,
        beforeCancelled: Boolean = false,
    ) = WindowAlertPlanner.plan(w, after, before, prayed, afterCancelled, beforeCancelled)

    // ---- the adhan (DEC-150)

    @Test
    fun theAdhanRingsOnceAtTheStartAndLivesUntilTheNextAlert() {
        val alone = WindowAlertPlanner.plan(dhuhr, AlertGroup(), AlertGroup(), atAdhan = true).single()
        assertEquals(AlertSide.ADHAN, alone.side)
        assertEquals(dhuhr.start, alone.at)
        assertEquals(dhuhr.end, alone.expiresAt)
        val two = WindowAlertPlanner.plan(dhuhr, AlertGroup(listOf(15)), AlertGroup(), atAdhan = true)
        assertEquals(listOf(AlertSide.ADHAN, AlertSide.AFTER), two.map { it.side })
        assertEquals(two[1].at, two[0].expiresAt)
    }

    @Test
    fun aPrayedPrayerHasNoAdhanAndOnlyChosenPrayersHaveOne() {
        assertTrue(WindowAlertPlanner.plan(dhuhr, AlertGroup(), AlertGroup(), prayed = true, atAdhan = true).isEmpty())
        val next = WindowAlertPlanner.upcoming(
            dhuhr.start.minusSeconds(3600), 2, WindowAlertSettings(adhan = setOf(AlertPrayer.ASR)),
            WindowAlertState(), cairo.latitude, cairo.longitude,
        )
        assertEquals(listOf(AlertPrayer.ASR, AlertPrayer.ASR), next.map { it.prayer })
        assertEquals(window(AlertPrayer.ASR).start, next.first().at)
    }

    // ---- the windows

    @Test
    fun windowsRunFromEachTimeToTheNextAndIshaToMidnight() {
        val times = PrayerCalculator.timesFor(day, cairo.latitude, cairo.longitude)
        fun at(p: Prayer) = EgyptClock.toInstant(day.atStartOfDay().plusMinutes(times[p].toLong()))
        assertEquals(at(Prayer.FAJR) to at(Prayer.SUNRISE), window(AlertPrayer.FAJR).let { it.start to it.end })
        assertEquals(at(Prayer.DHUHR) to at(Prayer.ASR), window(AlertPrayer.DHUHR).let { it.start to it.end })
        assertEquals(at(Prayer.ASR) to at(Prayer.MAGHRIB), window(AlertPrayer.ASR).let { it.start to it.end })
        assertEquals(at(Prayer.MAGHRIB) to at(Prayer.ISHA), window(AlertPrayer.MAGHRIB).let { it.start to it.end })
        assertEquals(at(Prayer.ISHA) to EgyptClock.toInstant(day.plusDays(1).atStartOfDay()), window(AlertPrayer.ISHA).let { it.start to it.end })
    }

    // ---- the "after the adhan" group

    @Test
    fun oneAfterAlertWithoutRepeatRingsOnceWithTheGetUpText() {
        val a = plan(dhuhr, after = AlertGroup(listOf(15))).single()
        assertEquals(dhuhr.start.plusSeconds(15 * 60), a.at)
        assertEquals(AlertSide.AFTER, a.side)
        assertNull(a.remainingMinutes)
        assertEquals(dhuhr.end, a.expiresAt)
    }

    @Test
    fun threeAfterAlertsRingOnceEachInOrderAndEachLivesUntilTheNext() {
        val all = plan(dhuhr, after = AlertGroup(listOf(45, 15, 30)))
        assertEquals(listOf(15L, 30L, 45L), all.map { minutesFromStart(dhuhr, it.at) })
        assertEquals(listOf(all[1].at, all[2].at, dhuhr.end), all.map { it.expiresAt })
    }

    @Test
    fun afterAlertsNeedNotBeEvenlySpaced() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15, 20, 90)))
        assertEquals(listOf(15L, 20L, 90L), all.map { minutesFromStart(dhuhr, it.at) })
    }

    @Test
    fun aSingleAfterAlertWithRepeatComesBackEveryIntervalUntilTheWindowEnds() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15))
        assertEquals(15L, minutesFromStart(dhuhr, all.first().at))
        assertTrue(all.zipWithNext().all { (x, y) -> Duration.between(x.at, y.at) == Duration.ofMinutes(15) })
        assertTrue(all.all { it.at < dhuhr.end })
        assertTrue(all.last().at.plusSeconds(15 * 60) >= dhuhr.end)
        assertTrue(all.all { it.remainingMinutes == null })
    }

    @Test
    fun repeatIsIgnoredWithSeveralValues() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15, 45), repeat = true, intervalMinutes = 5))
        assertEquals(2, all.size)
    }

    @Test
    fun valuesBeyondTheWindowAreDroppedAndDuplicatesAreOne() {
        val long = dhuhr.minutes.toInt() + 10
        val all = plan(dhuhr, after = AlertGroup(listOf(15, 15, long)))
        assertEquals(1, all.size)
        // exactly the window length is the next adhan, not inside the window
        assertTrue(plan(dhuhr, after = AlertGroup(listOf(dhuhr.minutes.toInt()))).isEmpty())
    }

    @Test
    fun aRepeatingGroupWithSeveralConfiguredValuesNeverRepeatsEvenIfNormalizationLeavesOne() {
        for (values in listOf(listOf(15, 15), listOf(0, 15))) {
            val all = plan(dhuhr, after = AlertGroup(values, repeat = true, intervalMinutes = 15))
            assertEquals(1, all.size)
            val before = plan(dhuhr, before = AlertGroup(values, repeat = true, intervalMinutes = 5))
            assertEquals(1, before.size)
        }
    }

    // ---- the "before the end" group

    @Test
    fun oneBeforeAlertIsThatManyMinutesBeforeTheEndAndCountsDown() {
        val a = plan(dhuhr, before = AlertGroup(listOf(30))).single()
        assertEquals(dhuhr.end.minusSeconds(30 * 60), a.at)
        assertEquals(AlertSide.BEFORE, a.side)
        assertEquals(30, a.remainingMinutes)
    }

    @Test
    fun aRepeatingBeforeAlertCountsDownToTheEnd() {
        val all = plan(dhuhr, before = AlertGroup(listOf(30), repeat = true, intervalMinutes = 10))
        assertEquals(listOf(30, 20, 10), all.map { it.remainingMinutes })
    }

    @Test
    fun threeBeforeAlertsRingOnceEach() {
        val all = plan(dhuhr, before = AlertGroup(listOf(60, 30, 5)))
        assertEquals(listOf(60, 30, 5), all.map { it.remainingMinutes })
    }

    @Test
    fun aBeforeValueLongerThanTheWindowIsDropped() {
        assertTrue(plan(dhuhr, before = AlertGroup(listOf(dhuhr.minutes.toInt() + 1))).isEmpty())
    }

    @Test
    fun aBeforeValueEqualToTheWindowIsDroppedButOneMinuteShorterIsKept() {
        val whole = dhuhr.minutes.toInt()
        assertTrue(plan(dhuhr, before = AlertGroup(listOf(whole))).isEmpty())
        assertTrue(plan(dhuhr, before = AlertGroup(listOf(whole), repeat = true, intervalMinutes = 10)).isEmpty())
        assertEquals(listOf(whole - 1), plan(dhuhr, before = AlertGroup(listOf(whole - 1))).map { it.remainingMinutes })
    }

    // ---- both groups together

    @Test
    fun repeatingAfterAndBeforeBecomeOneSeriesThatSwitchesAtTheFirstBeforeAlert() {
        val all = plan(
            dhuhr,
            after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15),
            before = AlertGroup(listOf(30), repeat = true, intervalMinutes = 10),
        )
        val cut = dhuhr.end.minusSeconds(30 * 60)
        val afters = all.filter { it.side == AlertSide.AFTER }
        val befores = all.filter { it.side == AlertSide.BEFORE }
        assertTrue(afters.isNotEmpty() && afters.all { it.at < cut })
        assertEquals(listOf(30, 20, 10), befores.map { it.remainingMinutes })
        assertEquals(cut, befores.first().at)
        assertEquals(all.map { it.at }, all.map { it.at }.sorted())
        assertEquals(all.size, all.map { it.at }.distinct().size) // never two rings at one moment
    }

    @Test
    fun anAfterAlertAndABeforeAlertAtTheSameMomentAreOneWithTheMinutesLeftText() {
        val mid = (dhuhr.minutes / 2).toInt()
        val all = plan(dhuhr, after = AlertGroup(listOf(mid)), before = AlertGroup(listOf(dhuhr.minutes.toInt() - mid)))
        val one = all.single()
        assertEquals(AlertSide.BEFORE, one.side)
    }

    @Test
    fun aRepeatingAfterSeriesStopsWhereAnyBeforeAlertStarts() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15), before = AlertGroup(listOf(30, 10)))
        val firstBefore = all.first { it.side == AlertSide.BEFORE }
        assertTrue(all.filter { it.side == AlertSide.AFTER }.all { it.at < firstBefore.at })
        assertEquals(listOf(30, 10), all.filter { it.side == AlertSide.BEFORE }.map { it.remainingMinutes })
    }

    // ---- answers

    @Test
    fun prayedStopsEverythingOfThatPrayer() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15)), before = AlertGroup(listOf(30)), prayed = true)
        assertTrue(all.isEmpty())
    }

    @Test
    fun aCancelledAfterSeriesLeavesTheBeforeAlertsAlone() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15), repeat = true), before = AlertGroup(listOf(30)), afterCancelled = true)
        assertTrue(all.isNotEmpty() && all.all { it.side == AlertSide.BEFORE })
    }

    @Test
    fun aCancelledBeforeSideLetsTheAfterSeriesRunToTheEnd() {
        val all = plan(dhuhr, after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15), before = AlertGroup(listOf(30)), beforeCancelled = true)
        assertTrue(all.all { it.side == AlertSide.AFTER })
        assertTrue(all.any { it.at > dhuhr.end.minusSeconds(30 * 60) }) // not cut at the before alert
    }

    // ---- edge values and wrong data

    @Test
    fun anIntervalBelowOneMinuteMeansNoRepeatAndNoEndlessLoop() {
        assertEquals(1, plan(dhuhr, after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 0)).size)
        assertEquals(1, plan(dhuhr, before = AlertGroup(listOf(30), repeat = true, intervalMinutes = -5)).size)
    }

    @Test
    fun moreThanThreeValuesIsABrokenGroupThatNeverRings() {
        assertTrue(plan(dhuhr, after = AlertGroup(listOf(5, 10, 15, 20))).isEmpty())
    }

    @Test
    fun zeroAndNegativeValuesAreIgnored() {
        assertTrue(plan(dhuhr, after = AlertGroup(listOf(0, -5)), before = AlertGroup(listOf(0))).isEmpty())
    }

    @Test
    fun anEmptyGroupIsOff() {
        assertTrue(plan(dhuhr).isEmpty())
        assertFalse(AlertGroup().enabled)
    }

    // ---- Isha and midnight

    @Test
    fun theIshaSeriesStopsAtMidnight() {
        val isha = window(AlertPrayer.ISHA)
        val midnight = EgyptClock.toInstant(day.plusDays(1).atStartOfDay())
        val all = plan(isha, after = AlertGroup(listOf(15), repeat = true, intervalMinutes = 30))
        assertTrue(all.isNotEmpty() && all.all { it.at < midnight })
        assertEquals(midnight, all.last().expiresAt)
        val last = plan(isha, before = AlertGroup(listOf(30))).single()
        assertEquals(midnight.minusSeconds(30 * 60), last.at)
    }

    @Test
    fun windowsFollowRealElapsedTimeOnTheDayTheClockChanges() {
        val change = generateSequence(LocalDate.of(2026, 1, 2)) { it.plusDays(1) }.take(365)
            .first { EgyptDst.offsetFor(it).hours != EgyptDst.offsetFor(it.minusDays(1)).hours }
        val isha = window(AlertPrayer.ISHA, change.minusDays(1))
        val a = plan(isha, after = AlertGroup(listOf(60))).single()
        assertEquals(isha.start.plusSeconds(3600), a.at) // 60 real minutes, whatever the clock says
        assertEquals(EgyptClock.toInstant(change.atStartOfDay()), isha.end)
    }

    // ---- upcoming

    private val settings = WindowAlertSettings(
        after = SideSettings(sameForAll = true, all = AlertGroup(listOf(15))),
        before = SideSettings(sameForAll = true, all = AlertGroup(listOf(30))),
    )

    @Test
    fun upcomingListsAlertsOfAllFivePrayersInOrderAndOnlyAfterNow() {
        val from = EgyptClock.toInstant(day.atStartOfDay())
        val list = WindowAlertPlanner.upcoming(from, 20, settings, WindowAlertState(), cairo.latitude, cairo.longitude)
        assertEquals(20, list.size)
        assertEquals(list.map { it.at }, list.map { it.at }.sorted())
        assertTrue(list.all { it.at > from })
        assertEquals(setOf(AlertPrayer.FAJR, AlertPrayer.DHUHR, AlertPrayer.ASR, AlertPrayer.MAGHRIB, AlertPrayer.ISHA), list.take(10).map { it.prayer }.toSet())
    }

    @Test
    fun upcomingSkipsAnsweredPrayersOfThatDayOnly() {
        val from = EgyptClock.toInstant(day.atStartOfDay())
        val state = WindowAlertState(prayed = setOf(day to AlertPrayer.DHUHR))
        val list = WindowAlertPlanner.upcoming(from, 100, settings, state, cairo.latitude, cairo.longitude)
        assertTrue(list.none { it.date == day && it.prayer == AlertPrayer.DHUHR })
        assertTrue(list.any { it.date == day.plusDays(1) && it.prayer == AlertPrayer.DHUHR })
    }

    @Test
    fun justAfterMidnightTheNextAlertsBelongToTheNewDay() {
        val from = EgyptClock.toInstant(day.atStartOfDay().plusMinutes(5)) // 00:05
        val s = WindowAlertSettings(before = SideSettings(all = AlertGroup(listOf(30), repeat = true, intervalMinutes = 10)))
        val list = WindowAlertPlanner.upcoming(from, 5, s, WindowAlertState(), cairo.latitude, cairo.longitude)
        assertEquals(5, list.size)
        assertTrue(list.all { it.at > from && it.date >= day })
    }

    @Test
    fun upcomingRespectsACancelledSeriesOfThatDay() {
        val s = WindowAlertSettings(after = SideSettings(all = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15)))
        val from = EgyptClock.toInstant(day.atStartOfDay())
        val cancelled = WindowAlertState(cancelledSeries = setOf(Triple(day, AlertPrayer.DHUHR, AlertSide.AFTER)))
        val list = WindowAlertPlanner.upcoming(from, 200, s, cancelled, cairo.latitude, cairo.longitude, maxDays = 1)
        assertTrue(list.none { it.date == day && it.prayer == AlertPrayer.DHUHR })
        assertTrue(list.any { it.date == day && it.prayer == AlertPrayer.ASR })
    }

    @Test
    fun perPrayerSettingsAreUsedWhenNotSameForAll() {
        val side = SideSettings(sameForAll = false, all = AlertGroup(listOf(5)), byPrayer = mapOf(AlertPrayer.ASR to AlertGroup(listOf(20))))
        assertEquals(listOf(20), side.groupFor(AlertPrayer.ASR).values)
        assertTrue(side.groupFor(AlertPrayer.FAJR).values.isEmpty()) // a prayer with no entry is off
        assertEquals(listOf(5), side.copy(sameForAll = true).groupFor(AlertPrayer.FAJR).values)
    }

    // ---- the checks the settings screen will show (DEC-105, DEC-110)

    @Test
    fun maxIntervalFollowsTheValueAsAhmedDescribed() {
        // a window of 120 minutes
        assertEquals(60, AlertGroup.maxInterval(AlertSide.AFTER, 60, 120))
        assertEquals(105, AlertGroup.maxInterval(AlertSide.AFTER, 15, 120))
        assertEquals(119, AlertGroup.maxInterval(AlertSide.AFTER, 1, 120))
        assertEquals(30, AlertGroup.maxInterval(AlertSide.BEFORE, 30, 120))
    }

    @Test
    fun problemsAreReportedForEachWrongField() {
        assertTrue(AlertGroup(listOf(15)).problems(AlertSide.AFTER, 120).isEmpty())
        assertEquals(listOf(GroupProblem.TOO_MANY_VALUES), AlertGroup(listOf(1, 2, 3, 4)).problems(AlertSide.AFTER, 120))
        assertEquals(listOf(GroupProblem.VALUE_OUT_OF_RANGE), AlertGroup(listOf(0)).problems(AlertSide.AFTER, 120))
        assertEquals(listOf(GroupProblem.VALUE_OUT_OF_RANGE), AlertGroup(listOf(121)).problems(AlertSide.BEFORE, 120))
        assertEquals(listOf(GroupProblem.DUPLICATE_VALUE), AlertGroup(listOf(15, 15)).problems(AlertSide.AFTER, 120))
        assertEquals(listOf(GroupProblem.REPEAT_NEEDS_ONE_VALUE), AlertGroup(listOf(15, 30), repeat = true).problems(AlertSide.AFTER, 120))
        assertEquals(listOf(GroupProblem.INTERVAL_OUT_OF_RANGE), AlertGroup(listOf(60), repeat = true, intervalMinutes = 61).problems(AlertSide.AFTER, 120))
        assertTrue(AlertGroup(listOf(60), repeat = true, intervalMinutes = 60).problems(AlertSide.AFTER, 120).isEmpty())
        // a value that leaves no time after it cannot repeat
        // DEC-112: an "after" value equal to the window is out of range (no empty repeat interval); 119 is the largest
        assertEquals(listOf(GroupProblem.VALUE_OUT_OF_RANGE), AlertGroup(listOf(120), repeat = true, intervalMinutes = 1).problems(AlertSide.AFTER, 120))
        assertTrue(AlertGroup(listOf(119), repeat = true, intervalMinutes = 1).problems(AlertSide.AFTER, 120).isEmpty())
        // DEC-113: the same limit on the "before" side
        assertEquals(listOf(GroupProblem.VALUE_OUT_OF_RANGE), AlertGroup(listOf(120)).problems(AlertSide.BEFORE, 120))
        assertTrue(AlertGroup(listOf(119)).problems(AlertSide.BEFORE, 120).isEmpty())
        assertEquals(listOf(GroupProblem.VALUE_OUT_OF_RANGE), AlertGroup(listOf(120)).problems(AlertSide.AFTER, 120))
    }
}
