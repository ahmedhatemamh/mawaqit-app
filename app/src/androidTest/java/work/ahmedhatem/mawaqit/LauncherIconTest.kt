package work.ahmedhatem.mawaqit

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherIconTest {
    @Test
    fun theAppShowsItsOwnAdaptiveIcon() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertNotEquals(0, context.applicationInfo.icon)
        assertTrue(context.packageManager.getApplicationIcon(context.packageName) is AdaptiveIconDrawable)
    }
}
