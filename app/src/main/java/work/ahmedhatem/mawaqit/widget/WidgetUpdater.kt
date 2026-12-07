package work.ahmedhatem.mawaqit.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.settings.settingsStore

/** The system asks the tall widget to draw; each time, the next alarm for its list is set too. */
class TallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TallWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdater.scheduleInBackground(context, goAsync())
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetUpdater.scheduleInBackground(context, goAsync())
    }
}

/** The system asks the small widget to draw; each time, the next alarm is set too. */
class SmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SmallWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdater.scheduleInBackground(context, goAsync())
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetUpdater.scheduleInBackground(context, goAsync())
    }
}

/** The alarm of a moment arrived: draw every widget again, then set the alarm of the next moment. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.refreshInBackground(context, goAsync())
    }
}

object WidgetUpdater {
    private const val REQUEST_CODE = 4_111

    fun scheduleInBackground(context: Context, pending: BroadcastReceiver.PendingResult) = run(pending) { scheduleNext(context) }

    fun refreshInBackground(context: Context, pending: BroadcastReceiver.PendingResult) = run(pending) { refresh(context) }

    private fun run(pending: BroadcastReceiver.PendingResult, work: suspend () -> Unit) {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    /** Draw the widgets again and set the alarm of the next moment. */
    suspend fun refresh(context: Context) {
        TallWidget().updateAll(context)
        SmallWidget().updateAll(context)
        scheduleNext(context)
    }

    /** The start of the minute after [now]: the small widget counts minutes (DEC-064). */
    fun nextMinuteStart(now: Instant): Instant = Instant.ofEpochMilli((now.toEpochMilli() / 60_000 + 1) * 60_000)

    /**
     * One alarm for the next redraw: the moment the lists move on, or the next minute while a small widget is on a
     * home screen (it shows minutes left). No alarm at all while no widget is on a home screen.
     */
    suspend fun scheduleNext(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context)
        val manager = GlanceAppWidgetManager(context)
        val tall = manager.getGlanceIds(TallWidget::class.java).isNotEmpty()
        val small = manager.getGlanceIds(SmallWidget::class.java).isNotEmpty()
        if (!tall && !small) {
            alarms.cancel(pending)
            return
        }
        val settings = settingsStore(context).settings.first()
        val model = WidgetModel.build(Instant.now(), settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
        val now = Instant.now()
        val at = (if (small) minOf(model.changesAt, nextMinuteStart(now)) else model.changesAt).toEpochMilli()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, WidgetTickReceiver::class.java).setComponent(ComponentName(context, WidgetTickReceiver::class.java)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
