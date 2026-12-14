package work.ahmedhatem.mawaqit.hijri

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator
import work.ahmedhatem.mawaqit.settings.settingsStore
import java.time.Instant
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import java.util.concurrent.TimeUnit

/** Runs one [HijriSync]. A refused file is not retried (the next daily run will look again). */
class HijriSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val store = store(applicationContext)
        val now = System.currentTimeMillis()
        // Work started when the app was opened checks here (off the main thread) whether a sync is due at all.
        val fromAppOpen = inputData.getBoolean(ONLY_IF_STALE, false)
        // The hourly work does nothing outside the window of the doubtful days (decision 130).
        val hourly = inputData.getBoolean(ONLY_IN_WINDOW, false)
        if (hourly && !inWindow(applicationContext, store, now)) return Result.success()
        if (shouldSkip(fromAppOpen, store.state(), now, critical = fromAppOpen && isCriticalToday(store, now))) {
            return Result.success()
        }
        // A failed hourly try is not retried by backoff: the next hour looks again, like the app-open work.
        val outcome = HijriSync(store, HijriFetcher()).run(now)
        // New month data may change today's date: draw the widgets again (decision 124).
        if (outcome == SyncOutcome.Updated) {
            try {
                kotlinx.coroutines.runBlocking { work.ahmedhatem.mawaqit.widget.WidgetUpdater.refresh(applicationContext) }
            } catch (e: Exception) {
                android.util.Log.e("HijriSyncWorker", "Could not refresh the widgets after a sync", e)
            }
        }
        return resultOf(outcome, runAttemptCount, fromAppOpen || hourly)
    }

    companion object {
        private const val PERIODIC_NAME = "hijri-sync-daily"
        private const val NOW_NAME = "hijri-sync-now"
        private const val WINDOW_NAME = "hijri-sync-window"
        private const val ONLY_IN_WINDOW = "only_in_window"
        private const val ONLY_IF_STALE = "only_if_stale"
        private const val MAX_ATTEMPTS = 5

        fun store(context: Context) = HijriStore(File(context.filesDir, "hijri"))

        /**
         * Work queued by an app start skips when the last attempt (any outcome) is less than a day old, or less than an
         * hour old on a [critical] day (see [HijriSync.isStale]).
         */
        internal fun shouldSkip(fromAppOpen: Boolean, state: HijriSyncState, nowMillis: Long, critical: Boolean = false): Boolean =
            fromAppOpen && !HijriSync.isStale(state, nowMillis, critical)

        /** Whether now is inside the hourly window: from Maghrib of the 29th to the end of the 2nd (see [HijriDoubt.inSyncWindow]). */
        private fun inWindow(context: Context, store: HijriStore, nowMillis: Long): Boolean {
            val local = EgyptClock.localDateTime(Instant.ofEpochMilli(nowMillis))
            val place = runBlocking { settingsStore(context).settings.first() }.place
            val maghrib = PrayerCalculator.timesFor(local.toLocalDate(), place.latitude, place.longitude)[Prayer.MAGHRIB]
            return HijriDoubt.inSyncWindow(HijriCalendar(store.loadMonths()), local.toLocalDate(), local.hour * 60 + local.minute, maghrib)
        }

        /** Whether today (Cairo date) is a doubtful end of month for the data stored now. */
        private fun isCriticalToday(store: HijriStore, nowMillis: Long): Boolean {
            val today = EgyptClock.localDateTime(Instant.ofEpochMilli(nowMillis)).toLocalDate()
            return HijriDoubt.isCriticalDay(HijriCalendar(store.loadMonths()), today)
        }

        /**
         * A failed attempt is retried (with backoff, up to [MAX_ATTEMPTS] runs) only by the daily work. The work queued
         * by an app start does not retry: its attempt is recorded, so a retry would find the data "recent" anyway, and
         * the daily work looks again by itself.
         */
        internal fun resultOf(outcome: SyncOutcome, attempt: Int, fromAppOpen: Boolean = false): Result = when (outcome) {
            SyncOutcome.Updated, SyncOutcome.NotModified, is SyncOutcome.Rejected -> Result.success()
            is SyncOutcome.NetworkError, is SyncOutcome.StorageError ->
                if (fromAppOpen) Result.success()
                else if (attempt + 1 < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }

        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Emits whenever the app-open work or the daily work changes state, so a screen can read the sync state again. */
        fun syncChanges(context: Context): Flow<Unit> {
            val manager = WorkManager.getInstance(context)
            return merge(
                manager.getWorkInfosForUniqueWorkFlow(NOW_NAME),
                manager.getWorkInfosForUniqueWorkFlow(PERIODIC_NAME),
                manager.getWorkInfosForUniqueWorkFlow(WINDOW_NAME),
            ).map { }
        }

        /** Once a day, when there is a network. Safe to call at every start: an existing schedule is kept. */
        fun scheduleDaily(context: Context) {
            val request = PeriodicWorkRequestBuilder<HijriSyncWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /**
         * Every hour, when there is a network. The work itself does nothing outside the window of the 29th (from Maghrib)
         * to the 2nd, so on the other days it ends at once without touching the network. Safe to call at every start.
         */
        fun scheduleWindow(context: Context) {
            val request = PeriodicWorkRequestBuilder<HijriSyncWorker>(1, TimeUnit.HOURS)
                .setInputData(workDataOf(ONLY_IN_WINDOW to true))
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WINDOW_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** When the app is opened: queue a check; the worker syncs only if the last attempt is older than a day (an hour on a critical day). */
        fun syncIfStale(context: Context) {
            val request = OneTimeWorkRequestBuilder<HijriSyncWorker>()
                .setInputData(workDataOf(ONLY_IF_STALE to true))
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
