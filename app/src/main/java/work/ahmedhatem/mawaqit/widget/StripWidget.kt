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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.LocalSize
import androidx.glance.text.TextAlign
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import android.view.View
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

/** W2 (decision 70): the moments side by side, from the passed one, drawn from the clock at the time the system asks. */
class StripWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next moment now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        val first = store.settings.first()
        provideContent {
            // A running session is not started again by an update: the saved settings arrive as a flow, and the clock
            // moment arrives as a changed state value (see WidgetUpdater.redraw), so each redraw builds its own model.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val model = remember(settings, tick) {
                WidgetModel.build(Instant.now(), settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
            }
            // Read at each redraw: a running session outlives a change of the font size or of the language.
            val configuration = context.resources.configuration
            val rightToLeft = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            GlanceTheme { StripContent(model, configuration.fontScale, rightToLeft) }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@Composable
private fun StripContent(model: WidgetModel, fontScale: Float, rightToLeft: Boolean) {
    val size = LocalSize.current
    val slots = (listOf(model.previous) + model.following).map { it.slot }
    val layout = stripLayout(size.width.value, size.height.value, fontScale, slots)
    val single = layout.cells <= 1
    val cells = visibleEntries(model, layout.cells).mapIndexed { index, entry ->
        Cell(entry, current = single || index == 1, dimmed = !single && index == 0)
    }
    Row(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp)
            .padding(STRIP_PADDING_DP.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        for (cell in stripOrder(cells, rightToLeft)) StripCell(cell, layout.sp, GlanceModifier.defaultWeight())
    }
}

internal data class Cell(val entry: WidgetEntry, val current: Boolean, val dimmed: Boolean)

/** One moment: its name above its time; the prohibited period has its start and end times. */
@Composable
internal fun StripCell(cell: Cell, sp: Float, width: GlanceModifier) {
    val color = if (cell.dimmed) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface
    val style = TextStyle(
        color = color, fontSize = sp.sp, textAlign = TextAlign.Center,
        fontWeight = if (cell.current) FontWeight.Bold else FontWeight.Normal,
    )
    val base = width.padding(STRIP_CELL_PADDING_DP.dp)
    val modifier = if (cell.current) base.background(GlanceTheme.colors.secondaryContainer).cornerRadius(8.dp) else base
    val entry = cell.entry
    Column(modifier = modifier, horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
        val name = if (entry.slot == WidgetSlot.MAKRUH) STRIP_MAKRUH_NAME else entry.slot.arabicName
        Text(text = name, modifier = GlanceModifier.fillMaxWidth(), style = style)
        Text(text = ArabicFormat.time(entry.minute), modifier = GlanceModifier.fillMaxWidth(), style = style)
        entry.untilMinute?.let { Text(text = ArabicFormat.time(it), modifier = GlanceModifier.fillMaxWidth(), style = style) }
    }
}
