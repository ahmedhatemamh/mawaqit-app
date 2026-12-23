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
    fun theOneComingProhibitedRowIsBudgetedWithItsPeriod() {
        val layout = tallLayout(110f, 136f, 1.75f, dateChars = 0, isMakruh = listOf(false, true))
        assertTrue("$layout", layout.lines == 1 && layout.stacked)
        val needed = 16f + tallEntryRowDp(layout.entrySp, 1.75f, 110f, period = true)
        assertTrue("$layout needs $needed", needed <= 136.01f)
        // The period is longer than a single time, so its row is higher.
        assertTrue(tallEntryRowDp(12f, 1.75f, 110f, period = true) > tallEntryRowDp(12f, 1.75f, 110f))
        // At a usual width the name and the period do not fit side by side before an ordinary row stops fitting.
        assertTrue(tallStacked(16f, 1f, 200f, period = true))
    }

    @Test
    fun stackedRowsAreNeverHigherThanTheWidget() {
        for (width in 110..320 step 10) for (height in 136..600 step 8) for (scale in listOf(1f, 1.3f, 2f)) {
            for (flags in makruhFlags) for (chars in listOf(0, 30)) {
                val w = width.toFloat()
                val layout = tallLayout(w, height.toFloat(), scale, chars, flags)
                if (!layout.stacked && layout.lines > 1) continue
                // The single row is the coming one (the second flag), in the one-line form (visibleEntries).
                val rows = if (layout.lines == 1) {
                    tallEntryRowDp(layout.entrySp, scale, w, flags.getOrElse(1) { false })
                } else {
                    (0 until layout.lines).sumOf {
                        val makruh = flags.getOrElse(it) { false }
                        (if (makruh) tallMakruhRowDp(layout.entrySp, scale, w) else tallEntryRowDp(layout.entrySp, scale, w)).toDouble()
                    }.toFloat()
                }
                val date = layout.dateSp?.let { tallDateRowDp(chars, it, scale, w) } ?: 0f
                assertTrue("$width x $height, $scale, $flags, $layout", 16f + date + rows <= height + 0.01f)
            }
        }
    }
}
