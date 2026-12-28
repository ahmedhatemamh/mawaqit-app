package work.ahmedhatem.mawaqit.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.SideSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.settings.Place

class AlertEditsTest {
    @Test
    fun switchingOnSuggestsAValueAndOffEmptiesTheGroup() {
        assertEquals(listOf(15), AlertEdits.switch(AlertGroup(), AlertSide.AFTER, true).values)
        assertEquals(listOf(30), AlertEdits.switch(AlertGroup(), AlertSide.BEFORE, true).values)
        val own = AlertGroup(listOf(7))
        assertEquals(own, AlertEdits.switch(own, AlertSide.AFTER, true))
        assertEquals(AlertGroup(), AlertEdits.switch(own, AlertSide.AFTER, false))
    }

    @Test
    fun atMostThreeValuesInOrderAndOnlyInRange() {
        var group = AlertGroup(listOf(30))
        group = AlertEdits.add(group, 5)!!
        group = AlertEdits.add(group, 45)!!
        assertEquals(listOf(5, 30, 45), group.values)
        assertNull(AlertEdits.add(group, 10))
        assertEquals(group, AlertEdits.add(group, 30))
        assertNull(AlertEdits.add(AlertGroup(), 0))
        assertNull(AlertEdits.add(AlertGroup(), AlertEdits.MAX_MINUTES + 1))
        assertEquals(listOf(AlertEdits.MAX_MINUTES), AlertEdits.add(AlertGroup(), AlertEdits.MAX_MINUTES)!!.values)
    }

    @Test
    fun repeatLivesOnlyWithOneValue() {
        val repeating = AlertEdits.repeat(AlertGroup(listOf(15)), true)
        assertEquals(true, repeating.repeat)
        val two = AlertEdits.add(repeating, 30)!!
        assertEquals(false, two.repeat)
        // Back to one value the repeat stays off: it was switched off, not hidden.
        assertEquals(false, AlertEdits.remove(two, 30).repeat)
        assertEquals(false, AlertEdits.repeat(two, true).repeat)
        assertEquals(false, AlertEdits.repeat(AlertGroup(), true).repeat)
    }

    @Test
    fun aWrongIntervalIsRefused() {
        assertNull(AlertEdits.interval(AlertGroup(listOf(15)), 0))
        assertEquals(7, AlertEdits.interval(AlertGroup(listOf(15)), 7)!!.intervalMinutes)
    }

    @Test
    fun goingToOneSettingEachStartsFromTheSharedOneAndKeepsWhatWasSet() {
        val shared = AlertGroup(listOf(15))
        val start = WindowAlertSettings(after = SideSettings(all = shared))
        val each = AlertEdits.sameForAll(start, AlertSide.AFTER, false)
        assertEquals(AlertPrayer.entries.associateWith { shared }, each.after.byPrayer)
        val asrOff = AlertEdits.change(each, AlertSide.AFTER, AlertPrayer.ASR) { AlertGroup() }
        val back = AlertEdits.sameForAll(AlertEdits.sameForAll(asrOff, AlertSide.AFTER, true), AlertSide.AFTER, false)
        assertEquals(AlertGroup(), back.after.byPrayer[AlertPrayer.ASR])
        assertEquals(WindowAlertSettings().before, back.before)
    }

    @Test
    fun aValueLongerThanTodaysWindowNamesThePrayer() {
        val place = Place.DEFAULT
        val windows = WindowAlertPlanner.windowsOf(LocalDate.of(2026, 6, 1), place.latitude, place.longitude)
        val shortest = windows.minBy { it.minutes }
        val group = AlertGroup(listOf(shortest.minutes.toInt()))
        assertEquals(true, shortest.prayer in AlertEdits.tooShort(group, AlertSide.BEFORE, windows))
        assertEquals(emptyList<AlertPrayer>(), AlertEdits.tooShort(AlertGroup(listOf(1)), AlertSide.BEFORE, windows))
    }

    @Test
    fun anIntervalThatLeavesNoSecondRingIsNamed() {
        val place = Place.DEFAULT
        val windows = WindowAlertPlanner.windowsOf(LocalDate.of(2026, 6, 1), place.latitude, place.longitude)
        val dhuhr = windows.filter { it.prayer == AlertPrayer.DHUHR }
        val left = dhuhr.single().minutes.toInt() - 15
        val group = AlertGroup(listOf(15), repeat = true, intervalMinutes = left)
        assertEquals(listOf(AlertPrayer.DHUHR), AlertEdits.noRoomToRepeat(group, AlertSide.AFTER, dhuhr))
        assertEquals(emptyList<AlertPrayer>(), AlertEdits.noRoomToRepeat(group.copy(intervalMinutes = left - 1), AlertSide.AFTER, dhuhr))
        assertEquals(emptyList<AlertPrayer>(), AlertEdits.noRoomToRepeat(group.copy(repeat = false), AlertSide.AFTER, dhuhr))
    }
}
