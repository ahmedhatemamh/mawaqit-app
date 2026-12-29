package work.ahmedhatem.mawaqit.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.MainActivity
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker
import work.ahmedhatem.mawaqit.settings.settingsStore

/**
 * The Hijri-date widget (decision 132): the Hijri date large, the Gregorian date small under it, a tap opens the app.
 * Drawn again at 00:00 Cairo and after a background Hijri sync that stored new data (see WidgetUpdater).
 */
class HijriWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetUpdater.scheduleNext(context)
        val estimated = context.getString(R.string.uncertain_hijri)
        val hijriStore = HijriSyncWorker.store(context)
        val store = settingsStore(context)
        val first = store.settings.first()
        provideContent {
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val texts = remember(tick) {
                val now = Instant.now()
                val hijri = runCatching { WidgetModel.hijriText(HijriCalendar(hijriStore.loadMonths()), now, estimated) }
                    .onFailure { android.util.Log.e("HijriWidget", "Could not build the Hijri date", it) }
                    .getOrNull()
                hijri to WidgetModel.gregorianText(now)
            }
            // Read at each redraw: a running session outlives a change of the font size.
            val fontScale = context.resources.configuration.fontScale
            val style = remember(settings, tick) {
                widgetMonthStyle(Instant.now(), settings) { HijriCalendar(hijriStore.loadMonths()) }
            }
            // The sizes follow the room the widget has (decision 137): shrink before anything is cut off.
            val size = LocalSize.current
            val hijriChars = texts.first?.length ?: 0
            val layout = hijriLayout(size.width.value, size.height.value, fontScale, hijriChars, texts.second.length)
            val top = hijriTopLine(layout, hijriChars, texts.second.length)
            GlanceTheme { MonthSurface(style, top, fontScale) { HijriContent(it, context, texts.first, texts.second, layout) } }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@androidx.compose.runtime.Composable
private fun HijriContent(surface: GlanceModifier, context: Context, hijri: String?, gregorian: String, layout: HijriLayout) {
    Column(
        modifier = surface
            .padding(8.dp).clickable(actionStartActivity(android.content.Intent(context, MainActivity::class.java))),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        // A date that cannot be worked out (unreadable data) shows the Gregorian date alone, never a wrong Hijri one.
        if (hijri != null && layout.hijriSp != null) {
            Text(
                text = hijri,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = layout.hijriSp.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                maxLines = layout.hijriMaxLines ?: Int.MAX_VALUE,
            )
        }
        if (layout.gregorianSp != null) {
            Text(
                text = gregorian,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = layout.gregorianSp.sp, textAlign = TextAlign.Center),
                maxLines = layout.gregorianMaxLines ?: Int.MAX_VALUE,
            )
        }
    }
}
