package work.ahmedhatem.mawaqit.widget

/**
 * What the large widget (W3, decision 136) draws: [SHORT] is the dates and the coming moment with its countdown,
 * [MEDIUM] adds the seven moments in a grid, [LARGE] adds them as a list.
 */
enum class LargeMode { SHORT, MEDIUM, LARGE }

/** [hijri] and [gregorian] say whether each date line is drawn. */
data class LargeLayout(
    val mode: LargeMode, val sp: Float, val hijri: Boolean, val gregorian: Boolean, val fasting: Boolean = false,
)

/** The lengths of the texts the large widget draws; 0 for a date that is not there. */
data class LargeTexts(
    val hijriChars: Int, val gregorianChars: Int, val nextChars: Int, val countdownChars: Int, val fastingChars: Int = 0,
)

/** The sizes from which the grid and the list are shown (decision 136). */
const val MEDIUM_MIN_HEIGHT_DP = 175f
const val MEDIUM_MIN_WIDTH_DP = 300f
const val LARGE_MIN_HEIGHT_DP = 310f
const val LARGE_MIN_WIDTH_DP = 290f

const val LARGE_GRID_COLUMNS = 4
/** The moments in the grid and the list: the passed one and six coming, so every row of the day appears once. */
const val LARGE_ENTRIES = 7
/** The coming moment is drawn bigger than the rest, by this share. */
const val LARGE_NEXT_SCALE = 1.25f
/** The date lines are a little smaller than the rest. */
const val LARGE_DATE_SCALE = 0.875f
internal const val LARGE_PADDING_DP = 8f
/** The padding above and below, inside the card of the coming moment. */
internal const val LARGE_CARD_PADDING_DP = 4f
private const val LARGE_FLOOR_SP = 1f
private const val LARGE_SIZE_STEP_SP = 0.25f
private const val LINE_EM = 1.25f

private fun blockDp(texts: LargeTexts, sp: Float, scale: Float, widthDp: Float, hijri: Boolean, gregorian: Boolean): Float {
    val room = widthDp - 2 * LARGE_PADDING_DP
    fun height(chars: Int, size: Float) =
        if (chars == 0) 0f else hijriTextHeightDp(hijriTextLines(chars, size, scale, room), size, scale)
    var total = height(texts.nextChars, sp * LARGE_NEXT_SCALE) + height(texts.countdownChars, sp) +
        2 * LARGE_CARD_PADDING_DP
    if (hijri) total += height(texts.hijriChars, sp * LARGE_DATE_SCALE)
    if (gregorian) total += height(texts.gregorianChars, sp * LARGE_DATE_SCALE)
    total += height(texts.fastingChars, sp * LARGE_DATE_SCALE)
    return total
}

/** The height of the grid, or null when a word or a time would be wider than its cell. */
internal fun largeGridDp(slots: List<WidgetSlot>, sp: Float, fontScale: Float, widthDp: Float): Float? {
    val room = (widthDp - 2 * LARGE_PADDING_DP) / LARGE_GRID_COLUMNS - 2 * STRIP_CELL_PADDING_DP
    if (7 * CHAR_WIDTH_EM * sp * fontScale > room) return null
    var total = 0f
    for (row in slots.chunked(LARGE_GRID_COLUMNS)) {
        var lines = 0
        for (slot in row) {
            val makruh = slot == WidgetSlot.MAKRUH
            val name = stripTextLines(if (makruh) STRIP_MAKRUH_NAME else slot.arabicName, sp, fontScale, room) ?: return null
            lines = maxOf(lines, name + if (makruh) 2 else 1)
        }
        total += 2 * STRIP_CELL_PADDING_DP + lines * LINE_EM * sp * fontScale
    }
    return total
}

/** The longest single time, such as "12:05 ص". */
private const val TIME_CHARS = 7
/** The padding of a list row on each side, inside the widget's own. */
private const val ROW_SIDE_PADDING_DP = 8f

/**
 * Whether every ordinary row's name and time fit side by side: [tallRowDp] counts one line, so a row that wrapped would
 * push the lowest ones off. The prohibited-time row is stacked and counts its own lines ([tallMakruhRowDp]).
 */
internal fun largeRowsFit(slots: List<WidgetSlot>, sp: Float, fontScale: Float, widthDp: Float): Boolean {
    val room = widthDp - 2 * LARGE_PADDING_DP - 2 * ROW_SIDE_PADDING_DP
    return slots.all {
        it == WidgetSlot.MAKRUH || (it.arabicName.length + 1 + TIME_CHARS) * CHAR_WIDTH_EM * sp * fontScale <= room
    }
}

