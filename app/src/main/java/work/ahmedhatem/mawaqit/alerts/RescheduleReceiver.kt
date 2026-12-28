package work.ahmedhatem.mawaqit.alerts

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.alerts.window.WindowPlanning
import work.ahmedhatem.mawaqit.widget.WidgetUpdater

/** The phone restarted, the app was updated, the clock or time zone changed, or exact alarms were allowed: the pending alarm is gone or wrong, plan again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    WindowPlanning.run(context, catchUp = true, lost = true)
                } catch (e: IOException) {
                    Log.e("RescheduleReceiver", "Planning failed; it is tried again by alarm and when the app next starts", e)
                } finally {
                    // The widgets' alarm is lost the same way: set it again even when the alert recovery fails.
                    WidgetUpdater.refresh(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // Sent when the user allows exact alarms: an approximate alarm set meanwhile is replaced by an exact one.
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
