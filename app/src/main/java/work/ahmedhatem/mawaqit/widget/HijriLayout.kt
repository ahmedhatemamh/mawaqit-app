package work.ahmedhatem.mawaqit.widget

import kotlin.math.ceil
import kotlin.math.floor

/**
 * How the Hijri-date widget's two lines are sized to the room they have (decision 137): the Hijri date at up to
 * [HIJRI_SP] with the Gregorian date under it at up to [GREGORIAN_SP], both shrinking together (to [MIN_HIJRI_SP] and
 * [MIN_GREGORIAN_SP]) before anything is cut off. When even the smallest sizes cannot hold both, the Gregorian line goes
 * ([gregorianSp] null). Only when the smallest Hijri line still does not fit is the text limited to [hijriMaxLines] lines
 * (ellipsized, never silently clipped); it is null while the whole text fits.
 */
data class HijriLayout(val hijriSp: Float?, val gregorianSp: Float?, val hijriMaxLines: Int?, val gregorianMaxLines: Int?)

const val HIJRI_SP = 22f
const val GREGORIAN_SP = 14f
const val MIN_HIJRI_SP = 14f
const val MIN_GREGORIAN_SP = 11f
private const val PADDING_DP = 16f
private const val SHRINK_STEPS = 16
private const val LINE_HEIGHT = 1.25f

/** How many lines [chars] characters take at [sp] in [roomDp] of width (an estimate that errs on the long side). */
fun hijriTextLines(chars: Int, sp: Float, fontScale: Float, roomDp: Float): Int =
    ceil(chars * CHAR_WIDTH_EM * sp * fontScale.coerceAtLeast(1f) / roomDp.coerceAtLeast(1f)).toInt().coerceAtLeast(1)

/** The height of [lines] lines of text at [sp] and the user's [fontScale]. */
fun hijriTextHeightDp(lines: Int, sp: Float, fontScale: Float): Float = lines * LINE_HEIGHT * sp * fontScale.coerceAtLeast(1f)

/** The sizes for a widget [widthDp] by [heightDp] at [fontScale]; a text with 0 characters is not shown. */
fun hijriLayout(widthDp: Float, heightDp: Float, fontScale: Float, hijriChars: Int, gregorianChars: Int): HijriLayout {
    val room = widthDp - PADDING_DP
    val available = heightDp - PADDING_DP
    fun height(chars: Int, sp: Float) = if (chars == 0) 0f else hijriTextHeightDp(hijriTextLines(chars, sp, fontScale, room), sp, fontScale)
    if (hijriChars > 0 && gregorianChars > 0) {
        for (step in 0..SHRINK_STEPS) {
            val t = 1f - step / SHRINK_STEPS.toFloat()
            val hijri = MIN_HIJRI_SP + (HIJRI_SP - MIN_HIJRI_SP) * t
            val gregorian = MIN_GREGORIAN_SP + (GREGORIAN_SP - MIN_GREGORIAN_SP) * t
            if (height(hijriChars, hijri) + height(gregorianChars, gregorian) <= available) {
                return HijriLayout(hijri, gregorian, null, null)
            }
        }
    }
    // One line only: the Hijri date when there is one, otherwise the Gregorian date.
    val (chars, maxSp, minSp) = if (hijriChars > 0) Triple(hijriChars, HIJRI_SP, MIN_HIJRI_SP) else Triple(gregorianChars, GREGORIAN_SP, MIN_GREGORIAN_SP)
    var sp = maxSp
    while (sp >= minSp - 0.001f) {
        if (height(chars, sp) <= available) return single(hijriChars > 0, sp, null)
        sp -= 0.5f
    }
    val lines = floor(available / hijriTextHeightDp(1, minSp, fontScale)).toInt().coerceAtLeast(1)
    return single(hijriChars > 0, minSp, lines)
}

private fun single(hijri: Boolean, sp: Float, maxLines: Int?) =
    if (hijri) HijriLayout(sp, null, maxLines, null) else HijriLayout(null, sp, null, maxLines)
