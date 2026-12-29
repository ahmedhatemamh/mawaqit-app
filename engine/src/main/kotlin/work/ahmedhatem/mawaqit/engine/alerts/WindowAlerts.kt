package work.ahmedhatem.mawaqit.engine.alerts

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import work.ahmedhatem.mawaqit.engine.DayTimes
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.Prayer
import work.ahmedhatem.mawaqit.engine.PrayerCalculator

/*
 * The alert model of DEC-096..DEC-110: every prayer has a window (from its adhan to the next time), and two separate
 * groups of alerts live inside it: "after the adhan" and "before the end of the window". This file only decides the
 * moments and the texts; ringing, notifications and the alarm clock are the phone's job (PR 2).
 */

/** The five prayers that have alerts. */
enum class AlertPrayer(val arabicName: String) {
    FAJR("الفجر"),
    DHUHR("الظهر"),
    ASR("العصر"),
    MAGHRIB("المغرب"),
    ISHA("العشاء"),
}

/** Which group an alert belongs to. [ADHAN] is the single ring at the prayer's own time (DEC-150). */
enum class AlertSide { ADHAN, AFTER, BEFORE }

/** What is wrong with one [AlertGroup] for a window of a given length (shown next to the field on the settings screen). */
enum class GroupProblem {
    TOO_MANY_VALUES,
    VALUE_OUT_OF_RANGE,
    DUPLICATE_VALUE,

    /** Repeating is a choice of a single alert only (DEC-109). */
    REPEAT_NEEDS_ONE_VALUE,
    INTERVAL_OUT_OF_RANGE,
}

/**
 * One group of alerts of one prayer. [values] are minutes after the adhan ([AlertSide.AFTER]) or before the end of the
 * window ([AlertSide.BEFORE]), free numbers (DEC-103), at most [MAX_VALUES] of them. With one value only, [repeat] asks for
 * the alert to come again every [intervalMinutes] until the window ends; with two or three values each rings once (DEC-109).
 * An empty group is switched off.
 */
data class AlertGroup(
    val values: List<Int> = emptyList(),
    val repeat: Boolean = false,
    val intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
) {
    val enabled: Boolean get() = values.isNotEmpty()

    /** The problems of this group in a window [windowMinutes] long (DEC-105, DEC-110). Empty when it is fine. */
    fun problems(side: AlertSide, windowMinutes: Int): List<GroupProblem> = buildList {
        if (values.size > MAX_VALUES) add(GroupProblem.TOO_MANY_VALUES)
        if (values.any { it !in 1..maxValue(side, windowMinutes) }) add(GroupProblem.VALUE_OUT_OF_RANGE)
        if (values.distinct().size != values.size) add(GroupProblem.DUPLICATE_VALUE)
        if (repeat && values.size != 1) add(GroupProblem.REPEAT_NEEDS_ONE_VALUE)
        if (repeat && values.size == 1 && values[0] in 1..maxValue(side, windowMinutes) &&
            intervalMinutes !in 1..maxInterval(side, values[0], windowMinutes)
        ) {
            add(GroupProblem.INTERVAL_OUT_OF_RANGE)
        }
    }

    companion object {
        const val MAX_VALUES = 3
        const val DEFAULT_INTERVAL_MINUTES = 15

        /** The values offered when a group is switched on (DEC-110); nothing is on before the user switches it on. */
        val SUGGESTED_AFTER = AlertGroup(values = listOf(15))
        val SUGGESTED_BEFORE = AlertGroup(values = listOf(30))

        /**
         * The largest allowed value (DEC-113, extends DEC-112): on both sides a value must be less than the window
         * (120 minutes -> 119), so a ring never lands exactly on the start or the end of the window.
         */
        fun maxValue(@Suppress("UNUSED_PARAMETER") side: AlertSide, windowMinutes: Int): Int = windowMinutes - 1

        /**
         * The longest repeat interval that still fits: the time left from the first ring to the end of the window
         * (DEC-110). After the adhan that is the window minus the value; before the end it is the value itself.
         */
        fun maxInterval(side: AlertSide, value: Int, windowMinutes: Int): Int =
            if (side == AlertSide.AFTER) windowMinutes - value else value
    }
}

/** One side's settings: one group for every prayer, or one group for each (DEC-109: each side has its own switch). */
data class SideSettings(
    val sameForAll: Boolean = true,
    val all: AlertGroup = AlertGroup(),
    val byPrayer: Map<AlertPrayer, AlertGroup> = emptyMap(),
) {
    fun groupFor(prayer: AlertPrayer): AlertGroup = if (sameForAll) all else byPrayer[prayer] ?: AlertGroup()
}

