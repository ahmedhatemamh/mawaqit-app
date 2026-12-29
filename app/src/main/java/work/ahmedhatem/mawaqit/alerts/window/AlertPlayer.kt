package work.ahmedhatem.mawaqit.alerts.window

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/**
 * Plays an alert's sound and blinks the flash with it (DEC-154/155). A short foreground service, so it lives as long as
 * the sound and no longer. The notification's buttons, swiping it away, or «إيقاف» stop it.
 */
class AlertPlayer : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var torch: String? = null
    private var torchOn = false
    private var wakeLock: PowerManager.WakeLock? = null

    private val finish = Runnable { stopSelf() }
    private val blink = object : Runnable {
        override fun run() {
            setTorch(!torchOn)
            handler.postDelayed(this, BLINK_HALF_MILLIS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        foreground()
        val millis = intent?.getLongExtra(EXTRA_MILLIS, 0) ?: 0
        if (intent == null || millis <= 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        release()
        playingTag = intent.getStringExtra(EXTRA_TAG)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mawaqit:alert")
            .apply { acquire(millis + 1000) }
        intent.getStringExtra(EXTRA_SOUND)?.let { play(Uri.parse(it), intent.getBooleanExtra(EXTRA_LOOP, false)) }
        if (intent.getBooleanExtra(EXTRA_FLASH, false)) {
            torch = torchId()
            if (torch != null) handler.post(blink)
        }
        handler.postDelayed(finish, millis)
        return START_NOT_STICKY
    }

    /** Android 14 ends a short service after about three minutes. */
    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        release()
        playingTag = null
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        if (torchOn) setTorch(false)
        torch = null
        player?.release()
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun foreground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "تشغيل صوت التنبيه", NotificationManager.IMPORTANCE_LOW),
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("صوت التنبيه شغال")
            .addAction(0, "إيقاف", stopIntent(this, null))
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
        ServiceCompat.startForeground(this, FOREGROUND_ID, notification, type)
    }

    private fun play(sound: Uri, loop: Boolean) {
        // A chosen sound that cannot be opened any more must not leave the alert mute.
        if (!start(sound, loop)) start(if (loop) defaultAlarm(this) else WindowNotifications.adhanSound(this), loop)
    }

    private fun start(sound: Uri, loop: Boolean): Boolean {
        val usage = if (loop) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(AudioAttributes.Builder().setUsage(usage).build())
            next.setDataSource(this, sound)
            next.isLooping = loop
            // The adhan ends with its sound, and the flash with it (DEC-155).
            if (!loop) next.setOnCompletionListener { stopSelf() }
            next.prepare()
            next.start()
            player = next
            return true
        } catch (e: IOException) {
            Log.e(TAG, "The alert sound could not be played", e)
        } catch (e: SecurityException) {
            Log.e(TAG, "The alert sound could not be opened", e)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "The alert sound's address is not valid", e)
        }
        next.release()
        return false
    }

    /** The first camera with a flash; null on a phone without one. */
    private fun torchId(): String? = try {
        val cameras = getSystemService(CameraManager::class.java)
        cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: CameraAccessException) {
        Log.w(TAG, "No flash", e)
        null
    }

    private fun setTorch(on: Boolean) {
        val id = torch ?: return
        try {
            getSystemService(CameraManager::class.java).setTorchMode(id, on)
            torchOn = on
        } catch (e: CameraAccessException) {
            // The camera is in use: the sound goes on.
            Log.w(TAG, "The flash could not be switched", e)
        }
    }

    companion object {
        private const val TAG = "AlertPlayer"
        private const val CHANNEL = "alert_playing"
        private const val FOREGROUND_ID = 7001
        private const val BLINK_HALF_MILLIS = 500L
        private const val EXTRA_SOUND = "sound"
        private const val EXTRA_LOOP = "loop"
        private const val EXTRA_FLASH = "flash"
        private const val EXTRA_MILLIS = "millis"
        private const val EXTRA_TAG = "tag"

        /** The window whose alert is playing now. */
        @Volatile
        private var playingTag: String? = null

        /** The phone's alarm sound: what an alert rings with until another is chosen in the app. */
        fun defaultAlarm(context: Context): Uri =
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) ?: Settings.System.DEFAULT_ALARM_ALERT_URI

        /**
         * The plan for [alert] on this phone now. The adhan plays its channel's sound; the other alerts play [chosen], or
         * the alarm sound. A channel silenced in the phone's settings stays silent.
         */
        fun plan(context: Context, alert: FiredWindowAlert, flash: Boolean, chosen: String?, leftMillis: Long): Playback? {
            val manager = context.getSystemService(NotificationManager::class.java)
            val audio = context.getSystemService(AudioManager::class.java)
            val channel = manager.getNotificationChannel(WindowNotifications.channelOf(alert.side)) ?: return null
            val sound = when {
                alert.side == AlertSide.ADHAN -> channel.sound
                channel.sound == null -> null
                else -> chosen?.let(Uri::parse) ?: defaultAlarm(context)
            }
            return Playback.of(
                alert.side,
                sound?.toString()?.takeIf { it.isNotEmpty() },
                channelOn = channel.importance >= NotificationManager.IMPORTANCE_DEFAULT,
                ringerMode = audio.ringerMode,
                interruptionFilter = manager.currentInterruptionFilter,
                inCall = audio.mode != AudioManager.MODE_NORMAL,
                flash = flash,
                leftMillis = leftMillis,
            )
        }

        /** False when the phone refuses to start it (for example an alarm that was not exact). */
        fun start(context: Context, alert: FiredWindowAlert, playback: Playback): Boolean {
            val intent = Intent(context, AlertPlayer::class.java)
                .putExtra(EXTRA_TAG, alert.tag)
                .putExtra(EXTRA_SOUND, playback.sound)
                .putExtra(EXTRA_LOOP, playback.loop)
                .putExtra(EXTRA_FLASH, playback.flash)
                .putExtra(EXTRA_MILLIS, playback.millis)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Not allowed to play now; the notification rings by itself", e)
                false
            }
        }

        /** Stops the sound and the flash of the window [tag]; with null, whatever is playing. */
        fun stop(context: Context, tag: String?) {
            if (tag == null || tag == playingTag) context.stopService(Intent(context, AlertPlayer::class.java))
        }

        fun stopIntent(context: Context, tag: String?): PendingIntent = PendingIntent.getBroadcast(
            context,
            tag.hashCode(),
            Intent(context, AlertStopReceiver::class.java).putExtra(EXTRA_TAG, tag),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        internal fun tagOf(intent: Intent) = intent.getStringExtra(EXTRA_TAG)
    }
}

/** The alert was swiped away, or «إيقاف» was pressed (only this app can call it). */
class AlertStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AlertPlayer.stop(context, AlertPlayer.tagOf(intent))
}
