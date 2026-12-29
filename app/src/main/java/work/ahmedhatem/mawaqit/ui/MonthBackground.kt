package work.ahmedhatem.mawaqit.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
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
 * The whole screen in the month's colour, with light text on it (DEC-158). A month without its own look, or the setting
 * switched off, leaves the screen as it is.
 */
@Composable
internal fun MonthBackground(style: MonthStyle, content: @Composable () -> Unit) {
    val colors = style.colors()
    if (colors == null) {
        content()
        return
    }
    LightStatusBarText()
    val white = Color.White
    val scheme = darkColorScheme(
        primary = Color(0xFFE2BE6A),
        onPrimary = Color(0xFF3A2D00),
        secondary = Color(0xFFE6C75A),
        onSurface = white,
        onSurfaceVariant = white.copy(alpha = 0.85f),
        // The list of times sits on a darker panel, so the green strength of its rows stays visible.
        surfaceVariant = Color.Black,
        surface = colors.last(),
        background = colors.last(),
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(colors)).testTag("month_background")) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalContentColor provides white) { content() }
        }
    }
}

/**
 * From Android 15 the app draws behind the status bar, so its icons must turn light on the dark background. They go
 * back when the screen is left.
 */
@Composable
private fun LightStatusBarText() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}
