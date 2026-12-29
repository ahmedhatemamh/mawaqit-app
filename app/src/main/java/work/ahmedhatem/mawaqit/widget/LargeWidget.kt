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

/** W3 (decisions 74 and 136): the two dates, the coming moment with its countdown, and the day's moments when there is room. */
class LargeWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next redraw now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        val first = store.settings.first()
        val estimated = context.getString(R.string.uncertain_hijri)
        val hijriStore = HijriSyncWorker.store(context)
        provideContent {
            // See TallWidget: settings arrive as a flow, the clock moment as a changed state value.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val view = remember(settings, tick) {
                val now = Instant.now()
                val model = WidgetModel.build(now, settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
                val hijri = runCatching { WidgetModel.hijriText(HijriCalendar(hijriStore.loadMonths()), now, estimated) }
                    .onFailure { android.util.Log.e("LargeWidget", "Could not build the Hijri date", it) }
                    .getOrNull()
                val left = ArabicFormat.countdown(minutesUntil(now, model.following.first().instant))
                val fasting = WidgetFasting.line(context, now, settings) { HijriCalendar(hijriStore.loadMonths()) }
                LargeView(model, hijri, WidgetModel.gregorianText(now), "باقي $left", fasting)
            }
            // Read at each redraw: a running session outlives a change of the font size or of the language.
            val configuration = context.resources.configuration
            val rightToLeft = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val style = remember(settings, tick) {
                widgetMonthStyle(Instant.now(), settings) { HijriCalendar(hijriStore.loadMonths()) }
            }
            val size = LocalSize.current
            val next = view.model.following.first()
            val entries = visibleEntries(view.model, LARGE_ENTRIES)
            val nextText = "${next.slot.arabicName} ${next.timeText()}"
            val texts = LargeTexts(view.hijri?.length ?: 0, view.gregorian.length, nextText.length, view.countdown.length, view.fasting?.length ?: 0)
            val layout = largeLayout(size.width.value, size.height.value, configuration.fontScale, entries.map { it.slot }, texts)
            GlanceTheme {
                MonthSurface(style, largeTopLine(layout, texts), configuration.fontScale) {
                    LargeContent(it, view, layout, entries, nextText, rightToLeft)
                }
            }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

private data class LargeView(
    val model: WidgetModel, val hijri: String?, val gregorian: String, val countdown: String, val fasting: String?,
)

@Composable
private fun LargeContent(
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
