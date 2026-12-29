package work.ahmedhatem.mawaqit.alerts.window

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/** A channel each, so the sound of each side is set apart in the phone's settings (DEC-146, 2ب). */
object WindowNotifications {
    const val AFTER_CHANNEL = "after_adhan"
    const val BEFORE_CHANNEL = "before_end"

    const val ADHAN_CHANNEL = "adhan"

    fun channelOf(side: AlertSide) = when (side) {
        AlertSide.ADHAN -> ADHAN_CHANNEL
        AlertSide.AFTER -> AFTER_CHANNEL
        AlertSide.BEFORE -> BEFORE_CHANNEL
    }

    /** By name, not by number: a channel keeps its address, and resource numbers change between versions. */
    fun adhanSound(context: Context): Uri = Uri.parse("android.resource://${context.packageName}/raw/adhan")

    /** Created at the first use, so the phone's settings show no empty channels before the switch. */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val names = listOf(ADHAN_CHANNEL to "الأذان", AFTER_CHANNEL to "بعد الأذان", BEFORE_CHANNEL to "قبل نهاية الوقت")
        for ((id, name) in names) {
            manager.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    // A notification sound, so the ringer mode decides: on vibrate it only vibrates; on silent SilentBuzz vibrates.
                    if (id == ADHAN_CHANNEL) {
                        setSound(
                            adhanSound(context),
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                    }
                    enableVibration(true)
                    vibrationPattern = SilentBuzz.PATTERN
                },
            )
        }
    }

    /** The channel used while the app plays the sound itself: same vibration, no sound of its own. */
    fun liveChannelOf(side: AlertSide) = channelOf(side) + "_live"

    private fun createLiveChannel(context: Context, side: AlertSide) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val name = manager.getNotificationChannel(channelOf(side)).name
        manager.createNotificationChannel(
            NotificationChannel(liveChannelOf(side), "$name (أثناء التشغيل)", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = SilentBuzz.PATTERN
            },
        )
    }

    /**
     * False when the user has not allowed notifications: the caller reports it. [play] starts the app's own sound and
     * flash (DEC-155); when it cannot, the notification rings by its channel as before.
     */
    fun show(
        context: Context,
        alert: FiredWindowAlert,
        now: Instant = Instant.now(),
        flash: Boolean = false,
        sound: String? = null,
        play: (Context, FiredWindowAlert, Playback) -> Boolean = AlertPlayer::start,
    ): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        createChannels(context)
        // A late ring whose next one is already past stays until the window ends.
        val expires = if (alert.expiresAtMillis > now.toEpochMilli()) alert.expiresAtMillis else alert.windowEndMillis
        val isNew = context.getSystemService(NotificationManager::class.java).activeNotifications
            .none { it.tag == alert.tag && it.id == alert.notificationId }
        val playback = if (isNew) AlertPlayer.plan(context, alert, flash, sound, expires - now.toEpochMilli()) else null
        val playing = playback != null && play(context, alert, playback)
        if (playing) createLiveChannel(context, alert.side)
        // The same ring shown again while it plays stays on the channel it has.
        val channel = context.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.tag == alert.tag && it.id == alert.notificationId }?.notification?.channelId
            ?: if (playing) liveChannelOf(alert.side) else channelOf(alert.side)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(WindowTexts.title(alert))
            .setContentText(WindowTexts.body(alert, now))
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .addExtras(Bundle().apply { putString(EXTRA_SIDE, alert.side.name) })
            .setTimeoutAfter((expires - now.toEpochMilli()).coerceAtLeast(1))
            .setDeleteIntent(AlertPlayer.stopIntent(context, alert.tag))
            .apply { for (button in WindowButton.entries) addAction(0, button.label, buttonIntent(context, alert, button)) }
            .build()
        // Only the latest ring of a window stays. The same ring shown twice (app start and its own alarm) is left in place,
        // so it updates quietly instead of ringing again.
        cancel(context, alert.tag, keep = alert.notificationId)
        @Suppress("MissingPermission") // checked above with areNotificationsEnabled()
        manager.notify(alert.tag, alert.notificationId, notification)
        if (isNew) SilentBuzz.buzz(context, channelOf(alert.side))
        return true
    }

    fun cancel(context: Context, tag: String, keep: Int? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) if (shown.tag == tag && shown.id != keep) manager.cancel(tag, shown.id)
    }

    /** The channels of the alerts this model replaced (DEC-105): taken off the phone's settings page. */
    fun deleteOldChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (id in listOf("reminders", "alarms")) manager.deleteNotificationChannel(id)
    }

    /**
     * What [button] answered: "I prayed" takes down everything of the window; stopping a [series] also takes down a newer
     * ring of the same side; anything else only the ring that was tapped, so a newer one stays.
     */
    fun cancelAnswered(context: Context, alert: FiredWindowAlert, button: WindowButton, series: Boolean) {
        if (button == WindowButton.PRAYED) return cancel(context, alert.tag)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(alert.tag, alert.notificationId)
        if (button != WindowButton.CANCEL || !series) return
        for (shown in manager.activeNotifications) {
            if (shown.tag == alert.tag && shown.notification.extras.getString(EXTRA_SIDE) == alert.side.name) manager.cancel(shown.tag, shown.id)
        }
    }

    private const val EXTRA_SIDE = "window_side"

    private fun buttonIntent(context: Context, alert: FiredWindowAlert, button: WindowButton): PendingIntent {
        val intent = Intent(context, WindowActionReceiver::class.java).setAction(WindowActionReceiver.ACTION)
        alert.toMap().forEach { (key, value) -> intent.putExtra(key, value) }
        intent.putExtra(WindowActionReceiver.EXTRA_BUTTON, button.name)
        return PendingIntent.getBroadcast(
            context, 31 * alert.notificationId + button.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
