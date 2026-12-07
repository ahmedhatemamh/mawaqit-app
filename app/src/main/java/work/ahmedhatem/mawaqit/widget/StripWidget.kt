package work.ahmedhatem.mawaqit.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.LocalSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.settings.settingsStore

/**
 * How many of the moments fit a width at the user's font scale (DEC-070): the moment that passed plus the following
 * ones, at least 3. A cell is about [CELL_DP] wide at normal size and grows with the font scale (a scale below 1 is not
 * trusted to shrink it).
 */
fun cellsThatFit(widthDp: Float, fontScale: Float = 1f): Int =
    ((widthDp - 16f) / cellDp(fontScale)).toInt().coerceIn(3, 1 + WidgetModel.FOLLOWING)

private const val CELL_DP = 64f

internal fun cellDp(fontScale: Float): Float = CELL_DP * fontScale.coerceAtLeast(1f)

/** W2: the moment that passed, then the following ones, in one row; the next one stands out. Drawn from the clock at the time the system asks. */
class StripWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next moment now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        // Read when the drawing starts: a change of the font size starts the drawing again.
        val fontScale = context.resources.configuration.fontScale
        val first = store.settings.first()
        provideContent {
            // See TallWidget: settings arrive as a flow, the clock moment as a changed state value.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val model = remember(settings, tick) {
                WidgetModel.build(Instant.now(), settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
            }
            GlanceTheme { StripContent(model, fontScale) }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@Composable
private fun StripContent(model: WidgetModel, fontScale: Float) {
    val cells = cellsThatFit(LocalSize.current.width.value, fontScale)
    val cellWidth = cellDp(fontScale).dp
    Row(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Cell(model.previous, cellWidth, current = false, dimmed = true)
        model.following.take(cells - 1).forEachIndexed { index, entry -> Cell(entry, cellWidth, current = index == 0, dimmed = false) }
    }
}

@Composable
private fun Cell(entry: WidgetEntry, cellWidth: androidx.compose.ui.unit.Dp, current: Boolean, dimmed: Boolean) {
    val color = if (dimmed) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    val weight = if (current) FontWeight.Bold else FontWeight.Normal
    val base = GlanceModifier.width(cellWidth).padding(horizontal = 2.dp, vertical = 4.dp)
    Column(
        modifier = if (current) base.background(GlanceTheme.colors.secondaryContainer).cornerRadius(8.dp) else base,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Text(text = entry.slot.arabicName, style = TextStyle(color = color, fontSize = 14.sp, fontWeight = weight, textAlign = TextAlign.Center))
        // The forbidden period shows "from - to" and wraps to a second line in its narrow cell.
        Text(text = entry.timeText(), style = TextStyle(color = color, fontSize = 12.sp, fontWeight = weight, textAlign = TextAlign.Center))
    }
}
