package work.ahmedhatem.mawaqit.engine.alerts

/** The five prayers the alerts screen has a row for (DEC-071). */
enum class AlertPrayer(val target: AlertTarget) {
    FAJR(AlertTarget.FAJR),
    DHUHR(AlertTarget.DHUHR),
    ASR(AlertTarget.ASR),
    MAGHRIB(AlertTarget.MAGHRIB),
    ISHA(AlertTarget.ISHA),
}

/** What one prayer row holds: the switch and how many minutes before the prayer the question comes. */
data class PrayerAlert(val enabled: Boolean = false, val minutesBefore: Int = DEFAULT_MINUTES) {
    companion object {
        const val DEFAULT_MINUTES = 15

        /** The choices offered on the screen (DEC-071). */
        val CHOICES = listOf(5, 10, 15, 30, 60)
    }
}

/**
 * The alerts screen's choices, and their conversion to and from alert rules (DEC-072). Everything starts switched off.
 * One switch per prayer turns on: an alarm [PrayerAlert.minutesBefore] minutes before the prayer ("did you pray the
 * previous one?" plus "the prayer is in N minutes"), and an alarm at the time ("get up to pray"). Fajr also asks
 * "did you pray Fajr?" the same number of minutes before sunrise.
 */
data class PrayerAlertSettings(val byPrayer: Map<AlertPrayer, PrayerAlert> = emptyMap()) {
    fun of(prayer: AlertPrayer): PrayerAlert = byPrayer[prayer] ?: PrayerAlert()

    fun with(prayer: AlertPrayer, alert: PrayerAlert): PrayerAlertSettings = copy(byPrayer = byPrayer + (prayer to alert))

    /** The rules for the prayers that are switched on, in a stable order and with stable ids. */
    fun toRules(): List<AlertRule> = AlertPrayer.entries.flatMap { prayer ->
        val alert = of(prayer)
        if (!alert.enabled) return@flatMap emptyList()
        val before = -alert.minutesBefore
        buildList {
            add(AlertRule(id = beforeId(prayer), kind = AlertKind.ALARM, targets = setOf(prayer.target), offsetMinutes = before))
            add(AlertRule(id = atId(prayer), kind = AlertKind.ALARM, targets = setOf(prayer.target), offsetMinutes = 0))
            if (prayer == AlertPrayer.FAJR) {
                add(AlertRule(id = SUNRISE_ID, kind = AlertKind.ALARM, targets = setOf(AlertTarget.SUNRISE), offsetMinutes = before))
            }
        }
    }

    /** [existing] with the screen's own rules (ids made by [isOwnId]) replaced by [toRules]; rules made any other way stay. */
    fun mergeInto(existing: List<AlertRule>): List<AlertRule> = existing.filterNot { isOwnId(it.id) } + toRules()

    companion object {
        const val SUNRISE_ID = "prayer-FAJR-sunrise"
        fun isOwnId(id: String): Boolean = id == SUNRISE_ID || AlertPrayer.entries.any { id == beforeId(it) || id == atId(it) }
        fun beforeId(prayer: AlertPrayer) = "prayer-${prayer.name}-before"
        fun atId(prayer: AlertPrayer) = "prayer-${prayer.name}-at"

        /**
         * The screen's state read back from [rules]: a prayer is on when its "before" rule exists and is enabled, and its
         * minutes come from that rule. Rules with other ids (made some other way) are ignored.
         */
        fun fromRules(rules: List<AlertRule>): PrayerAlertSettings {
            val map = HashMap<AlertPrayer, PrayerAlert>()
            for (prayer in AlertPrayer.entries) {
                val rule = rules.firstOrNull { it.id == beforeId(prayer) } ?: continue
                val minutes = -rule.offsetMinutes
                if (minutes !in PrayerAlert.CHOICES) continue
                map[prayer] = PrayerAlert(enabled = rule.enabled, minutesBefore = minutes)
            }
            return PrayerAlertSettings(map)
        }
    }
}
