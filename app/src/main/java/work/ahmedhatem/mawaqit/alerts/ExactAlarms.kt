package work.ahmedhatem.mawaqit.alerts

import android.app.AlarmManager
import android.content.Context
import android.os.Build

object ExactAlarms {
    /** Before Android 12 exact alarms need no permission. */
    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
