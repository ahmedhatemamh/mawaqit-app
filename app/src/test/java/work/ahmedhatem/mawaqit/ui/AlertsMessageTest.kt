package work.ahmedhatem.mawaqit.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.settings.SaveResult

class AlertsMessageTest {
    @Test
    fun aFailedSaveShowsTheFailureMessage() {
        assertEquals(R.string.alerts_save_failed, alertsMessageAfterSave(SaveResult.STORAGE_FAILED, null))
        assertEquals(R.string.alerts_save_failed, alertsMessageAfterSave(SaveResult.STORAGE_FAILED, R.string.alerts_exact_needed))
    }

    @Test
    fun aSavedRetryClearsTheOldFailureMessage() {
        assertEquals(null, alertsMessageAfterSave(SaveResult.SAVED, R.string.alerts_save_failed))
    }

    @Test
    fun aSavedChangeKeepsAPermissionMessageThatIsStillNeeded() {
        assertEquals(R.string.alerts_exact_needed, alertsMessageAfterSave(SaveResult.SAVED, R.string.alerts_exact_needed))
        assertEquals(R.string.alerts_notifications_denied, alertsMessageAfterSave(SaveResult.SAVED, R.string.alerts_notifications_denied))
        assertEquals(null, alertsMessageAfterSave(SaveResult.SAVED, null))
    }

    @Test
    fun comingBackWithExactAlarmGrantedClearsOnlyTheExactAlarmMessage() {
        assertEquals(null, alertsMessageOnResume(R.string.alerts_exact_needed, true))
        assertEquals(R.string.alerts_save_failed, alertsMessageOnResume(R.string.alerts_save_failed, true))
        assertEquals(R.string.alerts_notifications_denied, alertsMessageOnResume(R.string.alerts_notifications_denied, true))
    }

    @Test
    fun comingBackWithoutTheGrantKeepsEveryMessage() {
        assertEquals(R.string.alerts_exact_needed, alertsMessageOnResume(R.string.alerts_exact_needed, false))
        assertEquals(R.string.alerts_save_failed, alertsMessageOnResume(R.string.alerts_save_failed, false))
        assertEquals(null, alertsMessageOnResume(null, true))
    }
}
