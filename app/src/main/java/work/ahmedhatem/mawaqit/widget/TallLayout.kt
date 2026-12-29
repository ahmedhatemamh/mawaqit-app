package work.ahmedhatem.mawaqit.widget

import kotlin.math.ceil

/**
 * How the tall widget's text is sized to the room it has (decisions 134 and 135): the date line (which wraps in a narrow
 * widget) and at least three prayer lines are kept, and the text shrinks (down to [MIN_ENTRY_SP]) before anything is cut off.
 * The date line is the first to go, only when even the smallest text cannot hold it with three lines at the user's font size.
 * [dateSp] is null when it is not shown. [stacked] puts each time under its name, in a widget too narrow for both side by
 * side (decision 144).
 */
data class TallLayout(
    val entrySp: Float, val dateSp: Float?, val lines: Int, val stacked: Boolean = false, val fastingSp: Float? = null,
)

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
private const val SINGLE_FLOOR_SP = 1f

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

/** The longest single time, such as "12:05 ص". */
private const val ROW_TIME_CHARS = 7
/** The longest name of an ordinary row (the prohibited-time row is stacked by itself). */
private val ROW_NAME_CHARS = WidgetSlot.entries.filter { it != WidgetSlot.MAKRUH }.maxOf { it.arabicName.length }

/** A period, such as "12:05 ص - 12:25 م": what the one-line form shows for the prohibited time. */
private const val ROW_PERIOD_CHARS = 17

private fun rowNameChars(period: Boolean) = if (period) WidgetSlot.MAKRUH.arabicName.length else ROW_NAME_CHARS
private fun rowTimeChars(period: Boolean) = if (period) ROW_PERIOD_CHARS else ROW_TIME_CHARS

/**
 * Whether a name and its time do not fit side by side in a widget [widthDp] wide. [period] is for the prohibited time
 * drawn in the one-line form, the only row that shows a period beside its name.
 */
fun tallStacked(sp: Float, fontScale: Float, widthDp: Float, period: Boolean = false): Boolean =
    (rowNameChars(period) + 1 + rowTimeChars(period)) * CHAR_WIDTH_EM * sp * fontScale.coerceAtLeast(1f) >
        widthDp - DATE_SIDE_PADDING_DP

/** A row in the one-line form, or the name over the time when narrow; [period] as in [tallStacked]. */
fun tallEntryRowDp(sp: Float, fontScale: Float, widthDp: Float, period: Boolean = false): Float {
    if (!tallStacked(sp, fontScale, widthDp, period)) return tallRowDp(sp, fontScale)
    val s = fontScale.coerceAtLeast(1f)
    val room = widthDp - DATE_SIDE_PADDING_DP
    val lines = segmentLines(rowNameChars(period), sp, s, room) + segmentLines(rowTimeChars(period), sp, s, room)
    // Two texts, each with its own font padding: a line is higher here than the shared slack of tallRowDp covers
    // (measured on a device in TallRowHeightTest).
    return 8f + lines * (1.45f * sp * s + 2f)
}

private fun rowDp(makruh: Boolean, sp: Float, fontScale: Float, widthDp: Float): Float =
    if (makruh) tallMakruhRowDp(sp, fontScale, widthDp) else tallEntryRowDp(sp, fontScale, widthDp)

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
 * [tallLayout] with a fasting line of [fastingChars] characters under the date. The line is added only when at least three
 * prayer lines and the date still fit with it; otherwise the widget is laid out as without it.
 */
fun tallLayoutWithFasting(
    widthDp: Float, heightDp: Float, fontScale: Float, dateChars: Int, fastingChars: Int, isMakruh: List<Boolean> = emptyList(),
): TallLayout {
    val plain = tallLayout(widthDp, heightDp, fontScale, dateChars, isMakruh)
    if (fastingChars == 0) return plain
    // The room is kept at the largest size the line can get, so the estimate errs on the long side.
    val room = tallDateRowDp(fastingChars, DATE_SP, fontScale.coerceAtLeast(1f), widthDp)
    val with = tallLayout(widthDp, heightDp - room, fontScale, dateChars, isMakruh)
    if (with.lines < MIN_LINES || (with.dateSp == null && plain.dateSp != null)) return plain
    val fastingSp = with.entrySp * DATE_SP / ENTRY_SP
    // [tallLayout] may answer with its least number of rows even when they are higher than the room, so measure.
    val needed = tallNeededDp(widthDp, fontScale, dateChars, fastingChars, with.copy(fastingSp = fastingSp), isMakruh)
    return if (needed <= heightDp) with.copy(fastingSp = fastingSp) else plain
}

/** The height [layout] takes: the padding, the date and fasting lines it shows, and its rows. */
internal fun tallNeededDp(
    widthDp: Float, fontScale: Float, dateChars: Int, fastingChars: Int, layout: TallLayout, isMakruh: List<Boolean>,
): Float {
    val s = fontScale.coerceAtLeast(1f)
    val rows = isMakruh + List((MAX_LINES - isMakruh.size).coerceAtLeast(0)) { false }
    val date = layout.dateSp?.let { tallDateRowDp(dateChars, it, s, widthDp) } ?: 0f
    val fasting = layout.fastingSp?.let { tallDateRowDp(fastingChars, it, s, widthDp) } ?: 0f
    return PADDING_DP + date + fasting + rowsDp(rows, layout.lines, layout.entrySp, s, widthDp)
}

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
    // Stacked rows (a narrow widget) are taller too, so the same applies to them.
    fun floor(sp: Float) = if (rows.take(MIN_LINES).any { it } || tallStacked(sp, s, widthDp)) 1 else MIN_LINES
    // The one row is the coming one (the second of [isMakruh]), in the one-line form even for the prohibited period.
    val singlePeriod = rows[1]
    fun heightOf(count: Int, sp: Float) =
        if (count == 1) tallEntryRowDp(sp, s, widthDp, singlePeriod) else rowsHeight(count, sp)
    fun stackedAt(count: Int, sp: Float) = tallStacked(sp, s, widthDp, count == 1 && singlePeriod)
    /** The most rows ([floor] to 8) that fit in [room] at [sp]; [floor] even when they do not. */
    fun fitting(room: Float, sp: Float): Int =
        (MAX_LINES downTo floor(sp)).firstOrNull { heightOf(it, sp) <= room } ?: floor(sp)
    if (dateChars > 0) {
        // The largest entry size (date at 14/16 of it) that holds the wrapped date and three lines.
        var entry = ENTRY_SP
        while (entry >= MIN_ENTRY_SP - 0.001f) {
            val date = entry * DATE_SP / ENTRY_SP
            val dateRow = tallDateRowDp(dateChars, date, s, widthDp)
            if (dateRow + rowsHeight(MIN_LINES, entry) <= available) {
                val lines = fitting(available - dateRow, entry)
                return TallLayout(entry, date, lines, stackedAt(lines, entry))
            }
            entry -= SIZE_STEP_SP
        }
    }
    // Without the date line: the largest size that holds three rows, else the smallest.
    var entry = ENTRY_SP
    while (entry > MIN_ENTRY_SP && rowsHeight(MIN_LINES, entry) > available) entry -= SIZE_STEP_SP
    entry = entry.coerceAtLeast(MIN_ENTRY_SP)
    // A very narrow widget at a very large font: even the one stacked row is too high, so the text shrinks further.
    while (entry > SINGLE_FLOOR_SP && stackedAt(1, entry) && heightOf(1, entry) > available) entry -= SIZE_STEP_SP
    val lines = fitting(available, entry)
    return TallLayout(entry, null, lines, stackedAt(lines, entry))
}
