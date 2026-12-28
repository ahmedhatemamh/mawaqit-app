package work.ahmedhatem.mawaqit.alerts.window

import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings
import work.ahmedhatem.mawaqit.settings.SaveResult

/** The three buttons of a window alert (DEC-096) and what each one saves (DEC-097, DEC-107). */
enum class WindowButton(val label: String) {
    PRAYED("صليت"),

    /** Saves nothing: a repeating alert comes again by itself (DEC-107). */
    NOT_YET("لم أصلِّ"),

    /** Stops the repeating series of this side; a single ring of a non-repeating group has nothing left to stop (DEC-107). */
    CANCEL("إلغاء"),
}

/** True when the side of [alert] repeats, so there is a series that can be stopped. */
fun WindowAlertSettings.isSeries(alert: FiredWindowAlert): Boolean {
    val group = group(alert.side, alert.prayer)
    return group.repeat && group.values.size == 1
}

/** Saves what [button] means for [alert]. SAVED also when there is nothing to save. */
suspend fun answer(store: WindowAlertStore, settings: WindowAlertSettings, alert: FiredWindowAlert, button: WindowButton): SaveResult =
    when (button) {
        WindowButton.PRAYED -> store.markPrayed(alert.date, alert.prayer)
        WindowButton.NOT_YET -> SaveResult.SAVED
        WindowButton.CANCEL ->
            if (settings.isSeries(alert)) store.cancelSeries(alert.date, alert.prayer, alert.side) else SaveResult.SAVED
    }
