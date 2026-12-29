package work.ahmedhatem.mawaqit.alerts.window

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.SideSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertState
import work.ahmedhatem.mawaqit.settings.Place

class WindowDeliveryTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store by lazy {
        WindowAlertStore(PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "w.preferences_pb") })
    }

    @After
    fun stop() = runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }

    private val place = Place.DEFAULT
    private val day = LocalDate.of(2026, 6, 1)
    private val dhuhr = WindowAlertPlanner.windowsOf(day, place.latitude, place.longitude).first { it.prayer == AlertPrayer.DHUHR }
    private val repeating = AlertGroup(listOf(15), repeat = true, intervalMinutes = 15)
    private val settings = WindowAlertSettings(
        after = SideSettings(all = repeating),
        before = SideSettings(all = AlertGroup(listOf(30))),
    )
    private val none = WindowAlertState()

    private fun at(minutesAfterStart: Long) = dhuhr.start.plus(Duration.ofMinutes(minutesAfterStart))

    private class Backend : WindowAlarmBackend {
        var pending: FiredWindowAlert? = null
        override fun schedule(alert: FiredWindowAlert, at: java.time.Instant): Boolean {
            pending = alert
            return true
        }

        override fun cancel() {
            pending = null
        }
    }

    @Test
    fun theNextAlertIsPlannedAndNothingOnCancelsTheAlarm() {
        val backend = Backend()
        val scheduler = WindowScheduler(backend)
        scheduler.reschedule(settings, none, place, dhuhr.start)
        assertEquals(at(15).toEpochMilli(), backend.pending!!.atMillis)
        assertEquals(at(30).toEpochMilli(), backend.pending!!.expiresAtMillis)
        scheduler.reschedule(WindowAlertSettings(), none, place, dhuhr.start)
        assertNull(backend.pending)
    }

    @Test
    fun aPrayedPrayerIsNotPlanned() {
        val backend = Backend()
        WindowScheduler(backend).reschedule(settings, WindowAlertState(prayed = setOf(day to AlertPrayer.DHUHR)), place, dhuhr.start)
        assertTrue(backend.pending!!.prayer != AlertPrayer.DHUHR)
    }

    @Test
    fun afterAGapOnlyTheLatestAlertOfTheOpenWindowIsShown() {
        // The phone was off from before the window until 50 minutes into it: of 15, 30 and 45 only 45 comes back.
        val due = WindowScheduler.due(settings, none, place, dhuhr.start.minusSeconds(3600), at(50))!!
        assertEquals(at(45).toEpochMilli(), due.atMillis)
    }

    @Test
    fun nothingIsShownForAWindowThatEndedOrAlreadyHandled() {
        assertNull(WindowScheduler.due(WindowAlertSettings(after = SideSettings(all = AlertGroup(listOf(15)))), none, place, dhuhr.start, dhuhr.end.plusSeconds(60)))
        assertNull(WindowScheduler.due(settings, none, place, at(46), at(50)))
        assertNull(WindowScheduler.due(settings, none, place, at(60), at(50)))
        assertNull(WindowScheduler.due(settings, WindowAlertState(prayed = setOf(day to AlertPrayer.DHUHR)), place, dhuhr.start, at(50)))
    }

    @Test
    fun theAlertSurvivesTheTripThroughTheAlarmAndDamageShowsNothing() {
        val alert = WindowScheduler.due(settings, none, place, dhuhr.start, at(20))!!
        assertEquals(alert, FiredWindowAlert.fromMap(alert.toMap()))
        for (key in FiredWindowAlert.KEYS) {
            assertNull(key, FiredWindowAlert.fromMap(alert.toMap() - key))
            assertNull(key, FiredWindowAlert.fromMap(alert.toMap() + (key to "x")))
        }
        assertNull(FiredWindowAlert.fromMap(alert.toMap() + ("window_end" to "0")))
    }

    @Test
    fun theWordsCountTheMinutesLeftFromTheMomentOfShowing() {
        val before = WindowScheduler.due(settings, none, place, dhuhr.start, dhuhr.end.minusSeconds(60))!!
        assertEquals(AlertSide.BEFORE, before.side)
        assertEquals("قم لصلاة الظهر", WindowTexts.title(before))
        assertEquals("باقي 30 دقيقة على العصر", WindowTexts.body(before, before.at))
        assertEquals("باقي 25 دقيقة على العصر", WindowTexts.body(before, before.at.plusSeconds(5 * 60)))
    }

    @Test
    fun theAdhanIsShownOnTimeAndDroppedWhenLate() {
        val adhan = WindowAlertSettings(adhan = setOf(AlertPrayer.DHUHR))
        val due = WindowScheduler.due(adhan, none, place, dhuhr.start.minusSeconds(60), at(1))!!
        assertEquals(AlertSide.ADHAN, due.side)
        assertEquals("أذان الظهر", WindowTexts.title(due))
        assertEquals("حان وقت صلاة الظهر", WindowTexts.body(due, due.at))
        assertEquals(due, FiredWindowAlert.fromMap(due.toMap()))
        assertNull(WindowScheduler.due(adhan, none, place, dhuhr.start.minusSeconds(60), at(11)))
    }

    @Test
    fun theAdhanChoiceIsSavedAndUnknownNamesAreSkipped() = runBlocking {
        val chosen = WindowAlertSettings(adhan = setOf(AlertPrayer.FAJR, AlertPrayer.ISHA))
        store.saveSettings(chosen)
        assertEquals(chosen, store.read().settings)
        assertEquals(setOf(AlertPrayer.ASR), WindowAlertCodec.decode("""{"adhan":["ASR","NOPE",3]}""").adhan)
        assertTrue(WindowAlertCodec.decode("""{"after":{}}""").adhan.isEmpty())
    }

    @Test
    fun settingsAndAnswersAreSavedAndReadBack() = runBlocking {
        val custom = settings.copy(before = SideSettings(sameForAll = false, byPrayer = mapOf(AlertPrayer.ASR to AlertGroup(listOf(10, 20)))))
        store.saveSettings(custom)
        store.markPrayed(day, AlertPrayer.ASR)
        store.cancelSeries(day, AlertPrayer.DHUHR, AlertSide.AFTER)
        val saved = store.read()
        assertEquals(custom, saved.settings)
        assertEquals(setOf(day to AlertPrayer.ASR), saved.state.prayed)
        assertEquals(setOf(Triple(day, AlertPrayer.DHUHR, AlertSide.AFTER)), saved.state.cancelledSeries)
        store.forgetBefore(day.plusDays(1))
        assertTrue(store.read().state.prayed.isEmpty() && store.read().state.cancelledSeries.isEmpty())
    }

    @Test
    fun damagedSavedTextReadsAsSwitchedOff() {
        assertEquals(WindowAlertSettings(), WindowAlertCodec.decode("{not json"))
        assertEquals(WindowAlertSettings(), WindowAlertCodec.decode("""{"after":{"all":{"values":["x"]}}}"""))
        assertTrue(WindowAlertCodec.decodePrayed(setOf("x", "2026-06-01|NOPE")).isEmpty())
        assertTrue(WindowAlertCodec.decodeCancelled(setOf("x|y|z")).isEmpty())
    }

    @Test
    fun aFailedReadIsRetriedAFewTimesWithGrowingPauses() {
        assertEquals(listOf(1L, 2L, 4L, 8L), (0..3).map { WindowPlanning.retryDelay(it)!!.toMinutes() })
        assertNull(WindowPlanning.retryDelay(4))
        assertNull(WindowPlanning.retryDelay(-1))
    }

    @Test
    fun theButtonsSaveOnlyWhatTheyMean() = runBlocking {
        val after = WindowScheduler.due(settings, none, place, dhuhr.start, at(20))!!
        val before = WindowScheduler.due(settings, none, place, dhuhr.start, dhuhr.end.minusSeconds(60))!!
        answer(store, settings, after, WindowButton.NOT_YET)
        // A group that does not repeat has nothing to stop.
        answer(store, settings, before, WindowButton.CANCEL)
        assertTrue(store.read().state.prayed.isEmpty() && store.read().state.cancelledSeries.isEmpty())
        answer(store, settings, after, WindowButton.CANCEL)
        assertEquals(setOf(Triple(day, AlertPrayer.DHUHR, AlertSide.AFTER)), store.read().state.cancelledSeries)
        answer(store, settings, after, WindowButton.PRAYED)
        assertEquals(setOf(day to AlertPrayer.DHUHR), store.read().state.prayed)
    }

    @Test
    fun minutesAreWordedInArabic() {
        assertEquals(
            listOf("0 دقيقة", "دقيقة", "دقيقتين", "3 دقائق", "10 دقائق", "11 دقيقة"),
            listOf(0, 1, 2, 3, 10, 11).map(WindowTexts::minutes),
        )
    }

    @Test
    fun twoQuickChangesAreBothKeptAndPlanningDoesNotLookLikeAChange() = runBlocking {
        store.updateSettings { it.copy(after = SideSettings(all = repeating)) }
        store.updateSettings { it.copy(before = SideSettings(all = AlertGroup(listOf(30)))) }
        assertEquals(settings, store.read().settings)
        val seen = mutableListOf<WindowAlertSettings>()
        val watching = launch { store.settingsChanges.take(2).toList(seen) }
        while (seen.isEmpty()) delay(10)
        store.markHandled(dhuhr.start)
        store.updateSettings { WindowAlertSettings() }
        watching.join()
        assertEquals(listOf(settings, WindowAlertSettings()), seen)
    }
}
