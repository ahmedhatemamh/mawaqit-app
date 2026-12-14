package work.ahmedhatem.mawaqit.widget

import kotlin.math.ceil

/**
 * How the tall widget's text is sized to the room it has (decisions 134 and 135): the date line (which wraps in a narrow
 * widget) and at least three prayer lines are kept, and the text shrinks (down to [MIN_ENTRY_SP]) before anything is cut off.
 * The date line is the first to go, only when even the smallest text cannot hold it with three lines at the user's font size.
 * [dateSp] is null when it is not shown.
 */
data class TallLayout(val entrySp: Float, val dateSp: Float?, val lines: Int)

const val ENTRY_SP = 16f
const val DATE_SP = 14f
const val MIN_ENTRY_SP = 12f
private const val PADDING_DP = 16f
/** Widget padding plus the padding of the date row itself, on both sides (8 + 8 dp each). */
private const val DATE_SIDE_PADDING_DP = 32f
/** A safe average width of one Arabic character, as a share of the text size (a little wide on purpose). */
internal const val CHAR_WIDTH_EM = 0.52f
private const val MIN_LINES = 3
private const val MAX_LINES = 1 + WidgetModel.FOLLOWING
private const val SIZE_STEP_SP = 0.25f

/** One line's height: its text (about 1.25 times the size, growing with the font scale) plus its padding. */
fun tallRowDp(sp: Float, fontScale: Float): Float = 10f + 1.25f * sp * fontScale.coerceAtLeast(1f)

/** How many lines a date of [chars] characters needs at [sp] in a widget [widthDp] wide (an estimate that errs on the long side). */
fun tallDateLines(chars: Int, sp: Float, fontScale: Float, widthDp: Float): Int {
    val room = (widthDp - DATE_SIDE_PADDING_DP).coerceAtLeast(1f)
    return ceil(chars * CHAR_WIDTH_EM * sp * fontScale.coerceAtLeast(1f) / room).toInt().coerceAtLeast(1)
}

/** The height of the date row: its wrapped lines plus its padding. */
fun tallDateRowDp(chars: Int, sp: Float, fontScale: Float, widthDp: Float): Float =
    10f + tallDateLines(chars, sp, fontScale, widthDp) * 1.25f * sp * fontScale.coerceAtLeast(1f)

/**
 * The text sizes and the number of prayer lines for a widget [widthDp] wide and [heightDp] high at the user's [fontScale].
 * [dateChars] is the length of the date line, or 0 when there is none.
 */
fun tallLayout(widthDp: Float, heightDp: Float, fontScale: Float, dateChars: Int): TallLayout {
    val s = fontScale.coerceAtLeast(1f)
    val available = heightDp - PADDING_DP
    if (dateChars > 0) {
        // The largest entry size (date at 14/16 of it) that holds the wrapped date and three lines.
        var entry = ENTRY_SP
        while (entry >= MIN_ENTRY_SP - 0.001f) {
            val date = entry * DATE_SP / ENTRY_SP
            val dateRow = tallDateRowDp(dateChars, date, s, widthDp)
            if (dateRow + MIN_LINES * tallRowDp(entry, s) <= available) {
                val lines = ((available - dateRow) / tallRowDp(entry, s)).toInt().coerceIn(MIN_LINES, MAX_LINES)
                return TallLayout(entry, date, lines)
            }
            entry -= SIZE_STEP_SP
        }
    }
    val entry = ((available - 30f) / (3.75f * s)).coerceIn(MIN_ENTRY_SP, ENTRY_SP)
    val lines = (available / tallRowDp(entry, s)).toInt().coerceIn(MIN_LINES, MAX_LINES)
    return TallLayout(entry, null, lines)
}
