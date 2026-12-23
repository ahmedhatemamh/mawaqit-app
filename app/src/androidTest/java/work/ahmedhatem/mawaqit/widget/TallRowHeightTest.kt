package work.ahmedhatem.mawaqit.widget

import android.text.StaticLayout
import android.text.TextPaint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Measures the stacked row with the device's own text layout, independently of the estimate that budgets it. */
@RunWith(AndroidJUnit4::class)
class TallRowHeightTest {
    private val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density

    /** The name over the time, each wrapped to the row's width, plus the row's vertical padding (EntryLine). */
    private fun measuredRowDp(entry: WidgetEntry, sp: Float, scale: Float, widthDp: Float): Float {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = sp * scale * density
            isFakeBoldText = true
        }
        // The widget's own padding (8 dp) and the row's (8 dp) on both sides.
        val widthPx = ((widthDp - 32f) * density).toInt()
        val textPx = listOf(entry.slot.arabicName, entry.timeText()).sumOf {
            StaticLayout.Builder.obtain(it, 0, it.length, paint, widthPx).build().height
        }
        return textPx / density + 8f
    }

    @Test
    fun theSingleStackedRowIsNotHigherThanItsBudget() {
        val date = LocalDate.of(2026, 6, 1)
        val prayer = WidgetEntry(WidgetSlot.MAGHRIB, date, 12 * 60 + 58)
        val makruh = WidgetEntry(WidgetSlot.MAKRUH, date, 12 * 60 + 5, untilMinute = 12 * 60 + 25)
        val tooHigh = mutableListOf<String>()
        for (width in listOf(110f, 130f, 160f)) {
            for (scale in listOf(1f, 1.3f, 1.75f, 2f)) {
                for (sp in listOf(8f, 12f, 16f)) {
                    for (entry in listOf(prayer, makruh)) {
                        val period = entry === makruh
                        if (!tallStacked(sp, scale, width, period)) continue
                        val budget = tallEntryRowDp(sp, scale, width, period)
                        val measured = measuredRowDp(entry, sp, scale, width)
                        if (measured > budget + 0.5f) tooHigh += "${entry.slot} $width x$scale ${sp}sp: $measured > $budget"
                    }
                }
            }
        }
        assertTrue(tooHigh.joinToString("; "), tooHigh.isEmpty())
    }
}
