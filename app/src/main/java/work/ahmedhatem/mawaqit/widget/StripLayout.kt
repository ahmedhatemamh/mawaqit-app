package work.ahmedhatem.mawaqit.widget

/**
 * How the strip widget (W2, decision 70) is sized: as many moments side by side as the width holds, three at least, each
 * with its name above its time. The text is the largest (up to [ENTRY_SP]) that holds three cells in the width and height;
 * nothing is ever cut off, so at very large system fonts fewer cells are shown, and in the last resort the one coming
 * moment with smaller text.
 */
data class StripLayout(val sp: Float, val cells: Int)

/** The short name of the prohibited period in a cell; its start and end times are stacked under it. */
const val STRIP_MAKRUH_NAME = "النهي"

private const val STRIP_MIN_CELLS = 3
private const val STRIP_MAX_CELLS = 1 + WidgetModel.FOLLOWING
/** How far the one coming moment's text may shrink in the last resort: below any size a real screen and font scale need. */
private const val STRIP_FLOOR_SP = 1f
private const val STRIP_SIZE_STEP_SP = 0.25f
/** Widget padding on each side, and each cell's padding on each side. */
internal const val STRIP_PADDING_DP = 4f
internal const val STRIP_CELL_PADDING_DP = 2f
/** A time such as "12:05 ص". */
private const val TIME_CHARS = 7

/**
 * The lines [text] takes at [sp] in [roomDp], wrapping between words, or null when one word alone is wider than the room
 * (it would be broken or cut).
 */
internal fun stripTextLines(text: String, sp: Float, fontScale: Float, roomDp: Float): Int? {
    val charDp = CHAR_WIDTH_EM * sp * fontScale
    var lines = 1
    var used = 0f
    for (word in text.split(' ')) {
        val width = word.length * charDp
        if (width > roomDp) return null
        val next = if (used == 0f) width else used + charDp + width
        if (next > roomDp) {
            lines++
            used = width
        } else used = next
    }
    return lines
}

private fun fits(slots: List<WidgetSlot>, sp: Float, fontScale: Float, widthDp: Float, heightDp: Float): Boolean {
    val room = (widthDp - 2 * STRIP_PADDING_DP) / slots.size - 2 * STRIP_CELL_PADDING_DP
    if (TIME_CHARS * CHAR_WIDTH_EM * sp * fontScale > room) return false
    var lines = 0
    for (slot in slots) {
        val makruh = slot == WidgetSlot.MAKRUH
        val name = stripTextLines(if (makruh) STRIP_MAKRUH_NAME else slot.arabicName, sp, fontScale, room) ?: return false
        lines = maxOf(lines, name + if (makruh) 2 else 1)
    }
    return 2 * STRIP_PADDING_DP + 2 * STRIP_CELL_PADDING_DP + lines * 1.25f * sp * fontScale <= heightDp
}

/** Whether [cells] cells of a strip hold their text at [sp] (see [stripLayout]). */
internal fun stripFits(cells: Int, sp: Float, widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>) =
    fits(if (cells == 1) slots.drop(1).take(1) else slots.take(cells), sp, fontScale.coerceAtLeast(1f), widthDp, heightDp)

/**
 * The text size and number of cells for a strip [widthDp] wide and [heightDp] high at the user's [fontScale].
 * [slots] are the passed moment then the coming ones, in order.
 */
fun stripLayout(widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>): StripLayout {
    val s = fontScale.coerceAtLeast(1f)
    // One cell is the coming moment, as in the tall widget's one line.
    fun shown(count: Int) = if (count == 1) slots.drop(1).take(1) else slots.take(count)
    fun largest(count: Int, floor: Float): Float? {
        var sp = ENTRY_SP
        while (sp >= floor - 0.001f) {
            if (fits(shown(count), sp, s, widthDp, heightDp)) return sp
            sp -= STRIP_SIZE_STEP_SP
        }
        return null
    }
    for (count in STRIP_MIN_CELLS downTo 1) {
        val sp = largest(count, MIN_ENTRY_SP) ?: continue
        if (count < STRIP_MIN_CELLS) return StripLayout(sp, count)
        val most = (STRIP_MAX_CELLS downTo STRIP_MIN_CELLS).first { fits(shown(it), sp, s, widthDp, heightDp) }
        return StripLayout(sp, most)
    }
    return StripLayout(largest(1, STRIP_FLOOR_SP) ?: STRIP_FLOOR_SP, 1)
}

/**
 * [entries] in the order they are added to the row so that they read from right to left: the launcher lays a row out in
 * its own direction, so in a left-to-right one they are added last first.
 */
fun <T> stripOrder(entries: List<T>, rightToLeft: Boolean): List<T> = if (rightToLeft) entries else entries.reversed()
