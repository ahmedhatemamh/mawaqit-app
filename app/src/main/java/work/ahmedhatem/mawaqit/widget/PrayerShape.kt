package work.ahmedhatem.mawaqit.widget

/**
 * What the one prayer widget draws at its current size (DEC-157): it takes the look that was a widget of its own before.
 * [countsMinutes] says whether that look shows the minutes left, so it has to be drawn again every minute.
 */
enum class PrayerShape(val countsMinutes: Boolean) {
    /** The coming moment and the minutes left. */
    SMALL(true),

    /** The moments side by side. */
    STRIP(false),

    /** The date and the moments as a narrow list. */
    TALL(false),

    /** The dates, the coming moment with its countdown, and the day's moments when there is room. */
    LARGE(true),
}

private const val LARGE_SHAPE_MIN_WIDTH_DP = 250f
private const val LARGE_SHAPE_MIN_HEIGHT_DP = 110f
/** The date line and three rows at the normal font size. */
private const val TALL_SHAPE_MIN_HEIGHT_DP = 136f
private const val TALL_SHAPE_MIN_WIDTH_DP = 110f
/** Three moments side by side. */
private const val STRIP_SHAPE_MIN_WIDTH_DP = 180f

/** The shape for a widget [widthDp] wide and [heightDp] high; each shape then shrinks its own text to fit. */
fun prayerShape(widthDp: Float, heightDp: Float): PrayerShape = when {
    widthDp >= LARGE_SHAPE_MIN_WIDTH_DP && heightDp >= LARGE_SHAPE_MIN_HEIGHT_DP -> PrayerShape.LARGE
    heightDp >= TALL_SHAPE_MIN_HEIGHT_DP && widthDp >= TALL_SHAPE_MIN_WIDTH_DP -> PrayerShape.TALL
    widthDp >= STRIP_SHAPE_MIN_WIDTH_DP -> PrayerShape.STRIP
    else -> PrayerShape.SMALL
}
