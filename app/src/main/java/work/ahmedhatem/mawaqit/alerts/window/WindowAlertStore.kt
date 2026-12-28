package work.ahmedhatem.mawaqit.alerts.window

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertState
import work.ahmedhatem.mawaqit.settings.SaveResult

/** The window alerts' settings, the answers to them, and the moment alerts were handled up to. A new file of its own (DEC-105: nothing old is converted). */
class WindowAlertStore(private val store: DataStore<Preferences>) {
    class Saved(val settings: WindowAlertSettings, val state: WindowAlertState, val handledUntil: Instant?)

    private val saved: Flow<Saved> = store.data.map { p ->
        Saved(
            WindowAlertCodec.decode(p[SETTINGS]),
            WindowAlertState(WindowAlertCodec.decodePrayed(p[PRAYED]), WindowAlertCodec.decodeCancelled(p[CANCELLED])),
            p[HANDLED]?.toLongOrNull()?.let(Instant::ofEpochMilli),
        )
    }

    /**
     * The settings, each time they change. Planning writes the handled moment to the same file, so equal values are dropped
     * here or every plan would start the next one. A read that fails is tried again, never replaced by empty settings.
     */
    val settingsChanges: Flow<WindowAlertSettings> = saved.map { it.settings }
        .retryWhen { e, _ -> (e is IOException).also { if (it) delay(READ_RETRY_MILLIS) } }
        .distinctUntilChanged()

    /** A file that cannot be read is an error for the caller: planning from an empty one would silently cancel the alarm. */
    suspend fun read(): Saved = saved.first()

    suspend fun saveSettings(settings: WindowAlertSettings): SaveResult = write { it[SETTINGS] = WindowAlertCodec.encode(settings) }

    /** Changes what is saved now, in one step, so two quick taps never lose the first one. */
    suspend fun updateSettings(change: (WindowAlertSettings) -> WindowAlertSettings): SaveResult =
        write { it[SETTINGS] = WindowAlertCodec.encode(change(WindowAlertCodec.decode(it[SETTINGS]))) }

    suspend fun markPrayed(date: LocalDate, prayer: AlertPrayer): SaveResult = write {
        it[PRAYED] = it[PRAYED].orEmpty() + WindowAlertCodec.encodePrayed(setOf(date to prayer))
    }

    suspend fun cancelSeries(date: LocalDate, prayer: AlertPrayer, side: AlertSide): SaveResult = write {
        it[CANCELLED] = it[CANCELLED].orEmpty() + WindowAlertCodec.encodeCancelled(setOf(Triple(date, prayer, side)))
    }

    /** Every window ends by midnight of its own day (DEC-097), so answers of earlier days are forgotten (DEC-066). */
    suspend fun forgetBefore(today: LocalDate): SaveResult = write { p ->
        p[PRAYED] = WindowAlertCodec.encodePrayed(WindowAlertCodec.decodePrayed(p[PRAYED]).filterTo(HashSet()) { !it.first.isBefore(today) })
        p[CANCELLED] = WindowAlertCodec.encodeCancelled(WindowAlertCodec.decodeCancelled(p[CANCELLED]).filterTo(HashSet()) { !it.first.isBefore(today) })
    }

    suspend fun markHandled(at: Instant): SaveResult = write { it[HANDLED] = at.toEpochMilli().toString() }

    private suspend fun write(change: (MutablePreferences) -> Unit): SaveResult =
        try {
            store.edit(change)
            SaveResult.SAVED
        } catch (e: IOException) {
            SaveResult.STORAGE_FAILED
        }

    private companion object {
        const val READ_RETRY_MILLIS = 5_000L
        val SETTINGS = stringPreferencesKey("settings")
        val PRAYED = stringSetPreferencesKey("prayed")
        val CANCELLED = stringSetPreferencesKey("cancelled")
        val HANDLED = stringPreferencesKey("handled_until")
    }
}

private val Context.windowAlertsDataStore: DataStore<Preferences> by preferencesDataStore(name = "window_alerts")

fun windowAlertStore(context: Context) = WindowAlertStore(context.applicationContext.windowAlertsDataStore)
