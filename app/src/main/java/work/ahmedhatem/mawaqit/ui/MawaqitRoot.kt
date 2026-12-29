package work.ahmedhatem.mawaqit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.alerts.window.windowAlertStore
import work.ahmedhatem.mawaqit.engine.EgyptClock
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.HijriDate
import work.ahmedhatem.mawaqit.hijri.HijriDoubt
import work.ahmedhatem.mawaqit.hijri.HijriStore
import work.ahmedhatem.mawaqit.hijri.HijriSyncState
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker
import work.ahmedhatem.mawaqit.search.SearchResult
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.settings.SettingsStore
import work.ahmedhatem.mawaqit.today.TodayModel

private enum class Tab(val label: Int, val icon: ImageVector) {
    TODAY(R.string.tab_today, Icons.Filled.Home),
    YEAR(R.string.tab_year, Icons.Filled.DateRange),
    ALERTS(R.string.tab_alerts, Icons.Filled.Notifications),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

private const val MONTH_MILLIS = 30L * 24 * 60 * 60 * 1000

/** The current instant, refreshed at the start of every minute. */
@Composable
private fun rememberNow(): State<Instant> = produceState(Instant.now()) {
    while (true) {
        value = Instant.now()
        delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
    }
}

/** The current instant, refreshed every second: only the home screen's colour strength moves by the second (DEC-055). */
@Composable
private fun rememberNowBySecond(): State<Instant> = produceState(Instant.now()) {
    while (true) {
        value = Instant.now()
        delay(1_000 - System.currentTimeMillis() % 1_000 + 20)
    }
}

/** Days since the last good Hijri sync when it is more than a month, otherwise null (spec 3.6). */
internal fun dataAgeDays(lastSuccessMillis: Long?, nowMillis: Long): Int? {
    if (lastSuccessMillis == null) return null
    val age = nowMillis - lastSuccessMillis
    return if (age > MONTH_MILLIS) (age / (24L * 60 * 60 * 1000)).toInt() else null
}

@Composable
fun MawaqitRoot(store: SettingsStore, hijriStore: HijriStore) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    // A day chosen by the search (as an epoch day), or null for the live day.
    var chosenDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var yearMonth by rememberSaveable {
        val today = EgyptClock.localDateTime(java.time.Instant.now()).toLocalDate()
        mutableIntStateOf(today.year * 12 + today.monthValue - 1)
    }
    val settings: Settings? by store.settings.collectAsState(initial = null)
    val now by rememberNow()
    val nowBySecond by rememberNowBySecond()
    // Read again whenever a sync changes state, so a new official month (or a failed try) reaches the screens without a restart.
    // The values stay as they were while the new ones load, so the screens do not blink.
    val appContext = LocalContext.current.applicationContext
    var syncTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(appContext) { HijriSyncWorker.syncChanges(appContext).collect { syncTick++ } }
    val calendar by produceState<HijriCalendar?>(null, syncTick) {
        value = withContext(Dispatchers.IO) { HijriCalendar(hijriStore.loadMonths()) }
    }
    val syncState by produceState<HijriSyncState?>(null, syncTick) {
        value = withContext(Dispatchers.IO) { hijriStore.state() }
    }

    // The month's look covers every screen (DEC-159): the live day's month, or the chosen day's while it is shown.
    val style = remember(now, settings, calendar, chosenDay, tab) {
        val current = settings
        val hijri = calendar
        val chosen = chosenDay
        if (current == null || hijri == null || !current.monthStyle) MonthStyle.NORMAL
        else MonthStyle.of(
            if (tab == Tab.TODAY && chosen != null) TodayModel.forDate(java.time.LocalDate.ofEpochDay(chosen), current, hijri).lookMonth
            else TodayModel.build(now, current, hijri).lookMonth,
        )
    }

    MonthBackground(style) {
    Scaffold(
        containerColor = if (style == MonthStyle.NORMAL) MaterialTheme.colorScheme.background else Color.Transparent,
        bottomBar = {
            NavigationBar {
                for (t in Tab.entries) {
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(stringResource(t.label)) },
                        modifier = Modifier.testTag("tab_${t.name}"),
                    )
                }
            }
        },
    ) { padding ->
        val current = settings
        val hijri = calendar
        if (current == null || hijri == null) {
            // The tag says which of the two is still missing (settings, calendar, or both): a rare blank screen on the CI emulator can then be traced (DEC-118).
            Box(Modifier.fillMaxSize().padding(padding).testTag(if (current == null && hijri == null) "loading_both" else if (current == null) "loading_settings" else "loading_calendar"))
            return@Scaffold
        }
        val scroll = Modifier.padding(padding).verticalScroll(rememberScrollState())
        val today = EgyptClock.localDateTime(now).toLocalDate()
        // Today may be the 30th or the 1st when the official statement could not be read lately (decision 122). Only
        // known after the sync state is read: until then the single date shows, as before. Each screen gets the
        // second date worked out from the same instant as its own date: the today screen builds its date from the
        // per-second clock and the year table from the per-minute one, and the two tick a few milliseconds apart at midnight.
        fun otherAt(instant: Instant): HijriDate? = syncState?.let {
            val day = EgyptClock.localDateTime(instant).toLocalDate()
            HijriDoubt.otherPossibility(hijri, day, day, it, instant.toEpochMilli())
        }
        when (tab) {
            Tab.TODAY -> {
                val chosen = chosenDay
                TodayScreen(
                    model = remember(nowBySecond, current, hijri, chosen) {
                        if (chosen == null) TodayModel.build(nowBySecond, current, hijri)
                        else TodayModel.forDate(java.time.LocalDate.ofEpochDay(chosen), current, hijri)
                    },
                    dataAgeDays = dataAgeDays(syncState?.lastSuccessMillis, now.toEpochMilli()),
                    otherHijri = if (chosen == null) otherAt(nowBySecond) else null,
                    onBackToToday = if (chosen == null) null else ({ chosenDay = null }),
                    modifier = scroll,
                    monthStyle = current.monthStyle,
                )
            }
            // The year table scrolls by itself (a list), so it must not sit inside the scrolling column of the other tabs.
            Tab.YEAR -> YearScreen(
                current.place, hijri, today,
                monthIndex = yearMonth, onMonthIndex = { yearMonth = it }, onSearch = { searching = true },
                modifier = Modifier.padding(padding),
                todayOtherHijri = otherAt(now),
            )
            Tab.ALERTS -> AlertsScreen(remember { windowAlertStore(context) }, current.place, scroll)
            Tab.SETTINGS -> SettingsScreen(current, store, scroll)
        }
        if (searching) {
            DateSearchDialog(
                calendar = hijri,
                today = EgyptClock.localDateTime(now).toLocalDate(),
                onResult = { result ->
                    searching = false
                    when (result) {
                        is SearchResult.Day -> { chosenDay = result.date.toEpochDay(); tab = Tab.TODAY }
                        is SearchResult.Month -> { yearMonth = result.month.year * 12 + result.month.monthValue - 1; tab = Tab.YEAR }
                        is SearchResult.Invalid -> Unit
                    }
                },
                onDismiss = { searching = false },
            )
        }
    }
    }
}
