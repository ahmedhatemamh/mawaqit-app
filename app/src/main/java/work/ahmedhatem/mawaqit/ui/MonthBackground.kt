package work.ahmedhatem.mawaqit.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat

/**
 * The colours every screen, list, dialog and bar takes in a month with its own look. [top] and [bottom] are the ends of
 * the background; the raised surfaces are lighter shades of the bottom one, so text on them stays readable.
 */
internal fun monthScheme(top: Color, bottom: Color): ColorScheme {
    val white = Color.White
    fun raised(amount: Float) = lerp(bottom, white, amount)
    return darkColorScheme(
        primary = Color(0xFFFFE3A3),
        onPrimary = Color(0xFF3A2D00),
        primaryContainer = raised(0.2f),
        onPrimaryContainer = white,
        secondary = Color(0xFFFFE08A),
        onSecondary = Color(0xFF3A2D00),
        secondaryContainer = raised(0.25f),
        onSecondaryContainer = white,
        error = Color(0xFFFFE0DB),
        onError = Color(0xFF5F1410),
        background = bottom,
        onBackground = white,
        surface = bottom,
        onSurface = white,
        onSurfaceVariant = white.copy(alpha = 0.9f),
        // The lists sit on a darker panel, so the green strength of the rows stays visible.
        surfaceVariant = Color.Black,
        outline = white.copy(alpha = 0.6f),
        surfaceContainerLowest = bottom,
        surfaceContainerLow = raised(0.04f),
        surfaceContainer = raised(0.06f),
        surfaceContainerHigh = raised(0.08f),
        surfaceContainerHighest = raised(0.12f),
    )
}

/**
 * The whole app in the month's colour, with light text on it (DEC-158, DEC-159). A month without its own look, or the
 * setting switched off, leaves the app as it is. The content stays in one place in both cases, so a change of the look
 * does not reset what the screens remember.
 */
@Composable
internal fun MonthBackground(style: MonthStyle, content: @Composable () -> Unit) {
    val colors = style.colors()
    if (colors != null) LightSystemBarText()
    val scheme = if (colors == null) MaterialTheme.colorScheme else monthScheme(colors.first(), colors.last())
    val background = if (colors == null) Modifier else Modifier.background(Brush.verticalGradient(colors)).testTag("month_background")
    Box(Modifier.fillMaxSize().then(background)) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalContentColor provides if (colors == null) LocalContentColor.current else Color.White) {
                content()
            }
        }
    }
}

/**
 * From Android 15 the app draws behind the system bars, so their icons must turn light on the dark background. They go
 * back when the look is left.
 */
@Composable
private fun LightSystemBarText() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = controller?.isAppearanceLightStatusBars
        val navigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (status != null) controller.isAppearanceLightStatusBars = status
            if (navigation != null) controller.isAppearanceLightNavigationBars = navigation
        }
    }
}
