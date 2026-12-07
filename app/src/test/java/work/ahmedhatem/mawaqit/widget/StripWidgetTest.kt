package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StripWidgetTest {
    @Test
    fun theCellsThatFitStayBetweenThreeAndSeven() {
        // Normal: too narrow or empty gives the floor of 3; very wide gives the previous moment plus the six that follow.
        assertEquals(3, cellsThatFit(0f))
        assertEquals(3, cellsThatFit(110f))
        assertEquals(7, cellsThatFit(1000f))
        assertTrue(cellsThatFit(250f) in 3..7)
    }

    @Test
    fun theCellCountChangesExactlyAtTheWidthOfTheCell() {
        // 16 dp of padding plus n cells of 64 dp.
        assertEquals(4, cellsThatFit(16f + 4 * 64f))
        assertEquals(3, cellsThatFit(16f + 4 * 64f - 1f))
        assertEquals(5, cellsThatFit(16f + 5 * 64f))
    }

    @Test
    fun aLargerFontMakesCellsWiderSoFewerFitAndTheFloorStays() {
        val width = 16f + 6 * 64f
        assertEquals(6, cellsThatFit(width, fontScale = 1f))
        assertEquals(3, cellsThatFit(width, fontScale = 2f))
        assertEquals(3, cellsThatFit(100f, fontScale = 2f))
        // A scale below 1 is not trusted to shrink a cell.
        assertEquals(cellsThatFit(400f, 1f), cellsThatFit(400f, 0.5f))
    }
}
