package work.ahmedhatem.mawaqit.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.alerts.AlertStore
import work.ahmedhatem.mawaqit.alerts.DecodedRules
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.PrayerAlert
import work.ahmedhatem.mawaqit.engine.alerts.PrayerAlertSettings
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

private fun exactAlarmAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

/**
 * The alerts tab (DEC-071, DEC-072): one switch per prayer and the minutes before it. Everything starts off; the first
 * time a switch is turned on, the notification and exact-alarm permissions are asked for in plain words.
 */
@Composable
fun AlertsScreen(store: AlertStore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val decoded by store.rules.collectAsState(initial = null)
    var message by remember { mutableStateOf<Int?>(null) }

    /** Explain the exact-alarm need and open the system page where it is granted (only when it is not granted yet). */
    fun askForExactAlarmIfNeeded() {
        if (exactAlarmAllowed(context)) return
        message = R.string.alerts_exact_needed
        context.startActivity(
            Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    // The exact-alarm page is a separate screen: re-check when the user comes back (the message may be out of date).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) message = alertsMessageOnResume(message, exactAlarmAllowed(context))
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        message = if (granted) null else R.string.alerts_notifications_denied
        // The notification permission came first; the exact-alarm one is still asked for after it is granted.
        if (granted) askForExactAlarmIfNeeded()
    }

    val current: DecodedRules = decoded ?: return
    val settings = PrayerAlertSettings.fromRules(current.rules)

    fun save(change: PrayerAlertSettings) {
        scope.launch {
            val result = store.save(change.mergeInto(current.rules))
            message = alertsMessageAfterSave(result, message)
        }
    }

    fun turnOn(prayer: AlertPrayer, alert: PrayerAlert) {
        save(settings.with(prayer, alert.copy(enabled = true)))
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
        for (prayer in AlertPrayer.entries) {
            val alert = settings.of(prayer)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(prayer.target.arabicName, style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = alert.enabled,
                    onCheckedChange = { on -> if (on) turnOn(prayer, alert) else save(settings.with(prayer, alert.copy(enabled = false))) },
                    modifier = Modifier.testTag("alert_switch_${prayer.name}"),
                )
            }
            if (alert.enabled) {
                Text(stringResource(R.string.alerts_minutes_before), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (minutes in PrayerAlert.CHOICES) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .selectable(
                                    selected = alert.minutesBefore == minutes,
                                    role = Role.RadioButton,
                                    onClick = { save(settings.with(prayer, alert.copy(minutesBefore = minutes))) },
                                )
                                .testTag("alert_minutes_${prayer.name}_$minutes"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            RadioButton(selected = alert.minutesBefore == minutes, onClick = null)
                            Text(minutes.toString(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
