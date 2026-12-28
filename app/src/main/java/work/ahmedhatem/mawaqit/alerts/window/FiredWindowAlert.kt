package work.ahmedhatem.mawaqit.alerts.window

import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlert

/*
 * The delivery of the window alerts (DEC-096..DEC-113). It sits beside the old rule alerts and nothing in the running app
 * plans it yet: the settings screen switches the app over and removes the old code (DEC-146).
 */

/** What the alarm clock and the notification buttons carry: enough to show the alert without planning it again. */
data class FiredWindowAlert(
    val prayer: AlertPrayer,
    /** The day the window belongs to. */
    val date: LocalDate,
    val side: AlertSide,
    val atMillis: Long,
    val windowEndMillis: Long,
    /** The next alert of the window, or its end: the notification goes away then (DEC-110). */
    val expiresAtMillis: Long,
) {
    /** One notification per window: the next ring replaces the one shown. */
    val tag: String get() = tagOf(prayer, date)

    val notificationId: Int get() = "$tag|${side.name}|$atMillis".hashCode()

    fun toMap(): Map<String, String> = mapOf(
        PRAYER to prayer.name,
        DATE to date.toString(),
        SIDE to side.name,
        AT to atMillis.toString(),
        END to windowEndMillis.toString(),
        EXPIRES to expiresAtMillis.toString(),
    )

    companion object {
        private const val PRAYER = "prayer"
        private const val DATE = "date"
        private const val SIDE = "side"
        private const val AT = "at"
        private const val END = "window_end"
        private const val EXPIRES = "expires"
        val KEYS = listOf(PRAYER, DATE, SIDE, AT, END, EXPIRES)

        fun tagOf(prayer: AlertPrayer, date: LocalDate) = "w|$date|${prayer.name}"

        fun of(a: WindowAlert) = FiredWindowAlert(
            a.prayer, a.date, a.side, a.at.toEpochMilli(), a.windowEnd.toEpochMilli(), a.expiresAt.toEpochMilli(),
        )

        /** Null when anything is missing or unreadable: a damaged alert shows nothing. */
        fun fromMap(m: Map<String, String?>): FiredWindowAlert? {
            val prayer = AlertPrayer.entries.firstOrNull { it.name == m[PRAYER] } ?: return null
            val date = m[DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
            val side = AlertSide.entries.firstOrNull { it.name == m[SIDE] } ?: return null
            val at = m[AT]?.toLongOrNull() ?: return null
            val end = m[END]?.toLongOrNull() ?: return null
            val expires = m[EXPIRES]?.toLongOrNull() ?: return null
            if (at >= end || expires !in at..end) return null
            return FiredWindowAlert(prayer, date, side, at, end, expires)
        }
    }

    val at: Instant get() = Instant.ofEpochMilli(atMillis)
}
