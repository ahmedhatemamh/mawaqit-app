package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeLayoutTest {
    /** Every place in the day the list can start from: the passed moment, then six coming. */
    private val starts = WidgetSlot.entries.indices.map { first ->
        List(LARGE_ENTRIES) { WidgetSlot.entries[(first + it) % WidgetSlot.entries.size] }
    }
    private val texts = LargeTexts(hijriChars = 30, gregorianChars = 24, nextChars = 34, countdownChars = 22)
    private val scales = listOf(1f, 1.3f, 1.5f, 2f, 3f)

    private fun needed(layout: LargeLayout, width: Float, scale: Float, slots: List<WidgetSlot>): Float {
        val room = width - 2 * LARGE_PADDING_DP
        fun height(chars: Int, sp: Float) = hijriTextHeightDp(hijriTextLines(chars, sp, scale, room), sp, scale)
        var total = 2 * LARGE_PADDING_DP + height(texts.nextChars, layout.sp * LARGE_NEXT_SCALE) +
            height(texts.countdownChars, layout.sp)
        if (layout.hijri) total += height(texts.hijriChars, layout.sp * LARGE_DATE_SCALE)
        if (layout.gregorian) total += height(texts.gregorianChars, layout.sp * LARGE_DATE_SCALE)
        if (layout.fasting) total += height(texts.fastingChars, layout.sp * LARGE_DATE_SCALE)
        total += when (layout.mode) {
            LargeMode.SHORT -> 0f
            LargeMode.MEDIUM -> checkNotNull(largeGridDp(slots, layout.sp, scale, width)) { "a grid cell is too narrow" }
            LargeMode.LARGE -> slots.sumOf {
                (if (it == WidgetSlot.MAKRUH) tallMakruhRowDp(layout.sp, scale, width) else tallRowDp(layout.sp, scale)).toDouble()
            }.toFloat()
        }
        return total
    }

    @Test
    fun nothingIsHigherThanTheWidgetAtAnySizeAndFontScale() {
        for (width in 250..420 step 10) for (height in 110..520 step 5) for (scale in scales) for (slots in starts) {
            val layout = largeLayout(width.toFloat(), height.toFloat(), scale, slots, texts)
            val needed = needed(layout, width.toFloat(), scale, slots)
            assertTrue("width $width, height $height, scale $scale, $layout needs $needed", needed <= height + 0.01f)
        }
    }

    @Test
    fun theFastingLineNeverOverflowsAndNeverCostsAnythingElse() {
        val with = texts.copy(fastingChars = 45)
        for (width in 250..420 step 10) for (height in 110..520 step 5) for (scale in scales) for (slots in starts) {
            val plain = largeLayout(width.toFloat(), height.toFloat(), scale, slots, texts)
            val layout = largeLayout(width.toFloat(), height.toFloat(), scale, slots, with)
            assertEquals(plain.mode, layout.mode)
            assertEquals(plain.hijri, layout.hijri)
            assertEquals(plain.gregorian, layout.gregorian)
            if (!layout.fasting) continue
            val room = width - 2 * LARGE_PADDING_DP
            val line = hijriTextLines(45, layout.sp * LARGE_DATE_SCALE, scale, room)
            val needed = needed(layout.copy(fasting = false), width.toFloat(), scale, slots) +
                hijriTextHeightDp(line, layout.sp * LARGE_DATE_SCALE, scale)
            assertTrue("width $width, height $height, scale $scale, $layout needs $needed", needed <= height + 0.01f)
        }
        for (slots in starts) {
            assertTrue(largeLayout(320f, 280f, 1f, slots, with).fasting)
            assertTrue(largeLayout(320f, 450f, 1f, slots, with).fasting)
        }
    }

    @Test
    fun theModesFollowTheSizesOfTheDecisionAtTheNormalFont() {
        for (slots in starts) {
            assertEquals(LargeMode.SHORT, largeLayout(250f, 110f, 1f, slots, texts).mode)
            assertEquals(LargeMode.SHORT, largeLayout(299f, 200f, 1f, slots, texts).mode)
            assertEquals(LargeMode.SHORT, largeLayout(320f, 174f, 1f, slots, texts).mode)
            assertEquals("$slots", LargeMode.MEDIUM, largeLayout(320f, 260f, 1f, slots, texts).mode)
            assertEquals("$slots", LargeMode.LARGE, largeLayout(320f, 450f, 1f, slots, texts).mode)
        }
    }

    @Test
    fun aListRowIsNeverNarrowerThanItsNameAndTime() {
        for (width in 290..420 step 5) for (scale in scales) for (slots in starts) {
            val layout = largeLayout(width.toFloat(), 900f, scale, slots, texts)
            if (layout.mode != LargeMode.LARGE) continue
            assertTrue("width $width, scale $scale, $layout", largeRowsFit(slots, layout.sp, scale, width.toFloat()))
        }
        // At the narrowest list width and a very large font the list gives way, however high the widget is.
        assertTrue(largeLayout(290f, 900f, 3f, starts.first(), texts).mode != LargeMode.LARGE)
    }

    @Test
    fun theSmallestSizeKeepsBothDates() {
        val layout = largeLayout(250f, 110f, 1f, starts.first(), texts)
        assertTrue("$layout", layout.hijri && layout.gregorian && layout.sp >= MIN_ENTRY_SP)
    }

    @Test
    fun atAHugeFontTheDatesGoBeforeTheComingMomentIsCut() {
        val layout = largeLayout(250f, 110f, 3f, starts.first(), texts)
        assertEquals(LargeMode.SHORT, layout.mode)
        assertTrue("$layout", !layout.gregorian)
    }

    @Test
    fun aMissingHijriDateIsNotDrawn() {
        val layout = largeLayout(320f, 260f, 1f, starts.first(), texts.copy(hijriChars = 0))
        assertTrue("$layout", !layout.hijri && layout.gregorian)
    }
}
