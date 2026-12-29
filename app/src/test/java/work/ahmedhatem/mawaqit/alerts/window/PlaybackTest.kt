package work.ahmedhatem.mawaqit.alerts.window

import android.app.NotificationManager
import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings

class PlaybackTest {
    private fun plan(
        side: AlertSide = AlertSide.AFTER,
        sound: String? = "content://sound",
        channelOn: Boolean = true,
        ringer: Int = AudioManager.RINGER_MODE_NORMAL,
        filter: Int = NotificationManager.INTERRUPTION_FILTER_ALL,
        inCall: Boolean = false,
        flash: Boolean = false,
        left: Long = 3_600_000,
    ) = Playback.of(side, sound, channelOn, ringer, filter, inCall, flash, left)

    @Test
    fun anAlertRingsForAMinuteAndTheAdhanOnceToItsEnd() {
        assertEquals(Playback("content://sound", loop = true, flash = false, millis = 60_000), plan(AlertSide.BEFORE))
        assertEquals(Playback("content://sound", loop = false, flash = true, millis = 170_000), plan(AlertSide.ADHAN, flash = true))
        assertEquals(87_000L, plan(AlertSide.ADHAN, ringer = AudioManager.RINGER_MODE_SILENT, flash = true)?.millis)
    }

    @Test
    fun aQuietPhoneOnlyFlashes() {
        val flashOnly = Playback(null, loop = true, flash = true, millis = 60_000)
        assertEquals(flashOnly, plan(ringer = AudioManager.RINGER_MODE_SILENT, flash = true))
        assertEquals(flashOnly, plan(ringer = AudioManager.RINGER_MODE_VIBRATE, flash = true))
        assertEquals(flashOnly, plan(filter = NotificationManager.INTERRUPTION_FILTER_PRIORITY, flash = true))
        assertEquals(flashOnly, plan(inCall = true, flash = true))
        assertNull(plan(ringer = AudioManager.RINGER_MODE_SILENT))
    }

    @Test
    fun nothingForASwitchedOffChannelOrAnAlertThatIsOver() {
        assertNull(plan(channelOn = false, flash = true))
        assertNull(plan(sound = null))
        assertNull(plan(left = 0, flash = true))
        assertEquals(20_000L, plan(left = 20_000)?.millis)
    }

    @Test
    fun theFlashAndSoundChoicesAreSavedAndUnknownValuesAreOff() {
        val settings = WindowAlertSettings(
            flash = setOf(AlertSide.ADHAN, AlertSide.BEFORE),
            sounds = mapOf(AlertSide.AFTER to "content://media/internal/audio/media/7"),
        )
        assertEquals(settings, WindowAlertCodec.decode(WindowAlertCodec.encode(settings)))
        assertEquals(WindowAlertSettings(), WindowAlertCodec.decode("""{"flash":["NOPE",1],"sounds":{"AFTER":5,"BEFORE":" "}}"""))
    }
}
