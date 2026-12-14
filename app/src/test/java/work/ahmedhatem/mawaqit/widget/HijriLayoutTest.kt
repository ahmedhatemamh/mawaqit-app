package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriLayoutTest {
    private val official = 20 // "10 جمادى الآخرة 1448"
    private val estimated = 29 // the same with " (تقديري)"
    private val gregorian = 22 // "الإثنين 14 ديسمبر 2026"

    @Test
    fun aWideEnoughWidgetShowsBothDatesAtTheFullSize() {
        val layout = hijriLayout(320f, 70f, 1f, official, gregorian)
        assertEquals(HIJRI_SP, layout.hijriSp!!, 0.001f)
        assertEquals(GREGORIAN_SP, layout.gregorianSp!!, 0.001f)
        assertNull(layout.hijriMaxLines)
    }

    @Test
    fun aLargerFontShrinksBothLinesBeforeAnythingIsDropped() {
        val layout = hijriLayout(320f, 70f, 1.3f, official, gregorian)
        assertTrue("shrunk", layout.hijriSp!! < HIJRI_SP && layout.hijriSp >= MIN_HIJRI_SP)
        assertTrue("gregorian kept", layout.gregorianSp != null && layout.gregorianSp >= MIN_GREGORIAN_SP)
    }

    @Test
    fun theGregorianLineGoesFirstWhenBothCannotFit() {
        val layout = hijriLayout(320f, 56f, 1.3f, official, gregorian)
        assertEquals(null, layout.gregorianSp)
        assertTrue(layout.hijriSp != null)
        assertNull(layout.hijriMaxLines)
    }

    @Test
    fun anUnreadableHijriDateLeavesTheGregorianDateAlone() {
        val layout = hijriLayout(320f, 56f, 1f, hijriChars = 0, gregorianChars = gregorian)
        assertNull(layout.hijriSp)
        assertEquals(GREGORIAN_SP, layout.gregorianSp!!, 0.001f)
    }

    @Test
    fun aNarrowWidgetWrapsTheDateAndNeedsMoreRoom() {
        // 110 dp leaves 94 dp: the estimated date needs three lines at the smallest size, so it is limited, not clipped.
        assertEquals(3, hijriTextLines(estimated, MIN_HIJRI_SP, 1f, 94f))
        val layout = hijriLayout(110f, 56f, 1f, estimated, gregorian)
        assertEquals(null, layout.gregorianSp)
        assertEquals(MIN_HIJRI_SP, layout.hijriSp!!, 0.001f)
        assertEquals(2, layout.hijriMaxLines)
    }

    @Test
    fun nothingOverflowsFromTheMinimumResizeSizeUp() {
        for (hijriChars in listOf(0, official, estimated)) {
            var width = 110f
            while (width <= 400f) {
                var height = 56f
                while (height <= 200f) {
                    var scale = 1f
                    while (scale <= 2f) {
                        val layout = hijriLayout(width, height, scale, hijriChars, gregorian)
                        val room = width - 16f
                        var needed = 0f
                        layout.hijriSp?.let { sp ->
                            val lines = minOf(hijriTextLines(hijriChars, sp, scale, room), layout.hijriMaxLines ?: Int.MAX_VALUE)
                            needed += hijriTextHeightDp(lines, sp, scale)
                        }
                        layout.gregorianSp?.let { sp ->
                            val lines = minOf(hijriTextLines(gregorian, sp, scale, room), layout.gregorianMaxLines ?: Int.MAX_VALUE)
                            needed += hijriTextHeightDp(lines, sp, scale)
                        }
                        val label = "width $width height $height scale $scale chars $hijriChars"
                        assertTrue("$label needs $needed", needed <= height - 16f + 0.01f)
                        assertTrue("$label shows something", layout.hijriSp != null || layout.gregorianSp != null)
                        if (width >= 280f && scale <= 1.3f) assertNull("$label is limited", layout.hijriMaxLines)
                        scale += 0.1f
                    }
                    height += 4f
                }
                width += 10f
            }
        }
    }

    private fun hijriTextLines(chars: Int, sp: Float, scale: Float, room: Float) = work.ahmedhatem.mawaqit.widget.hijriTextLines(chars, sp, scale, room)
}
