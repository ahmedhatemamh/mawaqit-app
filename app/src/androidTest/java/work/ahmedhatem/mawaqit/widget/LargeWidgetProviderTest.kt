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
class LargeWidgetProviderTest {
    @Test
    fun theLargeWidgetIsOfferedToTheLauncherAndResizesBothWays() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = AppWidgetManager.getInstance(context).installedProviders
            .firstOrNull { it.provider.className == LargeWidgetReceiver::class.java.name && it.provider.packageName == context.packageName }
        assertNotNull("the large widget is not registered", provider)
        // Never the periodic update: the widget is redrawn by its own alarm.
        assertEquals(0, provider!!.updatePeriodMillis)
        val both = AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL
        assertEquals(both, provider.resizeMode and both)
        // Never shorter than 250x110 dp (110 dp at the normal font size), so nothing is cut off.
        val minHeightPx = 110f * context.resources.displayMetrics.density
        assertTrue("the minimum resize height is too small", provider.minResizeHeight >= minHeightPx - 1f)
    }
}
