package work.ahmedhatem.mawaqit.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.alerts.ExactAlarms
import work.ahmedhatem.mawaqit.alerts.window.WindowAlertStore
import work.ahmedhatem.mawaqit.alerts.window.WindowScheduler
import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.PrayerWindow
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertPlanner
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.settings.Place
import work.ahmedhatem.mawaqit.settings.SaveResult

/**
 * The message under the title after a save: a failed save shows the failure; a saved one clears an old failure message
 * (the retry worked) and keeps any other message, such as a permission one that is still needed.
 */
internal fun alertsMessageAfterSave(result: SaveResult, current: Int?): Int? = when {
    result != SaveResult.SAVED -> R.string.alerts_save_failed
    current == R.string.alerts_save_failed -> null
    else -> current
}

/**
 * The message after the user comes back to the screen (for example from the exact-alarm settings page): the "exact alarm
 * needed" message goes away once access is granted; every other message, such as a failed save, stays.
 */
internal fun alertsMessageOnResume(current: Int?, exactAlarmGranted: Boolean): Int? =
    if (current == R.string.alerts_exact_needed && exactAlarmGranted) null else current

private fun notificationsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED

/**
 * The alerts tab (DEC-096..DEC-113, DEC-148): one page, "after the adhan" above and "before the end of the time" below,
 * each for all prayers or one by one. Everything starts off and every change is saved at once; turning a group on asks for
 * the notification and exact-alarm permissions in plain words.
 */
@Composable
fun AlertsScreen(store: WindowAlertStore, place: Place, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by remember(store) { store.settingsChanges }.collectAsState(initial = null)
    var message by remember { mutableStateOf<Int?>(null) }

    /** Explain the exact-alarm need and open the system page where it is granted (only when it is not granted yet). */
    fun askForExactAlarmIfNeeded() {
        if (ExactAlarms.allowed(context)) return
        message = R.string.alerts_exact_needed
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    // The exact-alarm page is a separate screen: re-check when the user comes back (the message may be out of date).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) message = alertsMessageOnResume(message, ExactAlarms.allowed(context))
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        message = if (granted) null else R.string.alerts_notifications_denied
        // The notification permission came first; the exact-alarm one is still asked for after it is granted.
        if (granted) askForExactAlarmIfNeeded()
    }

    val settings: WindowAlertSettings = saved ?: return
    val today = WindowScheduler.today(Instant.now())
    val windows = remember(today, place) { WindowAlertPlanner.windowsOf(today, place.latitude, place.longitude) }

    fun save(change: (WindowAlertSettings) -> WindowAlertSettings) {
        scope.launch {
            val result = store.updateSettings(change)
            message = alertsMessageAfterSave(result, message)
        }
    }

    fun askForPermissions() {
        if (!notificationsAllowed(context)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askForExactAlarmIfNeeded()
        }
    }

    Column(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.alerts_title), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.alerts_explain), style = MaterialTheme.typography.bodyMedium)
        message?.let { Text(stringResource(it), modifier = Modifier.testTag("alerts_message"), color = MaterialTheme.colorScheme.secondary) }
        HorizontalDivider()
        AdhanSection(settings, ::save, ::askForPermissions)
        for (side in listOf(AlertSide.AFTER, AlertSide.BEFORE)) {
            HorizontalDivider()
            SideSection(settings, side, windows, ::save, ::askForPermissions)
        }
    }
}

/** The adhan at the prayer's own time, one switch for each prayer (DEC-150). */
@Composable
private fun AdhanSection(
    settings: WindowAlertSettings,
    save: ((WindowAlertSettings) -> WindowAlertSettings) -> Unit,
    askForPermissions: () -> Unit,
) {
    Text(stringResource(R.string.alerts_adhan_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.alerts_adhan_explain), style = MaterialTheme.typography.bodySmall)
    for (prayer in AlertPrayer.entries) {
        SwitchRow(prayer.arabicName, prayer in settings.adhan, "adhan_${prayer.name}") { on ->
            save { it.copy(adhan = if (on) it.adhan + prayer else it.adhan - prayer) }
            if (on) askForPermissions()
        }
    }
    FlashSwitch(settings, AlertSide.ADHAN, save)
}

/** The camera flash blinking with one kind of alert (DEC-154). */
@Composable
private fun FlashSwitch(settings: WindowAlertSettings, side: AlertSide, save: ((WindowAlertSettings) -> WindowAlertSettings) -> Unit) {
    SwitchRow(stringResource(R.string.alerts_flash), side in settings.flash, "flash_${side.name}") { on ->
        save { it.copy(flash = if (on) it.flash + side else it.flash - side) }
    }
}

@Composable
private fun SideSection(
    settings: WindowAlertSettings,
    side: AlertSide,
    windows: List<PrayerWindow>,
    save: ((WindowAlertSettings) -> WindowAlertSettings) -> Unit,
    askForPermissions: () -> Unit,
) {
    val values = AlertEdits.side(settings, side)
    Text(
        stringResource(if (side == AlertSide.AFTER) R.string.alerts_after_title else R.string.alerts_before_title),
        style = MaterialTheme.typography.titleLarge,
    )
    SwitchRow(stringResource(R.string.alerts_same_for_all), values.sameForAll, "same_${side.name}") { same ->
        save { AlertEdits.sameForAll(it, side, same) }
    }
    val prayers: List<AlertPrayer?> = if (values.sameForAll) listOf(null) else AlertPrayer.entries
    for (prayer in prayers) {
        val group = if (prayer == null) values.all else values.byPrayer[prayer] ?: AlertGroup()
        GroupEditor(
            label = prayer?.arabicName ?: stringResource(R.string.alerts_all_prayers),
            key = "${side.name}_${prayer?.name ?: "ALL"}",
            side = side,
            group = group,
            windows = if (prayer == null) windows else windows.filter { it.prayer == prayer },
            change = { edit -> save { AlertEdits.change(it, side, prayer, edit) } },
            askForPermissions = askForPermissions,
        )
    }
    SoundChoice(settings, side, save)
    FlashSwitch(settings, side, save)
}

