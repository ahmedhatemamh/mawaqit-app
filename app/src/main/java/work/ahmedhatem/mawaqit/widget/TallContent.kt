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
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.LocalContext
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
    if (untilMinute == null) ArabicFormat.time(minute) else "${ArabicFormat.time(minute)} - ${ArabicFormat.time(untilMinute)}"

@Composable
internal fun TallContent(surface: GlanceModifier, model: WidgetModel, layout: TallLayout, hijri: String?, fasting: String?) {
    Column(
        modifier = surface.padding(8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        if (hijri != null && layout.dateSp != null) {
            Text(
                text = hijri,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = layout.dateSp.sp, fontWeight = FontWeight.Medium),
            )
        }
        if (fasting != null && layout.fastingSp != null) {
            Text(
                text = fasting,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = layout.fastingSp.sp, fontWeight = FontWeight.Medium),
            )
        }
        // With room for one line only, the coming moment is shown instead of the passed one, and in one line (see tallLayout).
        val single = layout.lines <= 1
        visibleEntries(model, layout.lines).forEachIndexed { index, entry ->
            val passed = !single && index == 0
            EntryLine(entry, current = if (single) true else index == 1, dimmed = passed, sp = layout.entrySp, compact = single, stacked = layout.stacked)
        }
    }
}

@Composable
internal fun EntryLine(
    entry: WidgetEntry, current: Boolean, dimmed: Boolean, sp: Float, compact: Boolean = false, stacked: Boolean = false,
) {
    val color = if (dimmed) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    val style = TextStyle(color = color, fontSize = sp.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
    val rowModifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
    val modifier = if (current) rowModifier.background(GlanceTheme.colors.secondaryContainer).cornerRadius(8.dp) else rowModifier
    if (!compact && entry.slot == WidgetSlot.MAKRUH && entry.untilMinute != null) {
        MakruhLine(entry, entry.untilMinute, style, sp, modifier)
        return
    }
    if (stacked) {
        Column(modifier = modifier) {
            Text(text = entry.slot.arabicName, style = style)
            Text(text = entry.timeText(), style = style)
        }
        return
    }
    Row(modifier = modifier, verticalAlignment = Alignment.Vertical.CenterVertically) {
        Text(text = entry.slot.arabicName, style = style)
        Spacer(GlanceModifier.defaultWeight())
        Text(text = entry.timeText(), style = style)
    }
}

/**
 * The prohibited-time row as in the app (decisions 80, 81 and 138): the title, then the sunrise with its time in a bigger
 * size, then the end. Stacked, so each part wraps by itself and [tallMakruhRowDp] can count its lines.
 */
@Composable
private fun MakruhLine(entry: WidgetEntry, endMinute: Int, style: TextStyle, sp: Float, modifier: GlanceModifier) {
    val context = LocalContext.current
    Column(modifier = modifier) {
        Text(text = entry.slot.arabicName, style = style)
        Text(
            text = context.getString(R.string.widget_makruh_from, ArabicFormat.time(entry.minute)),
            style = style.copy(fontSize = (sp * MAKRUH_SUNRISE_SCALE).sp),
        )
        Text(text = context.getString(R.string.widget_makruh_to, ArabicFormat.time(endMinute)), style = style)
    }
}
