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
    fun thePrayerWidgetIsOfferedToTheLauncherAndResizesDownToTheSmallLook() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = AppWidgetManager.getInstance(context).installedProviders
            .firstOrNull { it.provider.className == LargeWidgetReceiver::class.java.name && it.provider.packageName == context.packageName }
        assertNotNull("the prayer widget is not registered", provider)
        // Never the periodic update: the widget is redrawn by its own alarm.
        assertEquals(0, provider!!.updatePeriodMillis)
        val both = AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL
        assertEquals(both, provider.resizeMode and both)
        // Small enough to be the countdown alone (DEC-157).
        val smallPx = 70f * context.resources.displayMetrics.density
        assertTrue("the widget cannot be made small", provider.minResizeHeight <= smallPx + 1f && provider.minResizeWidth <= smallPx + 1f)
        // The former separate prayer widgets are gone.
        val receivers = AppWidgetManager.getInstance(context).installedProviders
            .filter { it.provider.packageName == context.packageName }.map { it.provider.className }.toSet()
        assertEquals(setOf(LargeWidgetReceiver::class.java.name, HijriWidgetReceiver::class.java.name), receivers)
    }
}
