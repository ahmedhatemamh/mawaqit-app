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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

/** Whole minutes from [now] to [target], rounded up and at least 1, so the text never shows 0 before the time itself. */
fun minutesUntil(now: Instant, target: Instant): Int {
    val seconds = Duration.between(now, target).seconds
    return ((seconds + 59) / 60).toInt().coerceAtLeast(1)
}

/** W1: the next moment, its time and the minutes left, drawn from the clock at the time the system asks. */
class SmallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next redraw now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        val first = store.settings.first()
        provideContent {
            // See TallWidget: settings arrive as a flow, the clock moment as a changed state value.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val (next, left) = remember(settings, tick) {
                val now = Instant.now()
                val entry = WidgetModel.build(now, settings.place.latitude, settings.place.longitude, settings.makruhMinutes).following.first()
                entry to ArabicFormat.countdown(minutesUntil(now, entry.instant))
            }
            GlanceTheme { SmallContent(next, left) }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@Composable
private fun SmallContent(next: WidgetEntry, left: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Text(text = next.slot.arabicName, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold))
        Text(text = next.timeText(), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
        Text(text = "باقي $left", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp))
    }
}