private fun listDp(slots: List<WidgetSlot>, sp: Float, fontScale: Float, widthDp: Float): Float =
    slots.sumOf {
        (if (it == WidgetSlot.MAKRUH) tallMakruhRowDp(sp, fontScale, widthDp) else tallRowDp(sp, fontScale)).toDouble()
    }.toFloat()

/** Whether what [layout] shows still fits with its text at [sp], the coming moment staying on one line. */
internal fun largeFits(
    layout: LargeLayout, sp: Float, widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>,
    texts: LargeTexts,
): Boolean {
    val s = fontScale.coerceAtLeast(1f)
    if (texts.nextChars * CHAR_WIDTH_EM * sp * LARGE_NEXT_SCALE * s > widthDp - 2 * LARGE_PADDING_DP) return false
    val shown = if (layout.fasting) texts else texts.copy(fastingChars = 0)
    val block = blockDp(shown, sp, s, widthDp, layout.hijri, layout.gregorian)
    val available = heightDp - 2 * LARGE_PADDING_DP
    return when (layout.mode) {
        LargeMode.SHORT -> block <= available
        LargeMode.MEDIUM -> largeGridDp(slots, sp, s, widthDp)?.let { block + it <= available } ?: false
        LargeMode.LARGE -> largeRowsFit(slots, sp, s, widthDp) && block + listDp(slots, sp, s, widthDp) <= available
    }
}

/**
 * The layout for a widget [widthDp] by [heightDp] at the user's [fontScale]; [slots] are the [LARGE_ENTRIES] moments of
 * the grid and the list, the passed one first. The richest mode the size allows is taken, with the largest text that
 * holds it; when even [MIN_ENTRY_SP] does not, the mode below is taken. In the short mode the Gregorian line goes first,
 * then the Hijri line, and only then does the text of the coming moment shrink further: nothing is ever cut off.
 */
fun largeLayout(widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>, texts: LargeTexts): LargeLayout {
    val plain = fitLarge(widthDp, heightDp, fontScale, slots, texts.copy(fastingChars = 0))
    if (texts.fastingChars == 0) return plain
    // The fasting line is added only when it costs neither the mode, nor a date, nor readable text.
    val with = fitLarge(widthDp, heightDp, fontScale, slots, texts)
    val keeps = with.mode == plain.mode && with.hijri == plain.hijri && with.gregorian == plain.gregorian &&
        with.sp >= MIN_ENTRY_SP
    return if (keeps) with.copy(fasting = true) else plain
}

private fun fitLarge(widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>, texts: LargeTexts): LargeLayout {
    val s = fontScale.coerceAtLeast(1f)
    val available = heightDp - 2 * LARGE_PADDING_DP
    val hijri = texts.hijriChars > 0
    val gregorian = texts.gregorianChars > 0
    fun largest(floor: Float, fits: (Float) -> Boolean): Float? {
        var sp = ENTRY_SP
        while (sp >= floor - 0.001f) {
            if (fits(sp)) return sp
            sp -= LARGE_SIZE_STEP_SP
        }
        return null
    }
    if (heightDp >= LARGE_MIN_HEIGHT_DP && widthDp >= LARGE_MIN_WIDTH_DP) {
        largest(MIN_ENTRY_SP) {
            largeRowsFit(slots, it, s, widthDp) &&
                blockDp(texts, it, s, widthDp, hijri, gregorian) + listDp(slots, it, s, widthDp) <= available
        }?.let { return LargeLayout(LargeMode.LARGE, it, hijri, gregorian) }
    }
    if (heightDp >= MEDIUM_MIN_HEIGHT_DP && widthDp >= MEDIUM_MIN_WIDTH_DP) {
        largest(MIN_ENTRY_SP) { sp ->
            val grid = largeGridDp(slots, sp, s, widthDp)
            grid != null && blockDp(texts, sp, s, widthDp, hijri, gregorian) + grid <= available
        }?.let { return LargeLayout(LargeMode.MEDIUM, it, hijri, gregorian) }
    }
    for ((h, g) in listOf(hijri to gregorian, hijri to false, false to false)) {
        largest(MIN_ENTRY_SP) { blockDp(texts, it, s, widthDp, h, g) <= available }
            ?.let { return LargeLayout(LargeMode.SHORT, it, h, g) }
    }
    val sp = largest(LARGE_FLOOR_SP) { blockDp(texts, it, s, widthDp, false, false) <= available } ?: LARGE_FLOOR_SP
    return LargeLayout(LargeMode.SHORT, sp, false, false)
}
