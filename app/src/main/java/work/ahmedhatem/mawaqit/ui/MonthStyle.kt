package work.ahmedhatem.mawaqit.ui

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
