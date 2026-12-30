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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import work.ahmedhatem.mawaqit.settings.settingsStore
import work.ahmedhatem.mawaqit.ui.ArabicFormat

internal const val SMALL_PADDING_DP = 8f
internal const val SMALL_NAME_SP = 20f
internal const val SMALL_TEXT_SP = 14f

/** Whole minutes from [now] to [target], rounded up and at least 1, so the text never shows 0 before the time itself. */
fun minutesUntil(now: Instant, target: Instant): Int {
    val seconds = Duration.between(now, target).seconds
    return ((seconds + 59) / 60).toInt().coerceAtLeast(1)
}

@Composable
internal fun SmallContent(surface: GlanceModifier, next: WidgetEntry, left: String, scale: Float) {
    Column(
        modifier = surface.padding(SMALL_PADDING_DP.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Text(text = next.slot.arabicName, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = (SMALL_NAME_SP * scale).sp, fontWeight = FontWeight.Bold))
        Text(text = next.timeText(), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = (SMALL_TEXT_SP * scale).sp))
        Text(text = "باقي $left", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = (SMALL_TEXT_SP * scale).sp))
    }
}
