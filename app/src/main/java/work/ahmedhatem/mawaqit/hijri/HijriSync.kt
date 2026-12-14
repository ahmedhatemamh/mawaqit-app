package work.ahmedhatem.mawaqit.hijri

import java.io.IOException

/** How one sync attempt ended. */
sealed interface SyncOutcome {
    data object Updated : SyncOutcome
    data object NotModified : SyncOutcome

    /** The server sent a file that was refused (the old data stays). Trying again at once would not help. */
    data class Rejected(val reason: String) : SyncOutcome

    /** The server could not be reached or answered badly. Worth trying again later. */
    data class NetworkError(val reason: String) : SyncOutcome

    /** The phone's storage refused a write (full or read-only). Nothing was recorded; worth trying again later. */
    data class StorageError(val reason: String) : SyncOutcome
}

/** One sync attempt: ask the server (with the stored ETag), check the file, keep it only if it is valid. */
class HijriSync(private val store: HijriStore, private val fetcher: HijriFetcher) {
    fun run(nowMillis: Long): SyncOutcome = try {
        attempt(nowMillis)
    } catch (e: IOException) {
        SyncOutcome.StorageError(e.message ?: e.javaClass.simpleName)
    }

    private fun attempt(nowMillis: Long): SyncOutcome {
        val result = try {
            fetcher.fetch(store.state().etag)
        } catch (e: HijriDataException) {
            store.recordAttempt(nowMillis)
            return SyncOutcome.Rejected(e.message ?: "bad file")
        } catch (e: IOException) {
            // store.state() never throws, so this IOException comes from the fetcher.
            store.recordAttempt(nowMillis)
            return SyncOutcome.NetworkError(e.message ?: e.javaClass.simpleName)
        }
        return when (result) {
            FetchResult.NotModified -> {
                store.recordNotModified(nowMillis)
                SyncOutcome.NotModified
            }
            is FetchResult.Downloaded -> try {
                val months = HijriParser.parse(result.text)
                // Check against what is stored and save as one step: another sync may have saved a newer file meanwhile.
                store.locked {
                    HijriParser.checkReplaces(store.loadMonths(), months)
                    store.saveFile(result.text, result.etag, nowMillis)
                }
                SyncOutcome.Updated
            } catch (e: HijriDataException) {
                store.recordAttempt(nowMillis)
                SyncOutcome.Rejected(e.message ?: "bad file")
            }
        }
    }

    companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val RETRY_MILLIS = 60L * 60 * 1000

        /**
         * The app-open rule (decisions 3a and 122): sync when the last attempt is older than a day, or there is none.
         * When the last attempt failed the wait is one hour instead, so one bad moment does not block the next try for
         * a whole day. A success stores the same time as its attempt and its success, so any other pair means the last
         * attempt failed; this does not depend on which of the two times is later (the phone's clock can go back).
         *
         * On a [critical] day (the 29th or 30th with no official start for the next month yet, decision 122) the wait
         * is one hour in every case, so the app looks for the official statement about every hour while it is used.
         */
        fun isStale(state: HijriSyncState, nowMillis: Long, critical: Boolean = false): Boolean {
            val last = state.lastAttemptMillis ?: return true
            if (nowMillis < last) return true
            val failed = state.lastSuccessMillis != last
            return nowMillis - last >= if (failed || critical) RETRY_MILLIS else DAY_MILLIS
        }
    }
}