/** The sound of one kind of alert, chosen from the phone's sounds (DEC-155). */
@Composable
private fun SoundChoice(settings: WindowAlertSettings, side: AlertSide, save: ((WindowAlertSettings) -> WindowAlertSettings) -> Unit) {
    val context = LocalContext.current
    var noPicker by remember { mutableStateOf(false) }
    val chosen = settings.sounds[side]
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION") // the typed form needs Android 13
        val picked: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // "Default" in the list is kept as no choice, so it follows the phone's alarm sound.
        val kept = picked?.takeIf { it != Settings.System.DEFAULT_ALARM_ALERT_URI }?.toString()
        save { it.copy(sounds = if (kept == null) it.sounds - side else it.sounds + (side to kept)) }
    }
    val name = remember(chosen) {
        chosen?.let { runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull() }
    }
    TextButton(
        onClick = {
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE,
                )
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    chosen?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI,
                )
            try {
                picker.launch(intent)
                noPicker = false
            } catch (e: ActivityNotFoundException) {
                Log.w("AlertsScreen", "No sound picker on this phone", e)
                noPicker = true
            }
        },
        modifier = Modifier.testTag("sound_${side.name}"),
    ) { Text(stringResource(R.string.alerts_sound, name ?: stringResource(R.string.alerts_sound_default))) }
    if (noPicker) Text(stringResource(R.string.alerts_no_picker), color = MaterialTheme.colorScheme.error)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupEditor(
    label: String,
    key: String,
    side: AlertSide,
    group: AlertGroup,
    windows: List<PrayerWindow>,
    change: ((AlertGroup) -> AlertGroup) -> Unit,
    askForPermissions: () -> Unit,
) {
    SwitchRow(label, group.enabled, "switch_$key") { on ->
        change { AlertEdits.switch(it, side, on) }
        if (on) askForPermissions()
    }
    if (!group.enabled) return

    Text(
        stringResource(if (side == AlertSide.AFTER) R.string.alerts_minutes_after else R.string.alerts_minutes_before),
        style = MaterialTheme.typography.bodySmall,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in (AlertEdits.PRESETS + group.values).distinct().sorted()) {
            val on = value in group.values
            FilterChip(
                selected = on,
                enabled = on || group.values.size < AlertGroup.MAX_VALUES,
                onClick = { change { if (on) AlertEdits.remove(it, value) else AlertEdits.add(it, value) ?: it } },
                label = { Text(value.toString()) },
                modifier = Modifier.testTag("value_${key}_$value"),
            )
        }
    }
    if (group.values.size < AlertGroup.MAX_VALUES) {
        NumberField("custom_$key") { value -> change { AlertEdits.add(it, value) ?: it } }
    } else {
        Text(stringResource(R.string.alerts_max_values), style = MaterialTheme.typography.bodySmall)
    }
    val tooShort = AlertEdits.tooShort(group, side, windows)
    if (tooShort.isNotEmpty()) {
        Text(
            stringResource(R.string.alerts_too_long, tooShort.joinToString("، ") { it.arabicName }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("too_long_$key"),
        )
    }
    if (group.values.size != 1) return

    SwitchRow(stringResource(R.string.alerts_repeat), group.repeat, "repeat_$key") { on -> change { AlertEdits.repeat(it, on) } }
    if (!group.repeat) return
    Text(stringResource(R.string.alerts_interval), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in (AlertEdits.PRESETS + group.intervalMinutes).distinct().sorted()) {
            FilterChip(
                selected = value == group.intervalMinutes,
                onClick = { change { AlertEdits.interval(it, value) ?: it } },
                label = { Text(value.toString()) },
                modifier = Modifier.testTag("interval_${key}_$value"),
            )
        }
    }
    NumberField("custom_interval_$key") { value -> change { AlertEdits.interval(it, value) ?: it } }
    val once = AlertEdits.noRoomToRepeat(group, side, windows)
    if (once.isNotEmpty()) {
        Text(
            stringResource(R.string.alerts_no_repeat_room, once.joinToString("، ") { it.arabicName }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("no_repeat_$key"),
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    // The whole row is the control, so a screen reader says the name together with the switch's state.
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** "Another number": the add button works only for a whole number of minutes in range. */
@Composable
private fun NumberField(tag: String, onAdd: (Int) -> Unit) {
    var text by rememberSaveable(tag) { mutableStateOf("") }
    val value = text.toIntOrNull()?.takeIf { it in 1..AlertEdits.MAX_MINUTES }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { new -> if (new.length <= 4 && new.all { it.isDigit() }) text = new },
            label = { Text(stringResource(R.string.alerts_other_number)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(160.dp).testTag(tag),
        )
        TextButton(
            enabled = value != null,
            onClick = {
                value?.let(onAdd)
                text = ""
            },
            modifier = Modifier.testTag("${tag}_add"),
        ) { Text(stringResource(R.string.alerts_add)) }
    }
}
