package work.ahmedhatem.mawaqit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The two ends of the screen's background for a month with its own look; null for the usual one. */
internal fun MonthStyle.colors(): List<Color>? = when (this) {
    MonthStyle.NORMAL -> null
    MonthStyle.MUHARRAM -> listOf(Color(0xFF25596B), Color(0xFF143845))
    MonthStyle.SACRED -> listOf(Color(0xFF1F6B4F), Color(0xFF14513B))
    MonthStyle.RAMADAN -> listOf(Color(0xFF2F3377), Color(0xFF1B1E4A))
    MonthStyle.DHUL_HIJJAH -> listOf(Color(0xFF7A6234), Color(0xFF4C3B1C))
}

internal val SacredBorder = Color(0xFFD9B56A)
private val OrnamentGold = Color(0xFFE2BE6A)

private val Crescent = PathParser().parsePathString("M52,12 A30,30 0 1,0 52,68 A23,23 0 1,1 52,12 Z").toPath()
private val LanternCap = PathParser().parsePathString("M12,22 Q23,12 34,22 V28 H12 Z").toPath()
private val LanternBody = PathParser().parsePathString("M13,30 H33 L36,62 Q23,70 10,62 Z").toPath()
private val LanternFoot = PathParser().parsePathString("M14,66 H32 L28,76 H18 Z").toPath()

/** The small drawing of the month, copied from the approved design. It says nothing, so screen readers skip it. */
@Composable
internal fun MonthOrnament(style: MonthStyle, modifier: Modifier = Modifier) {
    val (width, height) = when (style) {
        MonthStyle.NORMAL -> return
        MonthStyle.MUHARRAM, MonthStyle.DHUL_HIJJAH -> 84f to 84f
        MonthStyle.SACRED -> 40f to 40f
        MonthStyle.RAMADAN -> 46f to 88f
    }
    val shown = if (style == MonthStyle.SACRED) 1f else 0.8f
    Canvas(modifier.size((width * shown).dp, (height * shown).dp)) {
        // Draw in the design's own units.
        scale(size.width / width, size.height / height, pivot = Offset.Zero) {
            when (style) {
                MonthStyle.MUHARRAM -> drawPath(Crescent, OrnamentGold, alpha = 0.9f)
                MonthStyle.SACRED -> star(Offset(8f, 8f), 24f, SacredBorder, 2f, 1f)
                MonthStyle.RAMADAN -> lantern()
                MonthStyle.DHUL_HIJJAH -> {
                    val cream = Color(0xFFF6F3EA)
                    star(Offset(14f, 14f), 56f, cream, 3f, 0.55f)
                    drawCircle(cream, radius = 8f, center = Offset(42f, 42f), alpha = 0.55f)
                }
                MonthStyle.NORMAL -> Unit
            }
        }
    }
}

/** Two squares, one turned by half a right angle. */
private fun DrawScope.star(topLeft: Offset, side: Float, color: Color, stroke: Float, alpha: Float) {
    val square = Size(side, side)
    drawRect(color, topLeft, square, alpha = alpha, style = Stroke(stroke))
    rotate(45f, pivot = Offset(topLeft.x + side / 2, topLeft.y + side / 2)) {
        drawRect(color, topLeft, square, alpha = alpha, style = Stroke(stroke))
    }
}

private fun DrawScope.lantern() {
    drawLine(OrnamentGold, Offset(23f, 0f), Offset(23f, 18f), strokeWidth = 2f)
    drawPath(LanternCap, OrnamentGold)
    drawPath(LanternBody, OrnamentGold, alpha = 0.9f)
    drawRoundRect(Color(0xFF2F3377), Offset(21f, 38f), Size(4f, 18f), CornerRadius(2f))
    drawPath(LanternFoot, OrnamentGold)
}