data class WindowAlertSettings(
    val after: SideSettings = SideSettings(),
    val before: SideSettings = SideSettings(),
    /** The prayers whose time plays the adhan. */
    val adhan: Set<AlertPrayer> = emptySet(),
    /** The kinds of alert the camera flash blinks with (DEC-154). */
    val flash: Set<AlertSide> = emptySet(),
    /** The sound chosen in the app for a kind of alert, as its address (DEC-155). Absent: the phone's alarm sound. */
    val sounds: Map<AlertSide, String> = emptyMap(),
) {
    /** The minutes-based group of [side]; the adhan has none, so nothing there repeats. */
    fun group(side: AlertSide, prayer: AlertPrayer): AlertGroup = when (side) {
        AlertSide.ADHAN -> AlertGroup()
        AlertSide.AFTER -> after.groupFor(prayer)
        AlertSide.BEFORE -> before.groupFor(prayer)
    }
}

/**
 * What the user already answered: "I prayed" stops everything of that prayer's day (DEC-096/097); a cancelled series
 * stops one side's repeating series only (DEC-106/107). Cancelling an alert of a group with several alerts keeps no
 * state: that alert simply has rung.
 */
data class WindowAlertState(
    val prayed: Set<Pair<LocalDate, AlertPrayer>> = emptySet(),
    val cancelledSeries: Set<Triple<LocalDate, AlertPrayer, AlertSide>> = emptySet(),
)

/** The window of one prayer on one day: from its time to the next daily time (Isha: to midnight, DEC-097). */
data class PrayerWindow(val prayer: AlertPrayer, val date: LocalDate, val start: Instant, val end: Instant) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()
}

/** One moment an alert should fire. */
data class WindowAlert(
    val prayer: AlertPrayer,
    /** The day the window belongs to (the Isha window of a day ends after midnight). */
    val date: LocalDate,
    val side: AlertSide,
    val at: Instant,
    val windowEnd: Instant,
    /** When the notification may go away: the next alert of this window, or the end of the window (DEC-110). */
    val expiresAt: Instant,
    /** Minutes left in the window, for the text "N minutes left"; null for the text "get up to pray" (DEC-100). */
    val remainingMinutes: Int?,
)

object WindowAlertPlanner {
    const val DEFAULT_MAX_DAYS = 14

    /** The five windows of [date]. */
    fun windowsOf(date: LocalDate, latitude: Double, longitude: Double): List<PrayerWindow> {
        val times = PrayerCalculator.timesFor(date, latitude, longitude)
        return AlertPrayer.entries.map { prayer ->
            val start = at(date, times, startOf(prayer))
            val end = endOf(prayer)?.let { at(date, times, it) } ?: EgyptClock.toInstant(date.plusDays(1).atStartOfDay())
            PrayerWindow(prayer, date, start, end)
        }
    }

    /**
     * Every alert of one window, earliest first. Nothing when the prayer is answered. With the two sides repeating,
     * the after-adhan series runs up to the first before-the-end alert and the before series goes on from there (one
     * series, no double ring, DEC-110). Two alerts at the same moment are one, with the "minutes left" text.
     */
    fun plan(
        window: PrayerWindow,
        after: AlertGroup,
        before: AlertGroup,
        prayed: Boolean = false,
        afterCancelled: Boolean = false,
        beforeCancelled: Boolean = false,
        atAdhan: Boolean = false,
    ): List<WindowAlert> {
        if (prayed) return emptyList()
        val beforeTimes = if (beforeCancelled) emptyList() else beforeInstants(window, before)
        // The after series stops where the first before alert starts, so the two never ring together at the end.
        val cut = beforeTimes.firstOrNull()
        val afterTimes = if (afterCancelled) emptyList() else afterInstants(window, after, cut)
        val byInstant = LinkedHashMap<Instant, AlertSide>()
        // The groups never reach the start of the window (their values are at least one minute inside it).
        if (atAdhan) byInstant[window.start] = AlertSide.ADHAN
        afterTimes.forEach { byInstant[it] = AlertSide.AFTER }
        beforeTimes.forEach { byInstant[it] = AlertSide.BEFORE } // a tie goes to the "minutes left" text
        val sorted = byInstant.entries.sortedBy { it.key }
        return sorted.mapIndexed { i, (instant, side) ->
            WindowAlert(
                prayer = window.prayer,
                date = window.date,
                side = side,
                at = instant,
                windowEnd = window.end,
                expiresAt = sorted.getOrNull(i + 1)?.key ?: window.end,
                remainingMinutes = if (side == AlertSide.BEFORE) minutesLeft(instant, window.end) else null,
            )
        }
    }

