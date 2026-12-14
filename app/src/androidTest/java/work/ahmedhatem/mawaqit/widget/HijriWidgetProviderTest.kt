package work.ahmedhatem.mawaqit.widget

import android.appwidget.AppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HijriWidgetProviderTest {
    @Test
    fun theHijriWidgetIsOfferedToTheLauncherWithoutAPeriodicUpdate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val provider = AppWidgetManager.getInstance(context).installedProviders
            .firstOrNull { it.provider.className == HijriWidgetReceiver::class.java.name && it.provider.packageName == context.packageName }
        assertNotNull("the Hijri widget is not registered", provider)
        assertEquals(0, provider!!.updatePeriodMillis)
        // Never shorter than 56 dp: below that the two date lines cannot both fit (decision 137).
        val density = context.resources.displayMetrics.density
        assertTrue(provider.minResizeHeight >= (56 * density).toInt() - 1)
    }
}
