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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
    fun anAnswerStaysUntilItsPeriodEndsAndNoRecordIsKept() = runBlocking {
        val store = AlertStore(dataStore())
        assertEquals(SaveResult.SAVED, store.markPrayed(today, Prayer.ASR))
        assertEquals(SaveResult.SAVED, store.markPrayed(today, Prayer.FAJR))
        assertEquals(setOf(today to Prayer.ASR, today to Prayer.FAJR), store.prayed.first())
        // only the answers named as ended go; the other stays
        assertEquals(SaveResult.SAVED, store.removeEnded(setOf(today to Prayer.FAJR)))
        assertEquals(setOf(today to Prayer.ASR), store.prayed.first())
        // nothing ended: nothing changes
        assertEquals(SaveResult.SAVED, store.removeEnded(emptySet()))
        assertEquals(setOf(today to Prayer.ASR), store.prayed.first())
        // removing an answer that is not saved is harmless
        assertEquals(SaveResult.SAVED, store.removeEnded(setOf(today.minusDays(3) to Prayer.ISHA)))
        assertEquals(setOf(today to Prayer.ASR), store.prayed.first())
    }

    @Test
    fun anAnswerSavedWhileCleaningIsNotLost() = runBlocking {
        val store = AlertStore(dataStore())
        store.markPrayed(today, Prayer.FAJR)
        // the clean-up names only what it saw as ended; an answer saved after it looked stays
        store.markPrayed(today, Prayer.SUNRISE)
        store.removeEnded(setOf(today to Prayer.FAJR))
        assertEquals(setOf(today to Prayer.SUNRISE), store.prayed.first())
    }

    @Test
    fun theOldDuhaRecordOfEarlierVersionsIsRemoved() = runBlocking {
        val ds = dataStore()
        ds.edit { it[stringPreferencesKey("duha_prayed")] = "2026-11-20,2026-11-21" }
        AlertStore(ds).removeEnded(emptySet())
        assertEquals(null, ds.data.first()[stringPreferencesKey("duha_prayed")])
    }

    @Test
    fun aStorageFailureIsReportedAndNothingIsHidden() = runBlocking {
        val failing = object : DataStore<Preferences> {
            override val data = dataStore().data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("disk full")
        }
        val store = AlertStore(failing)
        assertEquals(SaveResult.STORAGE_FAILED, store.save(listOf(rule("a"))))
        assertEquals(SaveResult.STORAGE_FAILED, store.markPrayed(today, Prayer.ASR))
        assertEquals(SaveResult.STORAGE_FAILED, store.removeEnded(setOf(today to Prayer.ASR)))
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
    fun savingTheHandledMomentDoesNotWakeTheReadersOfTheRules() = runTest {
        // The planner re-plans on every new value of the rules; it also writes the handled moment, so a rules flow that
        // emitted again for that write would plan, write and plan again without end.
        // The DataStore and the reader both run on this test's scheduler, so "drain" below means every step has really
        // finished: nothing here depends on how fast the machine is.
        val storeScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val store = AlertStore(
            PreferenceDataStoreFactory.create(scope = storeScope) { File(folder.root, "alerts.preferences_pb") },
        )
        store.save(listOf(rule("a")))
        var emitted = 0
        val reader = launch { store.rules.collect { emitted++ } }
        advanceUntilIdle()
        assertEquals(1, emitted)
        store.markHandled(java.time.Instant.ofEpochMilli(5_000_000))
        store.markHandled(java.time.Instant.ofEpochMilli(6_000_000))
        advanceUntilIdle()
        assertEquals(java.time.Instant.ofEpochMilli(6_000_000), store.handledUntil.first())
        assertEquals(1, emitted)
        reader.cancel()
        storeScope.cancel()
    }
}
