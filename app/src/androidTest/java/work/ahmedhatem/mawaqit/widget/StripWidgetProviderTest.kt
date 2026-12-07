package work.ahmedhatem.mawaqit.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StripWidgetProviderTest {
    @Test
    fun theStripWidgetIsOfferedToTheLauncherResizesBothWaysAndAlsoShowsOnTheLockScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = AppWidgetManager.getInstance(context).installedProviders
            .firstOrNull { it.provider.className == StripWidgetReceiver::class.java.name && it.provider.packageName == context.packageName }
        assertNotNull("the strip widget is not registered", provider)
        // Never the periodic update: the list moves on by its own alarm.
        assertEquals(0, provider!!.updatePeriodMillis)
        val both = AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL
        assertEquals(both, provider.resizeMode and both)
        val categories = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        assertEquals(categories, provider.widgetCategory and categories)
    }
}
