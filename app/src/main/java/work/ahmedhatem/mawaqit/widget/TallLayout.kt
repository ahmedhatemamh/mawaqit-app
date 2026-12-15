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

/** The title segment of the prohibited-time row: "وقت النهي عن الصلاة" (19 characters). */
private const val MAKRUH_TITLE_CHARS = 19
/** "من الشروق " plus a 12-hour time such as "12:05 ص" (7 characters): the longest the segment gets. */
private const val MAKRUH_FROM_CHARS = 17
/** "وحتى " plus the same longest time. */
private const val MAKRUH_TO_CHARS = 12
/** The sunrise segment is bigger than the rest of the row, as in the app (decision 138): this share of the entry size. */
const val MAKRUH_SUNRISE_SCALE = 1.25f

/** Characters per lines of one segment at [sp]: its wrapped lines at the user's font size in [roomDp] (an estimate that errs long). */
private fun segmentLines(chars: Int, sp: Float, fontScale: Float, roomDp: Float): Int =
    ceil(chars * CHAR_WIDTH_EM * sp * fontScale.coerceAtLeast(1f) / roomDp.coerceAtLeast(1f)).toInt().coerceAtLeast(1)

/**
 * The height of the prohibited-time row in a widget [widthDp] wide (decision 138): three stacked segments (the title, the
 * sunrise with its time in a bigger size, the end time), each wrapping on its own, plus the row padding. A normal row
 * is one line ([tallRowDp]).
 */
fun tallMakruhRowDp(sp: Float, fontScale: Float, widthDp: Float): Float {
    val s = fontScale.coerceAtLeast(1f)
    val room = (widthDp - DATE_SIDE_PADDING_DP).coerceAtLeast(1f)
    val big = sp * MAKRUH_SUNRISE_SCALE
    return 10f + 1.25f * s * (
        segmentLines(MAKRUH_TITLE_CHARS, sp, s, room) * sp +
            segmentLines(MAKRUH_FROM_CHARS, big, s, room) * big +
            segmentLines(MAKRUH_TO_CHARS, sp, s, room) * sp
        )
}

private fun rowDp(makruh: Boolean, sp: Float, fontScale: Float, widthDp: Float): Float =
    if (makruh) tallMakruhRowDp(sp, fontScale, widthDp) else tallRowDp(sp, fontScale)

/** The height of the first [count] rows of [isMakruh] (the passed row, then the coming ones). */
private fun rowsDp(isMakruh: List<Boolean>, count: Int, sp: Float, fontScale: Float, widthDp: Float): Float =
    isMakruh.take(count).sumOf { rowDp(it, sp, fontScale, widthDp).toDouble() }.toFloat()

/**
 * The rows a widget draws for [lines] lines of room: the passed row then the coming ones, or, when there is room for one
 * line only, just the coming one, so the next moment stays visible (spec 8.1).
 */
fun visibleEntries(model: WidgetModel, lines: Int): List<WidgetEntry> =
    if (lines <= 1) model.following.take(1) else (listOf(model.previous) + model.following).take(lines)

/**
 * The text sizes and the number of prayer lines for a widget [widthDp] wide and [heightDp] high at the user's [fontScale].
 * [dateChars] is the length of the date line, or 0 when there is none. [isMakruh] says, for the passed row and then the
 * coming ones in order, which rows are the prohibited-time row (taller than the others, decision 138); rows past its end
 * are normal.
 */
fun tallLayout(widthDp: Float, heightDp: Float, fontScale: Float, dateChars: Int, isMakruh: List<Boolean> = emptyList()): TallLayout {
    val s = fontScale.coerceAtLeast(1f)
    val available = heightDp - PADDING_DP
    val rows = isMakruh + List((MAX_LINES - isMakruh.size).coerceAtLeast(0)) { false }
    fun rowsHeight(count: Int, sp: Float) = rowsDp(rows, count, sp, s, widthDp)
    // Three rows are always kept, except at the very smallest sizes when the tall prohibited-time row is one of them:
    // there fewer rows are shown rather than a row cut off (decision 138). One row is the coming one in the normal
    // one-line form, even for the prohibited period (see [visibleEntries]), so it is as tall as any normal row.
    val floor = if (rows.take(MIN_LINES).any { it }) 1 else MIN_LINES
    fun heightOf(count: Int, sp: Float) = if (count == 1) tallRowDp(sp, s) else rowsHeight(count, sp)
    /** The most rows ([floor] to 8) that fit in [room] at [sp]; [floor] even when they do not. */
    fun fitting(room: Float, sp: Float): Int =
        (MAX_LINES downTo floor).firstOrNull { heightOf(it, sp) <= room } ?: floor
    if (dateChars > 0) {
        // The largest entry size (date at 14/16 of it) that holds the wrapped date and three lines.
        var entry = ENTRY_SP
        while (entry >= MIN_ENTRY_SP - 0.001f) {
            val date = entry * DATE_SP / ENTRY_SP
            val dateRow = tallDateRowDp(dateChars, date, s, widthDp)
            if (dateRow + rowsHeight(MIN_LINES, entry) <= available) {
                return TallLayout(entry, date, fitting(available - dateRow, entry))
            }
            entry -= SIZE_STEP_SP
        }
    }
    // Without the date line: the largest size that holds three rows, else the smallest.
    var entry = ENTRY_SP
    while (entry > MIN_ENTRY_SP && rowsHeight(MIN_LINES, entry) > available) entry -= SIZE_STEP_SP
    entry = entry.coerceAtLeast(MIN_ENTRY_SP)
    return TallLayout(entry, null, fitting(available, entry))
}
