package work.ahmedhatem.mawaqit.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** The month's colours must not hide the data: text stays readable on every background the scheme draws it on. */
class MonthSchemeTest {
    private fun contrast(text: Color, background: Color): Float {
        val a = text.compositeOver(background).luminance()
        val b = background.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    @Test
    fun textIsReadableOnEveryMonthsSurfaces() {
        for (style in MonthStyle.entries) {
            val colors = style.colors() ?: continue
            val scheme = monthScheme(colors.first(), colors.last())
            val backgrounds = colors + listOf(scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)
            val texts = listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.secondary, scheme.error)
            for (background in backgrounds) {
                for (text in texts) {
                    val ratio = contrast(text, background)
                    assertTrue("$style: $text on $background is $ratio", ratio >= 4.5f)
                }
            }
        }
    }
}
