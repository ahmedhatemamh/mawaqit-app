package work.ahmedhatem.mawaqit.widget

import android.appwidget.AppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    }
}
