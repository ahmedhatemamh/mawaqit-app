package work.ahmedhatem.mawaqit.widget

import android.content.Context
import android.util.Log
import java.time.Instant
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.FastingInfo
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.today.TodayModel

/** The one fasting line of a widget: [tomorrow]'s from Maghrib (DEC-074), else today's. */
data class WidgetFasting(val tomorrow: Boolean, val info: FastingInfo) {
    fun text(context: Context): String {
        val reasons = info.reasons.joinToString("، ") { it.arabicName }
        val line = context.getString(if (tomorrow) R.string.fasting_tomorrow else R.string.fasting_today, reasons)
        return if (info.certain) line else line + " " + context.getString(R.string.uncertain_hijri)
    }

    companion object {
        /** Null on a day with nothing to say. The same rules as the app's screen. */
        fun of(now: Instant, settings: Settings, calendar: HijriCalendar): WidgetFasting? {
            val model = TodayModel.build(now, settings, calendar)
            model.tomorrowFasting?.let { return WidgetFasting(tomorrow = true, it) }
            return model.fastingLine(null)?.let { WidgetFasting(tomorrow = false, it) }
        }

        /** [of] for a widget: a failure to read the stored months is logged and leaves the line out. */
        fun line(context: Context, now: Instant, settings: Settings, calendar: () -> HijriCalendar): String? =
            runCatching { of(now, settings, calendar())?.text(context) }
                .onFailure { Log.e("WidgetFasting", "Could not build the fasting line", it) }
                .getOrNull()
    }
}
