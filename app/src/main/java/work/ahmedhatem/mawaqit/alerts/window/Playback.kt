package work.ahmedhatem.mawaqit.alerts.window

import android.app.NotificationManager
import android.media.AudioManager
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/** What the app plays for one alert (DEC-155). [sound] is null for a flash without sound. */
data class Playback(val sound: String?, val loop: Boolean, val flash: Boolean, val millis: Long) {
    companion object {
        const val ALARM_MILLIS = 60_000L

        /** An adhan's own end stops it; this only bounds it, under the three minutes a short service has. */
        const val MAX_ADHAN_MILLIS = 170_000L

        /** The length of res/raw/adhan.mp3, rounded up: how long the flash blinks when the adhan is not heard. */
        const val ADHAN_MILLIS = 87_000L

        /**
         * Null when there is nothing to play. The adhan lasts until its sound ends and the other alerts one minute, never
         * past [leftMillis] (when the notification goes). The sound is heard only on a ringing phone outside "do not
         * disturb" and calls; the flash has no sound to disturb, so it follows only the channel being on.
         */
        fun of(
            side: AlertSide,
            channelSound: String?,
            channelOn: Boolean,
            ringerMode: Int,
            interruptionFilter: Int,
            inCall: Boolean,
            flash: Boolean,
            leftMillis: Long,
        ): Playback? {
            if (!channelOn) return null
            val quiet = ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL || inCall
            val sound = channelSound?.takeUnless { quiet }
            if (sound == null && !flash) return null
            val full = when {
                side != AlertSide.ADHAN -> ALARM_MILLIS
                sound != null -> MAX_ADHAN_MILLIS
                else -> ADHAN_MILLIS
            }
            val millis = minOf(full, leftMillis)
            if (millis <= 0) return null
            return Playback(sound, loop = side != AlertSide.ADHAN, flash = flash, millis = millis)
        }
    }
}
