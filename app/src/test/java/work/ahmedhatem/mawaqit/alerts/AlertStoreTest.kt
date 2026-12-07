package work.ahmedhatem.mawaqit.alerts

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertKind
import work.ahmedhatem.mawaqit.engine.alerts.AlertRule
import work.ahmedhatem.mawaqit.engine.alerts.AlertTarget
import work.ahmedhatem.mawaqit.settings.SaveResult

class AlertStoreTest {
    private var emitted = 0
    @get:Rule
    val folder = TemporaryFolder()
    private val scopes = ArrayList<CoroutineScope>()
    private val today = LocalDate.of(2026, 11, 25)

    private fun dataStore(): DataStore<Preferences> =
        CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }.let { scope ->
            PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "alerts.preferences_pb") }
        }

    @After
    fun stop() = runBlocking {
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
        scopes.clear()
    }

    private fun rule(id: String, offset: Int = -30, targets: Set<AlertTarget> = setOf(AlertTarget.ASR)) =
        AlertRule(id, AlertKind.ALARM, targets, offset)

    @Test
    fun startsEmpty() = runBlocking {
        val store = AlertStore(dataStore())
        assertEquals(DecodedRules(emptyList(), 0), store.rules.first())
        assertTrue(store.prayed.first().isEmpty())
    }

    @Test
    fun savedRulesComeBackAndSurviveReopeningTheFile() = runBlocking {
        val ds = dataStore()
        val rules = listOf(rule("a"), rule("b", -10))
        assertEquals(SaveResult.SAVED, AlertStore(ds).save(rules))
        assertEquals(rules, AlertStore(ds).rules.first().rules)
        stop()
        assertEquals(rules, AlertStore(dataStore()).rules.first().rules)
    }

    @Test
    fun aListWithAProblemIsRefusedAndTheOldListStays() = runBlocking {
        val store = AlertStore(dataStore())
        val good = listOf(rule("a"))
        store.save(good)
        assertEquals(SaveResult.INVALID, store.save(listOf(rule("a"), rule("a", -20))))
        assertEquals(SaveResult.INVALID, store.save(listOf(rule("x", -181))))
        assertEquals(good, store.rules.first().rules)
    }

    @Test
    fun anEmptyIdIsRefusedAndTheOldListStays() = runBlocking {
        val store = AlertStore(dataStore())
        val good = listOf(rule("a"))
        store.save(good)
        assertEquals(SaveResult.INVALID, store.save(listOf(rule("a"), rule(""))))
        assertEquals(good, store.rules.first().rules)
    }

    @Test
    fun theFourthAlertBeforeOneTimeIsRefused() = runBlocking {
        val store = AlertStore(dataStore())
        assertEquals(SaveResult.SAVED, store.save(listOf(rule("1", -10), rule("2", -20), rule("3", -30))))
        assertEquals(SaveResult.INVALID, store.save(listOf(rule("1", -10), rule("2", -20), rule("3", -30), rule("4", -40))))
        assertEquals(3, store.rules.first().rules.size)
    }

    @Test
    fun aDamagedEntryInTheFileIsSkippedAndReported() = runBlocking {
        val ds = dataStore()
        val good = rule("a")
        ds.edit { it[stringPreferencesKey("rules")] = AlertCodec.encode(listOf(good)).dropLast(1) + ",{\"id\":\"broken\"}]" }
        val read = AlertStore(ds).rules.first()
        assertEquals(listOf(good), read.rules)
        assertEquals(1, read.skipped)
    }

    @Test
    fun prayedAnswersAreKeptForSevenDaysOnly() = runBlocking {
        val store = AlertStore(dataStore())
        assertEquals(SaveResult.SAVED, store.markPrayed(today, Prayer.ASR, today))
        assertEquals(SaveResult.SAVED, store.markPrayed(today.minusDays(7), Prayer.FAJR, today))
        assertEquals(setOf(today to Prayer.ASR, today.minusDays(7) to Prayer.FAJR), store.prayed.first())
        // a day later the eight-day-old answer goes
        assertEquals(SaveResult.SAVED, store.markPrayed(today.plusDays(1), Prayer.DHUHR, today.plusDays(1)))
        assertEquals(setOf(today to Prayer.ASR, today.plusDays(1) to Prayer.DHUHR), store.prayed.first())
        // an answer older than the window is not kept at all
        store.markPrayed(today.minusDays(30), Prayer.ISHA, today.plusDays(1))
        assertEquals(2, store.prayed.first().size)
    }

    @Test
    fun aStorageFailureIsReportedAndNothingIsHidden() = runBlocking {
        val failing = object : DataStore<Preferences> {
            override val data = dataStore().data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("disk full")
        }
        val store = AlertStore(failing)
        assertEquals(SaveResult.STORAGE_FAILED, store.save(listOf(rule("a"))))
        assertEquals(SaveResult.STORAGE_FAILED, store.markPrayed(today, Prayer.ASR, today))
    }

    @Test
    fun theHandledMomentIsEmptyAtFirstAndCanBeMovedBothWays() = runBlocking {
        val store = AlertStore(dataStore())
        assertEquals(null, store.handledUntil.first())
        val later = java.time.Instant.ofEpochMilli(2_000_000)
        assertEquals(SaveResult.SAVED, store.markHandled(later))
        assertEquals(later, store.handledUntil.first())
        // A clock set back must be able to move it back, or later alerts would be hidden.
        val earlier = java.time.Instant.ofEpochMilli(1_000_000)
        assertEquals(SaveResult.SAVED, store.markHandled(earlier))
        assertEquals(earlier, store.handledUntil.first())
    }

    @Test
    fun forwardOnlyMarkingNeverMovesTheHandledMomentBack() = runBlocking {
        val store = AlertStore(dataStore())
        val newer = java.time.Instant.ofEpochMilli(2_000_000)
        val older = java.time.Instant.ofEpochMilli(1_000_000)
        assertEquals(SaveResult.SAVED, store.markHandled(older, onlyForward = true))
        assertEquals(older, store.handledUntil.first())
        store.markHandled(newer)
        assertEquals(SaveResult.SAVED, store.markHandled(older, onlyForward = true))
        assertEquals(newer, store.handledUntil.first())
    }

    @Test
    fun savingTheHandledMomentDoesNotWakeTheReadersOfTheRules() = runBlocking {
        // The planner re-plans on every new value of the rules; it also writes the handled moment, so a rules flow that
        // emitted again for that write would plan, write and plan again without end.
        val store = AlertStore(dataStore())
        store.save(listOf(rule("a")))
        emitted = 0
        val job = launch { store.rules.collect { emitted++ } }
        // Wait for the reader's first value instead of a fixed time: a slow machine only makes the test slower, never wrong.
        kotlinx.coroutines.withTimeout(30_000) { while (emitted < 1) kotlinx.coroutines.delay(10) }
        store.markHandled(java.time.Instant.ofEpochMilli(5_000_000))
        store.markHandled(java.time.Instant.ofEpochMilli(6_000_000))
        // Both writes are saved (and visible to other readers) now; give the rules reader time to wrongly emit again.
        assertEquals(java.time.Instant.ofEpochMilli(6_000_000), store.handledUntil.first())
        kotlinx.coroutines.delay(500)
        job.cancelAndJoin()
        assertEquals(1, emitted)
    }

    @Test
    fun theDuhaAnswerIsKeptForAWeekAndOlderOnesAreForgotten() = runBlocking {
        val store = AlertStore(dataStore())
        assertTrue(store.duhaPrayed.first().isEmpty())
        assertEquals(SaveResult.SAVED, store.markDuha(today, today))
        assertEquals(SaveResult.SAVED, store.markDuha(today.minusDays(3), today))
        assertEquals(setOf(today, today.minusDays(3)), store.duhaPrayed.first())
        // An answer older than the week is not kept, and the old one already saved goes when a newer one comes much later.
        assertEquals(SaveResult.SAVED, store.markDuha(today.minusDays(30), today))
        assertEquals(setOf(today, today.minusDays(3)), store.duhaPrayed.first())
        assertEquals(SaveResult.SAVED, store.markDuha(today.plusDays(10), today.plusDays(10)))
        assertEquals(setOf(today.plusDays(10)), store.duhaPrayed.first())
    }
}
