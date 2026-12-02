package work.ahmedhatem.mawaqit.alerts

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Duration
import java.time.Instant
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.alerts.AlertKind

/** Two channels (the user can change each one in the phone's settings): reminders are light, alarms are loud. */
object AlertNotifications {
    /** Showing and taking down notifications of a question happen one at a time (the lock is re-entrant: showing takes the others down inside it). */
    private val gate = Any()

    /** The ids posted under each tag by this process: the system's list of active notifications can miss one posted a moment ago, so they are also taken down by id. Guarded by [gate]. */
    private val posted = HashMap<String, MutableSet<Int>>()

    const val REMINDERS = "reminders"
    const val ALARMS = "alarms"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REMINDERS, "تذكيرات المواقيت", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "إشعار عادي قبل الصلاة: نغمة قصيرة واهتزاز خفيف"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 150)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(ALARMS, "منبهات الصلاة", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "منبه «هل صليت؟» و«قم للصلاة»"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
            },
        )
    }

    /**
     * False (nothing shown) when the user has not allowed notifications: the caller reports it, it is not hidden.
     * [now] is the moment of showing (the words count minutes from it); the notification disappears by itself at
     * [expiresAt] when given, so old ones can never pile up to the phone's limit of notifications per app.
     */
    fun show(context: Context, alert: FiredAlert, now: Instant = Instant.now(), expiresAt: Instant? = null): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val text = AlertTexts.of(alert, now)
        val tag = AlertScheduler.groupKey(alert)
        val id = notificationId(alert)
        val alarm = alert.kind == AlertKind.ALARM
        val notification = NotificationCompat.Builder(context, if (alarm) ALARMS else REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setCategory(if (alarm) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setPriority(if (alarm) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            // A button press must not take the notification down by itself: the receiver does it once the answer is saved.
            .setAutoCancel(AlertActions.buttonsFor(alert).isEmpty())
            .apply { for (b in AlertActions.buttonsFor(alert)) addAction(0, b.label, actionIntent(context, alert, b.kind, tag, id)) }
            // The same alert shown twice (a late alarm and the catch-up at start) updates quietly instead of ringing again.
            .setOnlyAlertOnce(true)
            .apply { expiresAt?.let { setTimeoutAfter(Duration.between(now, it).toMillis().coerceAtLeast(1)) } }
            .build()
        @Suppress("MissingPermission") // checked above with areNotificationsEnabled()
        // The same question asked again replaces the earlier one (and rings again); showing the very same alert twice only updates it.
        // Taking the others down and posting this one happen together, or two alerts shown at once could both take down first and both stay.
        synchronized(gate) {
            cancelGroupExcept(context, tag, id)
            manager.notify(tag, id, notification)
            posted.getOrPut(tag) { mutableSetOf() }.add(id)
        }
        return true
    }

    private fun actionIntent(context: Context, alert: FiredAlert, kind: AlertActions.Kind, tag: String, id: Int): PendingIntent {
        val intent = Intent(context, AlertActionReceiver::class.java).setAction(AlertActionReceiver.ACTION)
        for ((key, value) in alert.toMap()) intent.putExtra(key, value)
        intent.putExtra(AlertActionReceiver.EXTRA_KIND, kind.name).putExtra(AlertActionReceiver.EXTRA_TAG, tag).putExtra(AlertActionReceiver.EXTRA_ID, id)
        // One request code per notification and button, so each button keeps its own PendingIntent.
        return PendingIntent.getBroadcast(context, 31 * id + kind.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Takes down the shown notifications of one question (all its repeats) except the one with [exceptId]. */
    fun cancelGroupExcept(context: Context, tag: String, exceptId: Int?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        synchronized(gate) {
            for (n in manager.activeNotifications) if (n.tag == tag && n.id != exceptId) manager.cancel(tag, n.id)
            // Also those this process posted that the list above may not show yet; each id is dropped once taken down.
            posted[tag]?.let { ids ->
                for (id in ids) if (id != exceptId) manager.cancel(tag, id)
                ids.retainAll { it == exceptId }
                if (ids.isEmpty()) posted.remove(tag)
            }
        }
    }

    fun notificationId(a: FiredAlert): Int = (a.ruleId + a.target.name + a.atMillis).hashCode()
}
