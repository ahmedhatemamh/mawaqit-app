package work.ahmedhatem.mawaqit.alerts

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.settings.SaveResult

/**
 * A button on an alert's notification: "I prayed" (saves the answer, so the question is not asked again) or "stop"
 * (takes this notification down, and with it its sound). Only this app can call it (not exported).
 */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val kind = AlertActions.Kind.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_KIND) } ?: return
        val alert = FiredAlert.fromMap(
            listOf(FiredAlert.ID, FiredAlert.KIND, FiredAlert.TARGET, FiredAlert.ROLE, FiredAlert.OFFSET, FiredAlert.QUESTION, FiredAlert.AT)
                .associateWith { intent.getStringExtra(it) },
        )
        // The notification to take down and the button's own meaning come from the alert, not from extras that could say otherwise.
        if (alert != null && kind !in AlertActions.buttonsFor(alert).map { it.kind }) return
        val tag = alert?.let { AlertScheduler.groupKey(it) } ?: intent.getStringExtra(EXTRA_TAG) ?: return
        val id = alert?.let { AlertNotifications.notificationId(it) } ?: intent.getIntExtra(EXTRA_ID, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (kind == AlertActions.Kind.STOP || alert == null) {
                    context.getSystemService(NotificationManager::class.java).cancel(tag, id)
                    if (alert == null) Log.w(TAG, "A button came with a damaged alert; only its notification was taken down")
                    return@launch
                }
                // The answer is saved first; if saving fails the notification stays, so the button can be pressed again.
                if (save(context, alert, kind) != SaveResult.SAVED) {
                    Log.e(TAG, "Could not save the answer; the notification stays")
                    return@launch
                }
                AlertNotifications.cancelGroupExcept(context, tag, null)
                // The pending alarm may be one more repeat of the question that was just answered: plan again.
                // The answer is saved and the notifications are down; a failure to plan again is reported (the next start or change plans it).
                try {
                    rescheduleFromStores(context)
                } catch (e: Exception) {
                    Log.e(TAG, "Planning again after the answer failed", e)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun save(context: Context, alert: FiredAlert, kind: AlertActions.Kind): SaveResult {
        val store = alertStore(context)
        val today = EgyptClock.localDateTime(Instant.now()).toLocalDate()
        val (date, prayer) = AlertScheduler.questionKey(alert) ?: return SaveResult.INVALID
        return when (kind) {
            AlertActions.Kind.PRAYED, AlertActions.Kind.PRAYED_FAJR -> store.markPrayed(date, prayer, today)
            AlertActions.Kind.PRAYED_DUHA -> store.markDuha(EgyptClock.localDateTime(Instant.ofEpochMilli(alert.targetAtMillis)).toLocalDate(), today)
            AlertActions.Kind.STOP -> SaveResult.SAVED
        }
    }

    companion object {
        const val ACTION = "work.ahmedhatem.mawaqit.alerts.ACTION_ANSWER"
        const val EXTRA_KIND = "button"
        const val EXTRA_TAG = "tag"
        const val EXTRA_ID = "notification_id"
        private const val TAG = "AlertActionReceiver"
    }
}
