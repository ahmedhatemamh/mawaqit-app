package work.ahmedhatem.mawaqit.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGrowthTest {
    private val slots = listOf(
        WidgetSlot.ASR, WidgetSlot.MAGHRIB, WidgetSlot.ISHA, WidgetSlot.FAJR, WidgetSlot.MAKRUH, WidgetSlot.DUHA,
        WidgetSlot.DHUHR,
    )
    private val makruh = slots.map { it == WidgetSlot.MAKRUH }
    private val texts = LargeTexts(hijriChars = 24, gregorianChars = 22, nextChars = 14, countdownChars = 14)

    @Test fun aRoomyLargeWidgetGetsBiggerTextAndKeepsWhatItShows() {
        val fitted = largeLayout(400f, 700f, 1f, slots, texts)
        val grown = grownLarge(fitted, 400f, 700f, 1f, slots, texts)
        assertTrue("the text did not grow: ${grown.sp}", grown.sp > fitted.sp)
        assertTrue(grown.sp <= MAX_GROWN_SP)
        assertEquals(fitted.copy(sp = grown.sp), grown)
        assertTrue(largeFits(grown, grown.sp, 400f, 700f, 1f, slots, texts))
    }

    @Test fun aLargeWidgetThatHadToShrinkIsLeftAlone() {
        val fitted = largeLayout(250f, 110f, 2f, slots, texts)
        assertTrue(fitted.sp < ENTRY_SP)
        assertEquals(fitted, grownLarge(fitted, 250f, 110f, 2f, slots, texts))
    }

    @Test fun aRoomyListGrowsWithoutLosingARow() {
        val fitted = tallLayout(240f, 700f, 1f, 24, makruh)
        val grown = grownTall(fitted, 240f, 700f, 1f, 24, 0, makruh)
        assertTrue("the text did not grow: ${grown.entrySp}", grown.entrySp > fitted.entrySp)
        assertEquals(fitted.lines, grown.lines)
        assertEquals(fitted.stacked, grown.stacked)
        assertTrue(tallNeededDp(240f, 1f, 24, 0, grown, makruh) <= 700f)
    }

    @Test fun aRoomyStripGrowsWithTheSameCells() {
        val fitted = stripLayout(400f, 160f, 1f, slots)
        val grown = grownStrip(fitted, 400f, 160f, 1f, slots)
        assertEquals(fitted.cells, grown.cells)
        assertTrue(grown.sp >= fitted.sp)
        assertTrue(stripFits(grown.cells, grown.sp, 400f, 160f, 1f, slots))
    }

    @Test fun theSmallLookShrinksWhenItIsTooHighForTheWidget() {
        val atSmallest = smallScale(70f, 70f, 1f, 6, 7, 14)
        assertTrue("did not shrink: $atSmallest", atSmallest < 1f)
        val largeFont = smallScale(70f, 70f, 2f, 6, 7, 14)
        assertEquals(0.6f, largeFont, 0.001f)
    }

    @Test fun theSmallLookGrowsWithItsRoom() {
        assertTrue(smallScale(220f, 140f, 1f, 6, 7, 14) > 1.3f)
        assertTrue(smallScale(2000f, 2000f, 1f, 6, 7, 14) <= 2.001f)
    }
}
