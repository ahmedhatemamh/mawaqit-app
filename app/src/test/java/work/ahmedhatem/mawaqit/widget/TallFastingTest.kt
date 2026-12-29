package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TallFastingTest {
    private val scales = listOf(1f, 1.3f, 1.5f, 2f, 3f)

    @Test
    fun noLineLeavesTheWidgetAsItWas() {
        assertEquals(tallLayout(250f, 400f, 1f, 30), tallLayoutWithFasting(250f, 400f, 1f, 30, fastingChars = 0))
    }

    @Test
    fun theLineIsAddedOnlyWithThreeRowsAndTheDateStillThere() {
        for (width in 110..420 step 10) for (height in 110..600 step 10) for (scale in scales) {
            val plain = tallLayout(width.toFloat(), height.toFloat(), scale, 30)
            val layout = tallLayoutWithFasting(width.toFloat(), height.toFloat(), scale, 30, 45)
            if (layout.fastingSp == null) {
                assertEquals(plain, layout)
                continue
            }
            assertTrue("$width x $height at $scale: $layout", layout.lines >= 3)
            assertEquals(plain.dateSp == null, layout.dateSp == null)
            val needed = tallNeededDp(width.toFloat(), scale, 30, 45, layout, emptyList())
            assertTrue("$width x $height at $scale: $layout needs $needed", needed <= height + 0.01f)
        }
    }

    @Test
    fun aShortWidgetWithoutADateDoesNotCutARowForTheLine() {
        assertNull(tallLayoutWithFasting(250f, 110f, 1f, 30, 45).fastingSp)
    }

    @Test
    fun aUsualTallWidgetShowsItAndATinyOneDoesNot() {
        assertTrue(tallLayoutWithFasting(250f, 400f, 1f, 30, 45).fastingSp != null)
        assertNull(tallLayoutWithFasting(250f, 120f, 1f, 30, 45).fastingSp)
    }
}
