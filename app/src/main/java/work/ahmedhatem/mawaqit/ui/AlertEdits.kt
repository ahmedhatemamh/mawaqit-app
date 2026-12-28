package work.ahmedhatem.mawaqit.ui

import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.PrayerWindow
import work.ahmedhatem.mawaqit.engine.alerts.SideSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings

/** The changes the alerts screen can make (DEC-148). Pure, so every rule is tested without a phone. */
object AlertEdits {
    val PRESETS = listOf(5, 10, 15, 30, 60)

    /** No window is as long as a day. */
    const val MAX_MINUTES = 24 * 60 - 1

    fun suggested(side: AlertSide): AlertGroup = if (side == AlertSide.AFTER) AlertGroup.SUGGESTED_AFTER else AlertGroup.SUGGESTED_BEFORE

    /** Switching on gives the suggested value (DEC-110); switching off empties the group. */
    fun switch(group: AlertGroup, side: AlertSide, on: Boolean): AlertGroup =
        if (!on) AlertGroup() else if (group.enabled) group else suggested(side)

    /** Null when [value] cannot be added: out of range, or the group already holds three. */
    fun add(group: AlertGroup, value: Int): AlertGroup? {
        if (value !in 1..MAX_MINUTES) return null
        if (value in group.values) return group
        if (group.values.size >= AlertGroup.MAX_VALUES) return null
        return withValues(group, group.values + value)
    }

    fun remove(group: AlertGroup, value: Int): AlertGroup = withValues(group, group.values - value)

    // Repeating belongs to a single alert (DEC-109): with any other number of values it is switched off, not left hidden.
    private fun withValues(group: AlertGroup, values: List<Int>): AlertGroup =
        group.copy(values = values.sorted(), repeat = group.repeat && values.size == 1)

    fun repeat(group: AlertGroup, on: Boolean): AlertGroup = group.copy(repeat = on && group.values.size == 1)

    /** Null when the interval is not a usable number of minutes. */
    fun interval(group: AlertGroup, minutes: Int): AlertGroup? =
        if (minutes in 1..MAX_MINUTES) group.copy(intervalMinutes = minutes) else null

    fun side(settings: WindowAlertSettings, side: AlertSide): SideSettings = if (side == AlertSide.AFTER) settings.after else settings.before

    private fun put(settings: WindowAlertSettings, side: AlertSide, value: SideSettings): WindowAlertSettings =
        if (side == AlertSide.AFTER) settings.copy(after = value) else settings.copy(before = value)

    /** Changes one group: the one of [prayer], or the shared one when [prayer] is null. */
    fun change(settings: WindowAlertSettings, side: AlertSide, prayer: AlertPrayer?, edit: (AlertGroup) -> AlertGroup): WindowAlertSettings {
        val current = side(settings, side)
        val next = if (prayer == null) {
            current.copy(all = edit(current.all))
        } else {
            current.copy(byPrayer = current.byPrayer + (prayer to edit(current.byPrayer[prayer] ?: AlertGroup())))
        }
        return put(settings, side, next)
    }

    /**
     * One setting for every prayer, or one each. Going to "one each" for the first time starts every prayer from the
     * shared setting, so nothing that was ringing goes quiet; what was set per prayer before is kept.
     */
    fun sameForAll(settings: WindowAlertSettings, side: AlertSide, same: Boolean): WindowAlertSettings {
        val current = side(settings, side)
        val byPrayer = if (!same && current.byPrayer.isEmpty()) AlertPrayer.entries.associateWith { current.all } else current.byPrayer
        return put(settings, side, current.copy(sameForAll = same, byPrayer = byPrayer))
    }

    /** The prayers of [windows] in which [group] cannot ring as set today (DEC-105: skipped, and said on the screen). */
    fun tooShort(group: AlertGroup, side: AlertSide, windows: List<PrayerWindow>): List<AlertPrayer> =
        windows.filter { w -> group.values.any { it > AlertGroup.maxValue(side, w.minutes.toInt()) } }.map { it.prayer }

    /**
     * The prayers of [windows] in which [group] rings once today but is too short of time to repeat (DEC-110). A prayer
     * whose value does not fit at all is named by [tooShort] instead.
     */
    fun noRoomToRepeat(group: AlertGroup, side: AlertSide, windows: List<PrayerWindow>): List<AlertPrayer> {
        val value = group.values.singleOrNull() ?: return emptyList()
        if (!group.repeat) return emptyList()
        return windows.filter { w ->
            val minutes = w.minutes.toInt()
            value <= AlertGroup.maxValue(side, minutes) && group.intervalMinutes >= AlertGroup.maxInterval(side, value, minutes)
        }.map { it.prayer }
    }
}
