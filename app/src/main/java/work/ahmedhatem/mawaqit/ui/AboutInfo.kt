package work.ahmedhatem.mawaqit.ui

import java.time.Instant
import java.time.ZoneId
import work.ahmedhatem.mawaqit.engine.HijriMonthStart

/** The facts shown in the "about the app" part of the settings (DEC-120): which build this is and how fresh its Hijri data is. */
data class AboutInfo(
    val version: String,
    val commit: String,
    val lastHijriUpdateMillis: Long?,
    val lastHijriMonth: HijriMonthStart?,
) {
    /** "0.1.0 (a1b2c3d)" */
    fun versionLine(): String = "$version ($commit)"

    /** The last time the Hijri data was fetched successfully, in Cairo time; null when it never was (bundled data only). */
    fun lastUpdateText(): String? = lastHijriUpdateMillis?.let {
        val day = Instant.ofEpochMilli(it).atZone(CAIRO).toLocalDate()
        ArabicFormat.gregorian(day)
    }

    /** "ذو الحجة 1448": the last month the Hijri data has an official start for. */
    fun lastMonthText(): String? = lastHijriMonth?.let { "${ArabicFormat.hijriMonthName(it.month)} ${it.year}" }

    companion object {
        private val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

        /** The latest month by its value, not by its place in the list (a valid file may list months in any order). */
        fun latestMonth(months: List<HijriMonthStart>): HijriMonthStart? = months.maxByOrNull { it.year * 12 + it.month }
    }
}
