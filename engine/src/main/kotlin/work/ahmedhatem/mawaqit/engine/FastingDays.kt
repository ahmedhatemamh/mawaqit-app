package work.ahmedhatem.mawaqit.engine

import java.time.DayOfWeek
import java.time.LocalDate

/** Why a day is a recommended fasting day (DEC-041, DEC-042). */
enum class FastingReason(val arabicName: String) {
    MONDAY("الاثنين"),
    THURSDAY("الخميس"),
    WHITE_DAY("الأيام البيض"),
    SHAWWAL_SIX("ستة من شوال"),
    DHUL_HIJJAH_TEN("من عشر ذي الحجة"),
    ARAFA("يوم عرفة"),
    TASUA("تاسوعاء"),
    ASHURA("عاشوراء"),
}

/**
 * What the fasting day says about one date: the reasons it is recommended (empty when it is not), and whether the Hijri
 * date it rests on is [certain]. When it is not, the app writes «تقديري» next to it.
 */
data class FastingInfo(val reasons: List<FastingReason>, val certain: Boolean) {
    val recommended: Boolean get() = reasons.isNotEmpty()
}

object FastingDays {
    private const val SHABAN = 8
    private const val RAMADAN = 9
    private const val SHAWWAL = 10
    private const val DHUL_HIJJAH = 12
    private const val MUHARRAM = 1

    /**
     * The fasting information of [date], whose Hijri date is [hijri]. Never recommended: all of Ramadan (it is
     * obligatory), 1 Shawwal, 10 to 13 Dhul-Hijjah, and 29 and 30 Shaban, whatever the weekday (DEC-042, DEC-074: the two
     * numbers, not "the last two days"). Otherwise: Mondays, Thursdays, the white days (13, 14, 15), six days of
     * Shawwal (any day but the 1st), 1 to 9 Dhul-Hijjah (9 is Arafa), and 9 and 10 Muharram.
     */
    fun of(date: LocalDate, hijri: HijriDate): FastingInfo {
        if (forbidden(hijri)) return FastingInfo(emptyList(), hijri.certain)
        val reasons = mutableListOf<FastingReason>()
        when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> reasons += FastingReason.MONDAY
            DayOfWeek.THURSDAY -> reasons += FastingReason.THURSDAY
            else -> Unit
        }
        if (hijri.day in 13..15) reasons += FastingReason.WHITE_DAY
        if (hijri.month == SHAWWAL && hijri.day >= 2) reasons += FastingReason.SHAWWAL_SIX
        if (hijri.month == DHUL_HIJJAH && hijri.day in 1..9) {
            reasons += if (hijri.day == 9) FastingReason.ARAFA else FastingReason.DHUL_HIJJAH_TEN
        }
        if (hijri.month == MUHARRAM && hijri.day == 9) reasons += FastingReason.TASUA
        if (hijri.month == MUHARRAM && hijri.day == 10) reasons += FastingReason.ASHURA
        return FastingInfo(reasons, hijri.certain)
    }

    private fun forbidden(h: HijriDate): Boolean = when (h.month) {
        RAMADAN -> true
        SHAWWAL -> h.day == 1
        DHUL_HIJJAH -> h.day in 10..13
        SHABAN -> h.day == 29 || h.day == 30
        else -> false
    }
}
