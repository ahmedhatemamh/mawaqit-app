package work.ahmedhatem.mawaqit.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.updateAppWidgetState
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator
import work.ahmedhatem.mawaqit.settings.settingsStore

/**
 * The system asks the tall widget to draw. The alarm of the next moment is set from the widget's own drawing and
 * deletion (TallWidget), not here: Glance's receiver already holds the broadcast's pending result.
 */
class TallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TallWidget()
}

/** The system asks the small widget to draw; its alarm is set from its own drawing and deletion (SmallWidget). */
class SmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SmallWidget()
}

/** The system asks the strip widget to draw; its alarm is set from its own drawing and deletion (StripWidget). */
class StripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StripWidget()
}

/** The system asks the large widget to draw; its alarm is set from its own drawing and deletion (LargeWidget). */
class LargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LargeWidget()
}

/** The system asks the Hijri-date widget to draw; its alarm is set from its own drawing and deletion, like the tall one's. */
class HijriWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = HijriWidget()
}

/** The alarm of a moment arrived: draw every widget again, then set the alarm of the next moment. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.refreshInBackground(context, goAsync())
    }
}

object WidgetUpdater {
    private const val REQUEST_CODE = 4_111

    /** The moment of the last redraw, kept in each widget's state so that a changed value redraws it. */
    val TICK = longPreferencesKey("tick")

    fun refreshInBackground(context: Context, pending: BroadcastReceiver.PendingResult) = run(pending) { refresh(context) }

    private fun run(pending: BroadcastReceiver.PendingResult, work: suspend () -> Unit) {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Reading the settings or the placed widgets can fail (for example, unreadable storage): report it, because an
                // exception that leaves this coroutine ends the app's process.
                Log.e("WidgetUpdater", "Could not refresh the widgets", e)
            } finally {
                pending.finish()
            }
        }
    }

    /** Draw the widgets again and set the alarm of the next moment. */
    suspend fun refresh(context: Context) {
        try {
            redraw(context, TallWidget())
            redraw(context, SmallWidget())
            redraw(context, HijriWidget())
            redraw(context, StripWidget())
            redraw(context, LargeWidget())
        } finally {
            // The alarm that called this one has fired: the next one is set even when a drawing failed.
            scheduleNext(context)
        }
    }

    /**
     * Draw every placed copy of [widget] again at the current moment. A drawing that is already running is not built
     * again by `updateAll`, so the moment is written into the widget's state, which the drawing reads.
     */
    private suspend fun redraw(context: Context, widget: GlanceAppWidget) {
        val manager = GlanceAppWidgetManager(context)
        for (id in manager.getGlanceIds(widget.javaClass)) {
            // One widget that cannot be written (for example, full storage) must not stop the others.
            try {
                updateAppWidgetState(context, id) { it[TICK] = System.currentTimeMillis() }
                widget.update(context, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("WidgetUpdater", "Could not draw a widget again; the next alarm tries again", e)
            }
        }
    }

    /** The start of the minute after [now]: the small widget counts minutes (DEC-064). */
    fun nextMinuteStart(now: Instant): Instant = Instant.ofEpochMilli((now.toEpochMilli() / 60_000 + 1) * 60_000)

    /**
     * The moment of the next redraw: the model's refresh (a prayer moment or Cairo midnight, whichever is first), or the
     * next minute while a small widget is on a home screen, if that comes first.
     */
    fun nextRefresh(model: WidgetModel, now: Instant, small: Boolean): Instant {
        val refresh = WidgetModel.refreshAt(model, now)
        return if (small) minOf(refresh, nextMinuteStart(now)) else refresh
    }

    /**
     * The moment of the next alarm. The Hijri widget only needs midnight, so with no [model] (none but the Hijri widget
     * placed) it is Cairo midnight, or [maghrib] when the month's look may turn then (DEC-124); otherwise [nextRefresh].
     */
    fun nextAlarm(model: WidgetModel?, now: Instant, small: Boolean, maghrib: Instant? = null): Instant =
        if (model != null) nextRefresh(model, now, small)
        else listOfNotNull(WidgetModel.nextMidnight(now), maghrib?.takeIf { it > now }).min()

    /** Serializes [scheduleNext]: a late call must not write its alarm from widget state read before another call ran. */
    private val scheduleLock = Mutex()

    /**
     * One alarm for the next redraw: the moment the lists move on, or the next minute while a small widget is on a
     * home screen (it shows minutes left). No alarm at all while no widget is on a home screen.
     */
    suspend fun scheduleNext(context: Context) {
        scheduleLock.withLock {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val pending = pendingIntent(context)
            val manager = GlanceAppWidgetManager(context)
            val hasTall = manager.getGlanceIds(TallWidget::class.java).isNotEmpty()
            val hasSmall = manager.getGlanceIds(SmallWidget::class.java).isNotEmpty()
            val hasHijri = manager.getGlanceIds(HijriWidget::class.java).isNotEmpty()
            val hasStrip = manager.getGlanceIds(StripWidget::class.java).isNotEmpty()
            val hasLarge = manager.getGlanceIds(LargeWidget::class.java).isNotEmpty()
            if (!hasTall && !hasSmall && !hasHijri && !hasStrip && !hasLarge) {
                alarms.cancel(pending)
                return@withLock
            }
            val now = Instant.now()
            // Every widget but the Hijri one needs the prayer moments; the Hijri one alone needs midnight.
            val model = if (hasTall || hasSmall || hasStrip || hasLarge) {
                val settings = settingsStore(context).settings.first()
                WidgetModel.build(now, settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
            } else null
            // The small and large widgets count the minutes left (decisions 64 and 136).
            val maghrib = if (model == null) {
                val settings = settingsStore(context).settings.first()
                if (settings.monthStyle) {
                    val today = EgyptClock.localDateTime(now).toLocalDate()
                    val minute = PrayerCalculator.timesFor(today, settings.place.latitude, settings.place.longitude)[Prayer.MAGHRIB]
                    EgyptClock.toInstant(today.atStartOfDay().plusMinutes(minute.toLong()))
                } else null
            } else null
            val at = nextAlarm(model, now, hasSmall || hasLarge, maghrib).toEpochMilli()
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
            if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, WidgetTickReceiver::class.java).setComponent(ComponentName(context, WidgetTickReceiver::class.java)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
