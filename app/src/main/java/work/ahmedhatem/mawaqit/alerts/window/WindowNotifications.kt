package work.ahmedhatem.mawaqit.alerts.window

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/** Two channels, so the sound of each side is set apart in the phone's settings (DEC-146, 2ب). */
object WindowNotifications {
    const val AFTER_CHANNEL = "after_adhan"
    const val BEFORE_CHANNEL = "before_end"

    fun channelOf(side: AlertSide) = if (side == AlertSide.AFTER) AFTER_CHANNEL else BEFORE_CHANNEL

    /** Created at the first use, so the phone's settings show no empty channels before the switch. */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for ((id, name) in listOf(AFTER_CHANNEL to "بعد الأذان", BEFORE_CHANNEL to "قبل نهاية الوقت")) {
            manager.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
                },
            )
        }
    }

    /** False when the user has not allowed notifications: the caller reports it. */
    fun show(context: Context, alert: FiredWindowAlert, now: Instant = Instant.now()): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        createChannels(context)
        // A late ring whose next one is already past stays until the window ends.
        val expires = if (alert.expiresAtMillis > now.toEpochMilli()) alert.expiresAtMillis else alert.windowEndMillis
        val notification = NotificationCompat.Builder(context, channelOf(alert.side))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(WindowTexts.title(alert))
            .setContentText(WindowTexts.body(alert, now))
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter((expires - now.toEpochMilli()).coerceAtLeast(1))
            .apply { for (button in WindowButton.entries) addAction(0, button.label, buttonIntent(context, alert, button)) }
            .build()
        // Only the latest ring of a window stays.
        cancel(context, alert.tag)
        @Suppress("MissingPermission") // checked above with areNotificationsEnabled()
        manager.notify(alert.tag, alert.notificationId, notification)
        return true
    }

    fun cancel(context: Context, tag: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) if (shown.tag == tag) manager.cancel(tag, shown.id)
    }

    private fun buttonIntent(context: Context, alert: FiredWindowAlert, button: WindowButton): PendingIntent {
        val intent = Intent(context, WindowActionReceiver::class.java).setAction(WindowActionReceiver.ACTION)
        alert.toMap().forEach { (key, value) -> intent.putExtra(key, value) }
        intent.putExtra(WindowActionReceiver.EXTRA_BUTTON, button.name)
        return PendingIntent.getBroadcast(
            context, 31 * alert.notificationId + button.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
