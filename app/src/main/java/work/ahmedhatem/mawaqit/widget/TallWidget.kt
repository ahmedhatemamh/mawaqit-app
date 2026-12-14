package work.ahmedhatem.mawaqit.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.glance.currentState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.LocalSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

/** The text of a line's time: one time, or "from - to" for a period. */
fun WidgetEntry.timeText(): String =
    if (fromMinute == null) ArabicFormat.time(minute) else "${ArabicFormat.time(fromMinute)} - ${ArabicFormat.time(minute)}"

/** W4: the moment that passed, then the next six, drawn from the clock at the time the system asks. */
class TallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next moment now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        // Read when the drawing starts: a change of the font size starts the drawing again.
        val fontScale = context.resources.configuration.fontScale
        val first = store.settings.first()
        val estimated = context.getString(R.string.uncertain_hijri)
        val hijriStore = HijriSyncWorker.store(context)
        provideContent {
            // A running session is not started again by an update: the saved settings arrive as a flow, and the clock
            // moment arrives as a changed state value (see WidgetUpdater.redraw), so each redraw builds its own model.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val model = remember(settings, tick) {
                WidgetModel.build(Instant.now(), settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
            }
            // Read again at each redraw (midnight, a prayer moment, a finished sync): the stored months may have changed.
            val hijri = remember(tick) {
                runCatching { WidgetModel.hijriText(HijriCalendar(hijriStore.loadMonths()), Instant.now(), estimated) }
                    .onFailure { android.util.Log.e("TallWidget", "Could not build the Hijri date line", it) }
                    .getOrNull()
            }
            GlanceTheme { TallContent(model, fontScale, hijri) }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@Composable
private fun TallContent(model: WidgetModel, fontScale: Float, hijri: String?) {
    // The text is sized to the width and height (decisions 134, 135): shrink before anything is cut off; the date line goes only as a last resort.
    val size = LocalSize.current
    val layout = tallLayout(size.width.value, size.height.value, fontScale, dateChars = hijri?.length ?: 0)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        if (hijri != null && layout.dateSp != null) {
            Text(
                text = hijri,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = layout.dateSp.sp, fontWeight = FontWeight.Medium),
            )
        }
        EntryLine(model.previous, current = false, dimmed = true, sp = layout.entrySp)
        model.following.take(layout.lines - 1).forEachIndexed { index, entry -> EntryLine(entry, current = index == 0, dimmed = false, sp = layout.entrySp) }
    }
}

@Composable
private fun EntryLine(entry: WidgetEntry, current: Boolean, dimmed: Boolean, sp: Float) {
    val color = if (dimmed) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    val style = TextStyle(color = color, fontSize = sp.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
    val rowModifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
    Row(
        modifier = if (current) rowModifier.background(GlanceTheme.colors.secondaryContainer).cornerRadius(8.dp) else rowModifier,
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(text = entry.slot.arabicName, style = style)
        Spacer(GlanceModifier.defaultWeight())
        Text(text = entry.timeText(), style = style)
    }
}
