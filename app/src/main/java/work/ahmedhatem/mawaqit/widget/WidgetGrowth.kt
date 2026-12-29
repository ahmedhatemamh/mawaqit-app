package work.ahmedhatem.mawaqit.widget

/**
 * The text grows with the widget (DEC-158). Each shape is first laid out at the usual sizes, which decides what it shows;
 * then its text is made larger for as long as the very same content still fits, so growing never hides a line.
 */

/** The largest size a grown prayer line may take. */
const val MAX_GROWN_SP = 28f
private const val GROW_STEP_SP = 0.5f
private const val MAX_SMALL_SCALE = 2f
private const val SMALL_SCALE_STEP = 0.1f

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
 * The share by which the small look's text is enlarged: its three lines (the name, the time and the minutes left, of
 * [nameChars], [timeChars] and [leftChars] characters) must still fit the width and the height.
 */
fun smallScale(widthDp: Float, heightDp: Float, fontScale: Float, nameChars: Int, timeChars: Int, leftChars: Int): Float {
    val s = fontScale.coerceAtLeast(1f)
    fun fits(scale: Float): Boolean {
        val room = widthDp - 2 * SMALL_PADDING_DP
        val widest = maxOf(nameChars * SMALL_NAME_SP, timeChars * SMALL_TEXT_SP, leftChars * SMALL_TEXT_SP)
        val height = (SMALL_NAME_SP + 2 * SMALL_TEXT_SP) * 1.35f * scale * s + 2 * SMALL_PADDING_DP
        return widest * CHAR_WIDTH_EM * scale * s <= room && height <= heightDp
    }
    var scale = 1f
    while (scale + SMALL_SCALE_STEP <= MAX_SMALL_SCALE && fits(scale + SMALL_SCALE_STEP)) scale += SMALL_SCALE_STEP
    return scale
}
