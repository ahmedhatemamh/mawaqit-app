package work.ahmedhatem.mawaqit.alerts.window

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.settings.SaveResult

private fun Intent.windowAlert() = FiredWindowAlert.fromMap(FiredWindowAlert.KEYS.associateWith { getStringExtra(it) })

/** The alarm clock of a window alert went off (only this app can call it). */
class WindowAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val alert = intent.windowAlert()
        val lost = intent.getBooleanExtra(EXTRA_LOST, false)
        if (alert == null && !lost) Log.w(TAG, "Alarm fired with a damaged alert; planning again")
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WindowPlanning.run(context, alert, catchUp = lost, attempt = intent.getIntExtra(EXTRA_ATTEMPT, 0), lost = lost)
            } catch (e: IOException) {
                Log.e(TAG, "The alert settings could not be read", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "work.ahmedhatem.mawaqit.WINDOW_ALERT_FIRE"
        const val EXTRA_ATTEMPT = "attempt"
        const val EXTRA_LOST = "lost"
        private const val TAG = "WindowAlarmReceiver"
    }
}

/** A button of a window alert's notification (only this app can call it). */
class WindowActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val button = WindowButton.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_BUTTON) } ?: return
        val alert = intent.windowAlert() ?: return
        AlertPlayer.stop(context, alert.tag)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // If saving fails the notification stays, so the button can be pressed again.
                if (WindowPlanning.answerAndPlan(context, alert, button) != SaveResult.SAVED) {
                    Log.e(TAG, "Could not save the answer; the notification stays")
                }
            } catch (e: IOException) {
                Log.e(TAG, "The alert settings could not be read", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "work.ahmedhatem.mawaqit.WINDOW_ALERT_ANSWER"
        const val EXTRA_BUTTON = "button"
        private const val TAG = "WindowActionReceiver"
    }
}
