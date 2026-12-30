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

@Composable
internal fun StripContent(surface: GlanceModifier, model: WidgetModel, fontScale: Float, rightToLeft: Boolean) {
    val size = LocalSize.current
    val slots = (listOf(model.previous) + model.following).map { it.slot }
    val fitted = stripLayout(size.width.value, size.height.value, fontScale, slots)
    val layout = grownStrip(fitted, size.width.value, size.height.value, fontScale, slots)
    val single = layout.cells <= 1
    val cells = visibleEntries(model, layout.cells).mapIndexed { index, entry ->
        Cell(entry, current = single || index == 1, dimmed = !single && index == 0)
    }
    Row(
        modifier = surface.padding(STRIP_PADDING_DP.dp),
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