    /**
     * The first [count] alerts strictly after [from], earliest first, looking at most [maxDays] days ahead. Every
     * window ends by midnight of its own day (DEC-097), so no window of an earlier day is still open.
     */
    fun upcoming(
        from: Instant,
        count: Int,
        settings: WindowAlertSettings,
        state: WindowAlertState,
        latitude: Double,
        longitude: Double,
        maxDays: Int = DEFAULT_MAX_DAYS,
    ): List<WindowAlert> {
        require(count > 0 && maxDays > 0)
        val first = EgyptClock.localDateTime(from).toLocalDate()
        val found = mutableListOf<WindowAlert>()
        for (i in 0..maxDays) {
            val date = first.plusDays(i.toLong())
            for (window in windowsOf(date, latitude, longitude)) {
                val key = date to window.prayer
                found += plan(
                    window,
                    settings.group(AlertSide.AFTER, window.prayer),
                    settings.group(AlertSide.BEFORE, window.prayer),
                    prayed = key in state.prayed,
                    afterCancelled = Triple(date, window.prayer, AlertSide.AFTER) in state.cancelledSeries,
                    beforeCancelled = Triple(date, window.prayer, AlertSide.BEFORE) in state.cancelledSeries,
                    atAdhan = window.prayer in settings.adhan,
                ).filter { it.at > from }
            }
        }
        return found.sortedWith(compareBy({ it.at }, { it.prayer })).take(count)
    }

    // The group as the planner reads it: more than three values means a broken group that never rings; values are
    // distinct and in order; an interval below one minute means no repeat, never a loop that does not move on.
    private fun values(group: AlertGroup): List<Int> =
        if (group.values.size > AlertGroup.MAX_VALUES) emptyList() else group.values.filter { it >= 1 }.distinct().sorted()

    // Repeating needs exactly one configured value (DEC-109): a group such as [15, 15] or [0, 15] is invalid and must
    // not start repeating just because normalization leaves one value.
    private fun repeats(group: AlertGroup, values: List<Int>): Boolean =
        group.repeat && group.values.size == 1 && values.size == 1 && group.intervalMinutes >= 1

    private fun afterInstants(window: PrayerWindow, group: AlertGroup, cut: Instant?): List<Instant> {
        val values = values(group)
        if (values.isEmpty()) return emptyList()
        val firsts = values.map { window.start.plusSeconds(it * 60L) }
        if (!repeats(group, values)) return firsts.filter { it < window.end }
        val step = group.intervalMinutes * 60L
        val limit = if (cut != null && cut < window.end) cut else window.end
        return generateSequence(firsts[0]) { it.plusSeconds(step) }.takeWhile { it < limit }.toList()
    }

    private fun beforeInstants(window: PrayerWindow, group: AlertGroup): List<Instant> {
        val values = values(group)
        if (values.isEmpty()) return emptyList()
        val firsts = values.map { window.end.minusSeconds(it * 60L) }.sorted().filter { it > window.start }
        if (firsts.isEmpty() || !repeats(group, values)) return firsts
        val step = group.intervalMinutes * 60L
        return generateSequence(firsts[0]) { it.plusSeconds(step) }.takeWhile { it < window.end }.toList()
    }

    private fun minutesLeft(at: Instant, end: Instant): Int = ((Duration.between(at, end).seconds + 59) / 60).toInt()

    private fun at(date: LocalDate, times: DayTimes, prayer: Prayer): Instant =
        EgyptClock.toInstant(date.atStartOfDay().plusMinutes(times[prayer].toLong()))

    private fun startOf(prayer: AlertPrayer): Prayer = when (prayer) {
        AlertPrayer.FAJR -> Prayer.FAJR
        AlertPrayer.DHUHR -> Prayer.DHUHR
        AlertPrayer.ASR -> Prayer.ASR
        AlertPrayer.MAGHRIB -> Prayer.MAGHRIB
        AlertPrayer.ISHA -> Prayer.ISHA
    }

    /** The daily time that ends a window (DEC-097/098): sunrise, Asr, Maghrib, Isha. Isha's own window has none: it ends at midnight. */
    private fun endOf(prayer: AlertPrayer): Prayer? = when (prayer) {
        AlertPrayer.FAJR -> Prayer.SUNRISE
        AlertPrayer.DHUHR -> Prayer.ASR
        AlertPrayer.ASR -> Prayer.MAGHRIB
        AlertPrayer.MAGHRIB -> Prayer.ISHA
        AlertPrayer.ISHA -> null
    }
}
