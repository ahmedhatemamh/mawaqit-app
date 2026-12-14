package work.ahmedhatem.mawaqit.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import java.time.Instant
import work.ahmedhatem.mawaqit.MainActivity
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker

/**
 * The Hijri-date widget (decision 132): the Hijri date large, the Gregorian date small under it, a tap opens the app.
 * Drawn again at 00:00 Cairo and after a background Hijri sync that stored new data (see WidgetUpdater).
 */
class HijriWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetUpdater.scheduleNext(context)
        val estimated = context.getString(R.string.uncertain_hijri)
        val hijriStore = HijriSyncWorker.store(context)
        provideContent {
            val tick = currentState<Preferences>()[WidgetUpdater.TICK]
            val texts = remember(tick) {
                val now = Instant.now()
                val hijri = runCatching { WidgetModel.hijriText(HijriCalendar(hijriStore.loadMonths()), now, estimated) }
                    .onFailure { android.util.Log.e("HijriWidget", "Could not build the Hijri date", it) }
                    .getOrNull()
                hijri to WidgetModel.gregorianText(now)
            }
            GlanceTheme { HijriContent(context, texts.first, texts.second) }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetUpdater.scheduleNext(context)
    }
}

@androidx.compose.runtime.Composable
private fun HijriContent(context: Context, hijri: String?, gregorian: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp)
            .padding(8.dp).clickable(actionStartActivity(android.content.Intent(context, MainActivity::class.java))),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        // A date that cannot be worked out (unreadable data) shows the Gregorian date alone, never a wrong Hijri one.
        if (hijri != null) {
            Text(
                text = hijri,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
        }
        Text(
            text = gregorian,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center),
        )
    }
}
