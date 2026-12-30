package work.ahmedhatem.mawaqit.widget

import kotlin.math.ceil

/**
 * The text grows with the widget (DEC-158). Each shape is first laid out at the usual sizes, which decides what it shows;
 * then its text is made larger for as long as the very same content still fits, so growing never hides a line.
 */

/** The largest size a grown prayer line may take. */
const val MAX_GROWN_SP = 28f
private const val GROW_STEP_SP = 0.5f
private const val MAX_SMALL_SCALE = 2f
private const val SMALL_SCALE_STEP = 0.1f
/** The smallest share the small look is shrunk to; under it the text could not be read. */
private const val MIN_SMALL_SCALE = 0.6f

private fun grownSp(start: Float, fits: (Float) -> Boolean): Float {
    var sp = start
    while (sp + GROW_STEP_SP <= MAX_GROWN_SP && fits(sp + GROW_STEP_SP)) sp += GROW_STEP_SP
    return sp
}

fun grownTall(
    layout: TallLayout, widthDp: Float, heightDp: Float, fontScale: Float, dateChars: Int, fastingChars: Int,
    isMakruh: List<Boolean>,
): TallLayout {
    // A layout that had to shrink, or shows one line only, has no room to grow into.
    if (layout.entrySp < ENTRY_SP || layout.lines <= 1) return layout
    fun at(sp: Float) = layout.copy(
        entrySp = sp,
        dateSp = layout.dateSp?.let { it * sp / layout.entrySp },
        fastingSp = layout.fastingSp?.let { it * sp / layout.entrySp },
    )
    return at(grownSp(layout.entrySp) { sp ->
        tallStacked(sp, fontScale, widthDp) == layout.stacked &&
            tallNeededDp(widthDp, fontScale, dateChars, fastingChars, at(sp), isMakruh) <= heightDp
    })
}

fun grownLarge(
    layout: LargeLayout, widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>, texts: LargeTexts,
): LargeLayout {
    if (layout.sp < ENTRY_SP) return layout
    return layout.copy(sp = grownSp(layout.sp) { largeFits(layout, it, widthDp, heightDp, fontScale, slots, texts) })
}

fun grownStrip(
    layout: StripLayout, widthDp: Float, heightDp: Float, fontScale: Float, slots: List<WidgetSlot>,
): StripLayout {
    if (layout.sp < ENTRY_SP) return layout
    return layout.copy(sp = grownSp(layout.sp) { stripFits(layout.cells, it, widthDp, heightDp, fontScale, slots) })
}

/**
 * The share by which the small look's text is sized: its three lines (the name, the time and the minutes left, of
 * [nameChars], [timeChars] and [leftChars] characters) grow while each still fits on one line, and shrink when at the
 * usual size they are too high for the widget, counting a line that wraps.
 */
fun smallScale(widthDp: Float, heightDp: Float, fontScale: Float, nameChars: Int, timeChars: Int, leftChars: Int): Float {
    val s = fontScale.coerceAtLeast(1f)
    val room = widthDp - 2 * SMALL_PADDING_DP
    val lines = listOf(nameChars to SMALL_NAME_SP, timeChars to SMALL_TEXT_SP, leftChars to SMALL_TEXT_SP)
    fun neededDp(scale: Float): Float = 2 * SMALL_PADDING_DP + lines.fold(0f) { sum, (chars, sp) ->
        val rows = ceil(chars * sp * CHAR_WIDTH_EM * scale * s / room).coerceAtLeast(1f)
        sum + rows * sp * 1.35f * scale * s
    }
    fun oneLineEach(scale: Float) = lines.all { (chars, sp) -> chars * sp * CHAR_WIDTH_EM * scale * s <= room }
    var scale = 1f
    while (scale - SMALL_SCALE_STEP >= MIN_SMALL_SCALE - 0.001f && neededDp(scale) > heightDp) scale -= SMALL_SCALE_STEP
    while (scale >= 1f && scale + SMALL_SCALE_STEP <= MAX_SMALL_SCALE &&
        oneLineEach(scale + SMALL_SCALE_STEP) && neededDp(scale + SMALL_SCALE_STEP) <= heightDp
    ) scale += SMALL_SCALE_STEP
    return scale
}
