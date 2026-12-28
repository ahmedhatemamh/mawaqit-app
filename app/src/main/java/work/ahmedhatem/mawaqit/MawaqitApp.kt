package work.ahmedhatem.mawaqit

import android.app.Application
import android.util.Log
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import work.ahmedhatem.mawaqit.alerts.window.WindowNotifications
import work.ahmedhatem.mawaqit.alerts.window.WindowPlanning
import work.ahmedhatem.mawaqit.alerts.window.windowAlertStore
import work.ahmedhatem.mawaqit.hijri.HijriSyncWorker
import work.ahmedhatem.mawaqit.settings.settingsStore

class MawaqitApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        HijriSyncWorker.scheduleDaily(this)
        HijriSyncWorker.scheduleWindow(this)
        WindowNotifications.deleteOldChannels(this)
        keepNextAlertPlanned()
    }

    /**
     * Whenever the alert settings or the place change (and once when the app starts), the next alert is planned again
     * from what is saved at that moment, under the same lock as the receivers. Answers plan by themselves.
     */
    private fun keepNextAlertPlanned() {
        val alerts = windowAlertStore(this)
        scope.launch {
            // The first plan (app start) also shows an alert that fell due while the app was stopped; later ones (a change) do not.
            var first = true
            combine(alerts.settingsChanges, settingsStore(this@MawaqitApp).settings) { _, _ -> }
                .collectLatest {
                    // The flag is cleared only when the catch-up finished: a newer emission can cancel this one halfway.
                    // A failure is reported in the log and does not end the watching, or later changes would never be planned.
                    try {
                        WindowPlanning.run(this@MawaqitApp, catchUp = first)
                        first = false
                        // The widgets show the saved city and makruh minutes: draw them again and set their next alarm.
                        work.ahmedhatem.mawaqit.widget.WidgetUpdater.refresh(this@MawaqitApp)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("MawaqitApp", "Planning the next alert failed; it is tried again at the next change or start", e)
                    }
                }
        }
    }
}
