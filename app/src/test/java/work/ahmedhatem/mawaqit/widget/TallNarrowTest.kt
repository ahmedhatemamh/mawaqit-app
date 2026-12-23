package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Decision 144: a narrow tall widget puts the time under the name. */
class TallNarrowTest {
    private val makruhFlags = listOf(
        emptyList(),
        listOf(true),
        listOf(false, true),
        listOf(false, false, true),
    )

    @Test
    fun rowsAreSideBySideAtTheUsualWidthAndStackedWhenNarrow() {
        assertFalse(tallLayout(300f, 300f, 1f, dateChars = 0).stacked)
        assertTrue(tallLayout(110f, 300f, 1f, dateChars = 0).stacked)
        assertTrue(tallLayout(300f, 300f, 2f, dateChars = 0).stacked)
    }

    @Test
    fun stackedRowsAreNeverHigherThanTheWidget() {
        for (width in 110..320 step 10) for (height in 136..600 step 8) for (scale in listOf(1f, 1.3f, 2f)) {
            for (flags in makruhFlags) for (chars in listOf(0, 30)) {
                val w = width.toFloat()
                val layout = tallLayout(w, height.toFloat(), scale, chars, flags)
                if (!layout.stacked) continue
                val rows = (0 until layout.lines).sumOf {
                    // The single row is the coming one in the ordinary form, whatever its kind (visibleEntries).
                    val makruh = layout.lines > 1 && flags.getOrElse(it) { false }
                    (if (makruh) tallMakruhRowDp(layout.entrySp, scale, w) else tallEntryRowDp(layout.entrySp, scale, w)).toDouble()
                }.toFloat()
                val date = layout.dateSp?.let { tallDateRowDp(chars, it, scale, w) } ?: 0f
                assertTrue("$width x $height, $scale, $flags, $layout", 16f + date + rows <= height + 0.01f)
            }
        }
    }
}
