package work.ahmedhatem.mawaqit.alerts.window

import android.app.NotificationManager
import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentBuzzTest {
    @Test
    fun onlyASilentPhoneWithTheChannelOnIsVibratedByTheApp() {
        val on = NotificationManager.IMPORTANCE_HIGH
        assertTrue(SilentBuzz.needed(AudioManager.RINGER_MODE_SILENT, on))
        assertTrue(SilentBuzz.needed(AudioManager.RINGER_MODE_SILENT, NotificationManager.IMPORTANCE_LOW))
        assertFalse(SilentBuzz.needed(AudioManager.RINGER_MODE_VIBRATE, on))
        assertFalse(SilentBuzz.needed(AudioManager.RINGER_MODE_NORMAL, on))
        assertFalse(SilentBuzz.needed(AudioManager.RINGER_MODE_SILENT, NotificationManager.IMPORTANCE_NONE))
    }
}
