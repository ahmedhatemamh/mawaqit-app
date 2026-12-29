package work.ahmedhatem.mawaqit.alerts.window

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * The vibration of an alert on a silent phone (DEC-152). Android mutes a notification's own vibration there, so the app
 * vibrates itself, as an alarm: that is the kind of vibration the ringer mode does not mute.
 */
object SilentBuzz {
    val PATTERN = longArrayOf(0, 500, 250, 500, 250, 500)

    /** Only on silent (otherwise the channel does it), and never for a channel the user switched off. */
    fun needed(ringerMode: Int, channelImportance: Int): Boolean =
        ringerMode == AudioManager.RINGER_MODE_SILENT && channelImportance != NotificationManager.IMPORTANCE_NONE

    /** True when the vibration was asked for. [ringer] is a parameter so a test need not silence the device. */
    fun buzz(
        context: Context,
        channelId: String,
        ringer: Int = context.getSystemService(AudioManager::class.java).ringerMode,
    ): Boolean {
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(channelId) ?: return false
        if (!needed(ringer, channel.importance)) return false
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (!vibrator.hasVibrator()) return false
        @Suppress("DEPRECATION") // the replacement for these attributes needs Android 13
        vibrator.vibrate(
            VibrationEffect.createWaveform(PATTERN, -1),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
        return true
    }
}
