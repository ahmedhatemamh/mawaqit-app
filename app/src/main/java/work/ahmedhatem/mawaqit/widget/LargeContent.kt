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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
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
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker

internal data class LargeView(
    val model: WidgetModel, val hijri: String?, val gregorian: String, val countdown: String, val fasting: String?,
)

@Composable
internal fun LargeContent(
    surface: GlanceModifier, view: LargeView, layout: LargeLayout, entries: List<WidgetEntry>, nextText: String,
    rightToLeft: Boolean,
) {
    val date = TextStyle(
        color = GlanceTheme.colors.onSurfaceVariant, fontSize = (layout.sp * LARGE_DATE_SCALE).sp, textAlign = TextAlign.Center,
    )
    Column(
        modifier = surface
            .padding(LARGE_PADDING_DP.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        if (layout.hijri && view.hijri != null) Text(text = view.hijri, modifier = GlanceModifier.fillMaxWidth(), style = date)
        if (layout.gregorian) Text(text = view.gregorian, modifier = GlanceModifier.fillMaxWidth(), style = date)
        if (layout.fasting && view.fasting != null) {
            Text(
                text = view.fasting,
                modifier = GlanceModifier.fillMaxWidth(),
                style = date.copy(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Medium),
            )
        }
        // The coming moment has a card of its own, as on the app's main screen (DEC-158).
        Column(
            modifier = GlanceModifier.fillMaxWidth().background(GlanceTheme.colors.secondaryContainer).cornerRadius(12.dp)
                .padding(vertical = LARGE_CARD_PADDING_DP.dp),
            horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
        ) {
            Text(
                text = nextText,
                modifier = GlanceModifier.fillMaxWidth(),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface, fontSize = (layout.sp * LARGE_NEXT_SCALE).sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                ),
            )
            Text(
                text = view.countdown,
                modifier = GlanceModifier.fillMaxWidth(),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = layout.sp.sp, textAlign = TextAlign.Center),
            )
        }
        // The first entry is the passed one, the second the coming one.
        when (layout.mode) {
            LargeMode.SHORT -> Unit
            LargeMode.MEDIUM -> Column(modifier = GlanceModifier.fillMaxWidth()) {
                val cells = entries.mapIndexed { index, entry -> Cell(entry, current = index == 1, dimmed = index == 0) }
                for (row in cells.chunked(LARGE_GRID_COLUMNS)) {
                    // An empty cell keeps the columns of a short last row as wide as the others.
                    val padded = row + List(LARGE_GRID_COLUMNS - row.size) { null }
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        for (cell in stripOrder(padded, rightToLeft)) {
                            if (cell == null) Spacer(GlanceModifier.defaultWeight())
                            else StripCell(cell, layout.sp, GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
            LargeMode.LARGE -> Column(modifier = GlanceModifier.fillMaxWidth()) {
                entries.forEachIndexed { index, entry -> EntryLine(entry, current = index == 1, dimmed = index == 0, sp = layout.sp) }
            }
        }
    }
}
