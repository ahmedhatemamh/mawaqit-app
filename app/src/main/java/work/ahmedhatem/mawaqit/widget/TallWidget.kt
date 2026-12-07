package work.ahmedhatem.mawaqit.widget

import android.content.Context
import androidx.compose.runtime.Composable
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
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

/** The text of a line's time: one time, or "from - to" for a period. */
fun WidgetEntry.timeText(): String =
    if (fromMinute == null) ArabicFormat.time(minute) else "${ArabicFormat.time(fromMinute)} - ${ArabicFormat.time(minute)}"

/** How many of the lines fit a height: the previous moment plus the following ones, at least 3 lines. */
fun linesThatFit(heightDp: Float): Int = ((heightDp - 16f) / LINE_DP).toInt().coerceIn(3, 1 + WidgetModel.FOLLOWING)

private const val LINE_DP = 30f

/** W4: the moment that passed, then the next six, drawn from the clock at the time the system asks. */
class TallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = settingsStore(context).settings.first()
        val model = WidgetModel.build(Instant.now(), settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
        provideContent { GlanceTheme { TallContent(model) } }
    }
}

@Composable
private fun TallContent(model: WidgetModel) {
    val lines = linesThatFit(LocalSize.current.height.value)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        EntryLine(model.previous, current = false, dimmed = true)
        model.following.take(lines - 1).forEachIndexed { index, entry -> EntryLine(entry, current = index == 0, dimmed = false) }
    }
}

@Composable
private fun EntryLine(entry: WidgetEntry, current: Boolean, dimmed: Boolean) {
    val color = if (dimmed) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    val style = TextStyle(color = color, fontSize = 16.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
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
