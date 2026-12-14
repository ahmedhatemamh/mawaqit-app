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
        if (shouldSkip(fromAppOpen, store.state(), now, critical = fromAppOpen && isCriticalToday(store, now))) {
            return Result.success()
        }
        return resultOf(HijriSync(store, HijriFetcher()).run(now), runAttemptCount, fromAppOpen)
    }

    companion object {
        private const val PERIODIC_NAME = "hijri-sync-daily"
        private const val NOW_NAME = "hijri-sync-now"
        private const val ONLY_IF_STALE = "only_if_stale"
        private const val MAX_ATTEMPTS = 5

        fun store(context: Context) = HijriStore(File(context.filesDir, "hijri"))

        /**
         * Work queued by an app start skips when the last attempt (any outcome) is less than a day old, or less than an
         * hour old on a [critical] day (see [HijriSync.isStale]).
         */
        internal fun shouldSkip(fromAppOpen: Boolean, state: HijriSyncState, nowMillis: Long, critical: Boolean = false): Boolean =
            fromAppOpen && !HijriSync.isStale(state, nowMillis, critical)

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
