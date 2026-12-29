package work.ahmedhatem.mawaqit.widget

import android.util.Log
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import java.time.Instant
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.today.TodayModel
import work.ahmedhatem.mawaqit.ui.MonthStyle

/**
 * The look the widgets take now, the same as the app's (DEC-025, DEC-124, DEC-156). The usual look when the setting is
 * off or the Hijri data cannot be read.
 */
fun widgetMonthStyle(
    now: Instant,
    settings: Settings,
    report: (Throwable) -> Unit = { Log.e("MonthSurface", "Could not work out the month's look", it) },
    calendar: () -> HijriCalendar,
): MonthStyle {
    if (!settings.monthStyle) return MonthStyle.NORMAL
    return runCatching { MonthStyle.of(TodayModel.build(now, settings, calendar()).lookMonth) }
        .onFailure(report)
        .getOrDefault(MonthStyle.NORMAL)
}

private class Look(val background: Int, val ornament: Int, val ornamentWidth: Int, val ornamentHeight: Int, val end: Color)

private fun lookOf(style: MonthStyle): Look? = when (style) {
    MonthStyle.NORMAL -> null
    MonthStyle.MUHARRAM -> Look(R.drawable.widget_month_muharram, R.drawable.widget_ornament_muharram, 28, 28, Color(0xFF143845))
    MonthStyle.SACRED -> Look(R.drawable.widget_month_sacred, R.drawable.widget_ornament_sacred, 24, 24, Color(0xFF14513B))
    MonthStyle.RAMADAN -> Look(R.drawable.widget_month_ramadan, R.drawable.widget_ornament_ramadan, 18, 34, Color(0xFF1B1E4A))
    MonthStyle.DHUL_HIJJAH -> Look(R.drawable.widget_month_dhul_hijjah, R.drawable.widget_ornament_dhul_hijjah, 28, 28, Color(0xFF4C3B1C))
}

/** Below this the drawing would sit on the text, so the colour alone says the month. */
private const val ORNAMENT_MIN_WIDTH_DP = 200f
private const val ORNAMENT_MIN_HEIGHT_DP = 110f
private const val ORNAMENT_PADDING_DP = 8f

/**
 * Whether the drawing has a corner to itself: the widget is big enough and the centred top line ([topChars] long, at
 * most [topSp]) ends before the drawing starts. A line long enough to reach the corner, or to wrap, hides it.
 */
fun ornamentFits(widthDp: Float, heightDp: Float, fontScale: Float, topChars: Int, topSp: Float, ornamentWidthDp: Int): Boolean {
    if (widthDp < ORNAMENT_MIN_WIDTH_DP || heightDp < ORNAMENT_MIN_HEIGHT_DP) return false
    val line = topChars * CHAR_WIDTH_EM * topSp * fontScale.coerceAtLeast(1f)
    return (widthDp - line) / 2 >= ornamentWidthDp + ORNAMENT_PADDING_DP
}

/** The date line at the top of a widget: its length and the size it is drawn at. */
data class TopLine(val chars: Int, val sp: Float)

// The drawing is shown only above a date line: any other line reaches the corner, so without a date there is no drawing.

fun hijriTopLine(layout: HijriLayout, hijriChars: Int, gregorianChars: Int): TopLine? = when {
    hijriChars > 0 && layout.hijriSp != null -> TopLine(hijriChars, layout.hijriSp)
    layout.gregorianSp != null -> TopLine(gregorianChars, layout.gregorianSp)
    else -> null
}

fun tallTopLine(layout: TallLayout, hijriChars: Int): TopLine? =
    layout.dateSp?.takeIf { hijriChars > 0 }?.let { TopLine(hijriChars, it) }

fun largeTopLine(layout: LargeLayout, texts: LargeTexts): TopLine? = when {
    layout.hijri -> TopLine(texts.hijriChars, layout.sp * LARGE_DATE_SCALE)
    layout.gregorian -> TopLine(texts.gregorianChars, layout.sp * LARGE_DATE_SCALE)
    else -> null
}

/**
 * The widget's background: the usual one, or the month's colour with its drawing and light text on it. [content] takes
 * the modifier its root starts with. [top] is the date line at the top, which the drawing must not cover.
 */
@Composable
fun MonthSurface(style: MonthStyle, top: TopLine?, fontScale: Float, content: @Composable (GlanceModifier) -> Unit) {
    val look = lookOf(style)
    if (look == null) {
        content(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp))
        return
    }
    val white = Color.White
    val scheme = darkColorScheme(
        primary = Color(0xFFE2BE6A),
        onSurface = white,
        onSurfaceVariant = white.copy(alpha = 0.8f),
        secondaryContainer = white.copy(alpha = 0.2f),
        onSecondaryContainer = white,
        surface = look.end,
        background = look.end,
    )
    val size = LocalSize.current
    GlanceTheme(colors = ColorProviders(light = scheme, dark = scheme)) {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(ImageProvider(look.background)).cornerRadius(16.dp),
            contentAlignment = Alignment.TopEnd,
        ) {
            content(GlanceModifier.fillMaxSize())
            if (top != null && ornamentFits(size.width.value, size.height.value, fontScale, top.chars, top.sp, look.ornamentWidth)) {
                Box(modifier = GlanceModifier.padding(ORNAMENT_PADDING_DP.dp)) {
                    Image(
                        provider = ImageProvider(look.ornament),
                        contentDescription = null,
                        modifier = GlanceModifier.size(look.ornamentWidth.dp, look.ornamentHeight.dp),
                    )
                }
            }
        }
    }
}
