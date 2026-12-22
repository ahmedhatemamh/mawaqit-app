package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StripLayoutTest {
    /** Every place in the day the list can start from: the passed moment, then the seven that follow. */
    private val starts = WidgetSlot.entries.indices.map { first ->
        List(1 + WidgetModel.FOLLOWING) { WidgetSlot.entries[(first + it) % WidgetSlot.entries.size] }
    }
    private val scales = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f, 2.5f, 3f)

    private fun shown(slots: List<WidgetSlot>, cells: Int) = if (cells == 1) slots.drop(1).take(1) else slots.take(cells)

    @Test
    fun nothingIsWiderOrHigherThanItsRoomAtAnySizeAndFontScale() {
        for (width in 180..720 step 10) for (height in 70..250 step 5) for (scale in scales) for (slots in starts) {
            val layout = stripLayout(width.toFloat(), height.toFloat(), scale, slots)
            val s = scale.coerceAtLeast(1f)
            val room = (width - 2 * STRIP_PADDING_DP) / layout.cells - 2 * STRIP_CELL_PADDING_DP
            val at = "width $width, height $height, scale $scale, $slots, $layout"
            val lines = shown(slots, layout.cells).maxOf { slot ->
                val makruh = slot == WidgetSlot.MAKRUH
                val name = stripTextLines(if (makruh) STRIP_MAKRUH_NAME else slot.arabicName, layout.sp, s, room)
                checkNotNull(name) { "a word is cut: $at" } + if (makruh) 2 else 1
            }
            assertTrue("a time is cut: $at", 7 * CHAR_WIDTH_EM * layout.sp * s <= room)
            val needed = 2 * STRIP_PADDING_DP + 2 * STRIP_CELL_PADDING_DP + lines * 1.25f * layout.sp * s
            assertTrue("too high: $at", needed <= height)
        }
    }

    @Test
    fun threeCellsAtLeastAtTheNormalFontSize() {
        for (width in 180..720 step 10) for (slots in starts) {
            val layout = stripLayout(width.toFloat(), 70f, 1f, slots)
            assertTrue("width $width, $slots, $layout", layout.cells >= 3 && layout.sp >= MIN_ENTRY_SP)
        }
    }

    @Test
    fun aWiderStripShowsMoreCellsUpToTheWholeList() {
        val slots = starts.first()
        assertEquals(3, stripLayout(180f, 80f, 1f, slots).cells)
        assertTrue(stripLayout(360f, 80f, 1f, slots).cells > 3)
        assertEquals(1 + WidgetModel.FOLLOWING, stripLayout(900f, 80f, 1f, slots).cells)
    }

    @Test
    fun theSmallestSizeAtTheLargestFontStillShowsTheComingMoment() {
        for (slots in starts) assertTrue(stripLayout(180f, 70f, 2f, slots).cells >= 1)
        // Smaller than the launcher allows: the last resort does not fail.
        assertEquals(1, stripLayout(40f, 30f, 2f, starts.first()).cells)
    }

    @Test
    fun theProhibitedPeriodComingAtAHugeFontScaleIsNotCut() {
        val slots = starts.first { it[1] == WidgetSlot.MAKRUH }
        for (scale in listOf(2.3f, 2.5f, 3f, 4f)) {
            val layout = stripLayout(180f, 70f, scale, slots)
            assertEquals(1, layout.cells)
            val needed = 2 * STRIP_PADDING_DP + 2 * STRIP_CELL_PADDING_DP + 3 * 1.25f * layout.sp * scale
            assertTrue("scale $scale, $layout", needed <= 70f)
        }
    }

    @Test
    fun aWordWiderThanTheCellIsRefused() {
        assertNull(stripTextLines("والضحى", 16f, 1f, 20f))
        assertEquals(2, stripTextLines("الصبح والضحى", 16f, 1f, 60f))
        assertEquals(1, stripTextLines("الصبح والضحى", 12f, 1f, 90f))
    }

    @Test
    fun theOrderReadsFromRightToLeftInEitherDirection() {
        assertEquals(listOf(1, 2, 3), stripOrder(listOf(1, 2, 3), rightToLeft = true))
        assertEquals(listOf(3, 2, 1), stripOrder(listOf(1, 2, 3), rightToLeft = false))
    }
}
