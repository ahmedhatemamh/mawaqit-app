package work.ahmedhatem.mawaqit.ui

import androidx.compose.ui.graphics.Color

/** The look of the screen and the widgets by Hijri month (DEC-025, DEC-158): four special months, the others stay as they are. */
enum class MonthStyle(val label: String?) {
    NORMAL(null),
    MUHARRAM("أول السنة الهجرية"),
    SACRED("من الأشهر الحرم"),
    RAMADAN("رمضان"),
    DHUL_HIJJAH("ذو الحجة، آخر السنة وشهر حرام"),
    ;

    companion object {
        /** [month] is 1 (Muharram) to 12. Rajab and Dhul-Qadah are the sacred months without a look of their own. */
        fun of(month: Int): MonthStyle = when (month) {
            1 -> MUHARRAM
            7, 11 -> SACRED
            9 -> RAMADAN
            12 -> DHUL_HIJJAH
            else -> NORMAL
        }
    }
}

/** The two ends of the screen's background for a month with its own look; null for the usual one. */
internal fun MonthStyle.colors(): List<Color>? = when (this) {
    MonthStyle.NORMAL -> null
    MonthStyle.MUHARRAM -> listOf(Color(0xFF25596B), Color(0xFF143845))
    MonthStyle.SACRED -> listOf(Color(0xFF1F6B4F), Color(0xFF14513B))
    MonthStyle.RAMADAN -> listOf(Color(0xFF2F3377), Color(0xFF1B1E4A))
    MonthStyle.DHUL_HIJJAH -> listOf(Color(0xFF7A6234), Color(0xFF4C3B1C))
}
