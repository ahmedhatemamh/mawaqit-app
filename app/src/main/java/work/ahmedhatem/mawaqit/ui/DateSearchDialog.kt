package work.ahmedhatem.mawaqit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import java.time.LocalDate
import work.ahmedhatem.mawaqit.year.YearModel
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.search.CalendarKind
import work.ahmedhatem.mawaqit.search.DateQuery
import work.ahmedhatem.mawaqit.search.DateSearch
import work.ahmedhatem.mawaqit.search.SearchError
import work.ahmedhatem.mawaqit.search.SearchResult

private fun SearchError.message(): Int = when (this) {
    SearchError.MISSING_YEAR -> R.string.search_error_year
    SearchError.DAY_WITHOUT_MONTH -> R.string.search_error_day_without_month
    SearchError.NOT_A_NUMBER -> R.string.search_error_number
    SearchError.BAD_MONTH -> R.string.search_error_month
    SearchError.BAD_DAY -> R.string.search_error_day
    SearchError.YEAR_OUT_OF_RANGE -> R.string.search_error_range
}

/**
 * Hijri years offered in the list: every year that has a day inside the table's Gregorian years (1950 to 2100), taken from
 * the calendar itself. The first and the last year may be only partly inside; the search still refuses what is outside.
 */
private fun hijriYears(calendar: HijriCalendar): IntRange =
    calendar.dateOf(LocalDate.of(YearModel.FIRST_YEAR, 1, 1)).year..calendar.dateOf(LocalDate.of(YearModel.LAST_YEAR, 12, 31)).year

/**
 * Search by a Gregorian or Hijri date, a month, or a year (spec 3.1). The day, month and year are picked from fixed lists
 * (decision of 2026-11-30); "—" for the day or the month leaves it out, which shows a month or a whole year.
 * A refused entry (31 April, a day without a month) shows why and keeps the dialog open.
 */
@Composable
fun DateSearchDialog(calendar: HijriCalendar, today: LocalDate, onResult: (SearchResult) -> Unit, onDismiss: () -> Unit) {
    var hijri by rememberSaveable { mutableStateOf(false) }
    // 0 means "—" (not chosen) for the day and the month; the year always has a value.
    var day by rememberSaveable { mutableStateOf(0) }
    var month by rememberSaveable { mutableStateOf(0) }
    var gregorianYear by rememberSaveable { mutableStateOf(today.year.coerceIn(YearModel.FIRST_YEAR, YearModel.LAST_YEAR)) }
    val hijriRange = remember(calendar) { hijriYears(calendar) }
    var hijriYear by rememberSaveable { mutableStateOf(calendar.dateOf(today).year.coerceIn(hijriRange.first, hijriRange.last)) }
    var error by rememberSaveable { mutableStateOf<SearchError?>(null) }

    fun submit() {
        val year = if (hijri) hijriYear else gregorianYear
        val query = DateQuery(
            if (hijri) CalendarKind.HIJRI else CalendarKind.GREGORIAN,
            if (day == 0) "" else day.toString(),
            if (month == 0) "" else month.toString(),
            year.toString(),
        )
        when (val result = DateSearch.resolve(query, calendar)) {
            is SearchResult.Invalid -> error = result.error
            else -> onResult(result)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_title)) },
        confirmButton = {
            Button(onClick = { submit() }, modifier = Modifier.testTag("search_go")) { Text(stringResource(R.string.search_go)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for ((isHijri, label, tag) in listOf(
                        Triple(false, R.string.search_gregorian, "search_gregorian"),
                        Triple(true, R.string.search_hijri, "search_hijri"),
                    )) {
                        Row(
                            modifier = Modifier
                                .selectable(selected = hijri == isHijri, role = Role.RadioButton, onClick = { hijri = isHijri; if (isHijri && day > 30) day = 0; error = null })
                                .testTag(tag),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = hijri == isHijri, onClick = null)
                            Text(stringResource(label), modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
                val none = stringResource(R.string.search_none)
                val monthName: (Int) -> String = { if (it == 0) none else if (hijri) ArabicFormat.hijriMonthName(it) else ArabicFormat.gregorianMonthName(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Picker(
                        label = R.string.search_day, tag = "search_day", modifier = Modifier.weight(1f),
                        values = listOf(0) + (1..if (hijri) 30 else 31).toList(), selected = day,
                        text = { if (it == 0) none else it.toString() }, onPick = { day = it; error = null },
                    )
                    Picker(
                        label = R.string.search_month, tag = "search_month", modifier = Modifier.weight(1.6f),
                        values = (0..12).toList(), selected = month,
                        text = monthName, onPick = { month = it; error = null },
                    )
                    Picker(
                        label = R.string.search_year, tag = "search_year", modifier = Modifier.weight(1.2f),
                        values = if (hijri) hijriRange.toList() else (YearModel.FIRST_YEAR..YearModel.LAST_YEAR).toList(),
                        selected = if (hijri) hijriYear else gregorianYear,
                        text = { it.toString() }, onPick = { if (hijri) hijriYear = it else gregorianYear = it; error = null },
                    )
                }
                Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodySmall)
                error?.let {
                    Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("search_error"))
                }
            }
        },
    )
}

/** A fixed list in a drop-down menu. It opens at the chosen value, and each entry has the test tag "<tag>_<value>". */
@Composable
private fun Picker(
    label: Int,
    tag: String,
    modifier: Modifier,
    values: List<Int>,
    selected: Int,
    text: (Int) -> String,
    onPick: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val itemHeightPx = with(LocalDensity.current) { 48.dp.toPx() }.toInt()
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (!open) placed = false }
    // The menu is measured after it opens (its scroll range is 0 until then), so the scroll waits for a real range, once per opening.
    LaunchedEffect(open, scroll.maxValue) {
        if (open && !placed && scroll.maxValue > 0) {
            scroll.scrollTo(((values.indexOf(selected).coerceAtLeast(0) - 2).coerceAtLeast(0) * itemHeightPx).coerceAtMost(scroll.maxValue))
            placed = true
        }
    }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag(tag), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f, fill = false)) {
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall)
                Text(text(selected), maxLines = 1, modifier = Modifier.testTag("${tag}_shown"))
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, scrollState = scroll) {
            for (v in values) {
                DropdownMenuItem(
                    text = { Text(text(v)) },
                    onClick = { onPick(v); open = false },
                    modifier = Modifier.testTag("${tag}_$v"),
                )
            }
        }
    }
}
