package work.ahmedhatem.mawaqit.alerts.window

import java.time.Instant
import work.ahmedhatem.mawaqit.alerts.AlertTexts
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide

/** The words of a window alert's notification (DEC-096, DEC-105). Minutes are counted from the moment of showing. */
object WindowTexts {
    fun title(a: FiredWindowAlert): String = "قم لصلاة ${a.prayer.target.arabicName}"

    fun body(a: FiredWindowAlert, now: Instant): String = when (a.side) {
        AlertSide.BEFORE -> {
            val left = ((a.windowEndMillis - now.toEpochMilli() + 59_999) / 60_000).coerceAtLeast(0).toInt()
            "باقي ${AlertTexts.minutes(left)} على ${endName(a.prayer)}"
        }
        AlertSide.AFTER -> "حان وقت صلاة ${a.prayer.target.arabicName}"
    }

    /** What ends each window (DEC-097, DEC-098, DEC-105). */
    fun endName(prayer: AlertPrayer): String = when (prayer) {
        AlertPrayer.FAJR -> "الشروق"
        AlertPrayer.DHUHR -> "العصر"
        AlertPrayer.ASR -> "المغرب"
        AlertPrayer.MAGHRIB -> "العشاء"
        AlertPrayer.ISHA -> "منتصف الليل"
    }
}
