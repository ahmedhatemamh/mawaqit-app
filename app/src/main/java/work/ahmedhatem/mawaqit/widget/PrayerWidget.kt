package work.ahmedhatem.mawaqit.widget

import android.content.Context
import android.util.Log
import android.view.View
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

private class PrayerTexts(val view: LargeView, val countdown: String)

/** The one prayer widget (DEC-157): resizable, and its look follows its size (see [prayerShape]). */
class PrayerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Set the alarm of the next redraw now: the system asks for a first drawing when the widget is added.
        WidgetUpdater.scheduleNext(context)
        val store = settingsStore(context)
        val first = store.settings.first()
        val estimated = context.getString(R.string.uncertain_hijri)
        val hijriStore = HijriSyncWorker.store(context)
        provideContent {
            // A running session is not started again by an update: the saved settings arrive as a flow, and the clock
            // moment arrives as a changed state value (see WidgetUpdater.redraw), so each redraw builds its own model.
            val settings by store.settings.collectAsState(first)
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            // Read again at each redraw (midnight, a prayer moment, a finished sync): the stored months may have changed.
            val texts = remember(settings, tick) {
                val now = Instant.now()
                val model = WidgetModel.build(now, settings.place.latitude, settings.place.longitude, settings.makruhMinutes)
                val hijri = runCatching { WidgetModel.hijriText(HijriCalendar(hijriStore.loadMonths()), now, estimated) }
                    .onFailure { Log.e("PrayerWidget", "Could not build the Hijri date", it) }
                    .getOrNull()
                val countdown = ArabicFormat.countdown(minutesUntil(now, model.following.first().instant))
                val fasting = WidgetFasting.line(context, now, settings) { HijriCalendar(hijriStore.loadMonths()) }
                PrayerTexts(LargeView(model, hijri, WidgetModel.gregorianText(now), "باقي $countdown", fasting), countdown)
            }
            val style = remember(settings, tick) {
                widgetMonthStyle(Instant.now(), settings) { HijriCalendar(hijriStore.loadMonths()) }
            }
            // Read at each redraw: a running session outlives a change of the font size or of the language.
            val configuration = context.resources.configuration
            val fontScale = configuration.fontScale
            val rightToLeft = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val size = LocalSize.current
            val width = size.width.value
            val height = size.height.value
            val shape = prayerShape(width, height)
            // A resize can bring the countdown in: the alarm must then move to the next minute.
            LaunchedEffect(shape) { WidgetUpdater.scheduleNext(context) }
            val view = texts.view
            val model = view.model
            val next = model.following.first()
            GlanceTheme {
                when (shape) {
                    PrayerShape.SMALL -> {
                        val scale = smallScale(
                            width, height, fontScale, next.slot.arabicName.length, next.timeText().length,
                            view.countdown.length,
                        )
                        MonthSurface(style, null, fontScale) { SmallContent(it, next, texts.countdown, scale) }
                    }
                    PrayerShape.STRIP -> MonthSurface(style, null, fontScale) { StripContent(it, model, fontScale, rightToLeft) }
                    PrayerShape.TALL -> {
                        // The text is sized to the width and height (decisions 134, 135): shrink before anything is cut
                        // off; the date line goes only as a last resort.
                        val isMakruh = (listOf(model.previous) + model.following).map { it.slot == WidgetSlot.MAKRUH }
                        val dateChars = view.hijri?.length ?: 0
                        val fastingChars = view.fasting?.length ?: 0
                        val fitted = tallLayoutWithFasting(width, height, fontScale, dateChars, fastingChars, isMakruh)
                        val layout = grownTall(fitted, width, height, fontScale, dateChars, fastingChars, isMakruh)
                        MonthSurface(style, tallTopLine(layout, view.hijri?.length ?: 0), fontScale) {
                            TallContent(it, model, layout, view.hijri, view.fasting)
                        }
                    }
                    PrayerShape.LARGE -> {
                        val entries = visibleEntries(model, LARGE_ENTRIES)
                        val nextText = "${next.slot.arabicName} ${next.timeText()}"
                        val lengths = LargeTexts(
                            view.hijri?.length ?: 0, view.gregorian.length, nextText.length, view.countdown.length,
                            view.fasting?.length ?: 0,
                        )
                        val slots = entries.map { it.slot }
                        val fitted = largeLayout(width, height, fontScale, slots, lengths)
                        val layout = grownLarge(fitted, width, height, fontScale, slots, lengths)
                        MonthSurface(style, largeTopLine(layout, lengths), fontScale) {
                            LargeContent(it, view, layout, entries, nextText, rightToLeft)
                        }
                    }
                }
            }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}
