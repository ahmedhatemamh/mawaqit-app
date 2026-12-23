package work.ahmedhatem.mawaqit.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** The widgets the app can ask the system to put on the home screen (Android never adds one by itself). */
enum class PinnableWidget(val receiver: Class<*>) {
    SMALL(SmallWidgetReceiver::class.java),
    TALL(TallWidgetReceiver::class.java),
    STRIP(StripWidgetReceiver::class.java),
    LARGE(LargeWidgetReceiver::class.java),
}

object WidgetPinner {
    /** True when the launcher accepts a request to pin a widget. */
    fun isSupported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /** Asks the system to show its "add widget" prompt; false when the launcher cannot take the request. */
    fun request(context: Context, widget: PinnableWidget): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        return manager.requestPinAppWidget(ComponentName(context, widget.receiver), null, null)
    }
}
