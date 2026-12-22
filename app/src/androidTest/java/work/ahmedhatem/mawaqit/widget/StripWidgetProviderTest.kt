package work.ahmedhatem.mawaqit.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StripWidgetProviderTest {
    @Test
    fun theStripWidgetIsOfferedToTheLauncherAndResizesBothWays() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = AppWidgetManager.getInstance(context).installedProviders
            .firstOrNull { it.provider.className == StripWidgetReceiver::class.java.name && it.provider.packageName == context.packageName }
        assertNotNull("the strip widget is not registered", provider)
        // Never the periodic update: the cells move on by its own alarm.
        assertEquals(0, provider!!.updatePeriodMillis)
        val both = AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL
        assertEquals(both, provider.resizeMode and both)
        // Never shorter than two lines (70 dp at the normal font size), so nothing is cut off.
        val minHeightPx = 70f * context.resources.displayMetrics.density
        assertTrue("the minimum resize height is too small", provider.minResizeHeight >= minHeightPx - 1f)
    }
}
