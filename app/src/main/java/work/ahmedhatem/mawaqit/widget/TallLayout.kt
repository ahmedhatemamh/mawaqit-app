package work.ahmedhatem.mawaqit.widget

/**
 * How the tall widget's text is sized to the room it has (decision 134): the date line and at least three prayer lines are
 * kept, and the text shrinks (down to [MIN_ENTRY_SP]) before anything is cut off. The date line is the first to go, only
 * when even the smallest text cannot hold it with three lines at the user's font size. [dateSp] is null when it is not shown.
 */
data class TallLayout(val entrySp: Float, val dateSp: Float?, val lines: Int)

const val ENTRY_SP = 16f
const val DATE_SP = 14f
const val MIN_ENTRY_SP = 12f
private const val PADDING_DP = 16f
private const val MIN_LINES = 3
private const val MAX_LINES = 1 + WidgetModel.FOLLOWING

/** One line's height: its text (about 1.25 times the size, growing with the font scale) plus its padding. */
fun tallRowDp(sp: Float, fontScale: Float): Float = 10f + 1.25f * sp * fontScale.coerceAtLeast(1f)

/** The text sizes and the number of prayer lines for a widget [heightDp] high at the user's [fontScale]. */
fun tallLayout(heightDp: Float, fontScale: Float, hasDate: Boolean): TallLayout {
    val s = fontScale.coerceAtLeast(1f)
    val available = heightDp - PADDING_DP
    if (hasDate) {
        // Date line plus three lines: 40 + 1.25 * s * (date + 3 * entry) dp, with the date at 14/16 of the entry size.
        val entry = minOf(ENTRY_SP, (available - 40f) / (1.25f * s * (DATE_SP / ENTRY_SP + 3f)))
        if (entry >= MIN_ENTRY_SP) {
            val date = entry * DATE_SP / ENTRY_SP
            val lines = ((available - tallRowDp(date, s)) / tallRowDp(entry, s)).toInt().coerceIn(MIN_LINES, MAX_LINES)
            return TallLayout(entry, date, lines)
        }
    }
    val entry = ((available - 30f) / (3.75f * s)).coerceIn(MIN_ENTRY_SP, ENTRY_SP)
    val lines = (available / tallRowDp(entry, s)).toInt().coerceIn(MIN_LINES, MAX_LINES)
    return TallLayout(entry, null, lines)
}
