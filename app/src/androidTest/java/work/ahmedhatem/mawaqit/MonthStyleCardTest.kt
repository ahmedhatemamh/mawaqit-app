package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.engine.HijriDate
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.today.TodayModel
import work.ahmedhatem.mawaqit.ui.MonthBackground
import work.ahmedhatem.mawaqit.ui.MonthStyle
import work.ahmedhatem.mawaqit.ui.TodayScreen

@RunWith(AndroidJUnit4::class)
class MonthStyleCardTest {
    @get:Rule val compose = createComposeRule()

    /** Every month with its own look draws without crashing (the drawings are hand-written paths). */
    @Test
    fun eachSpecialMonthShowsItsName() {
        val base = TodayModel.build(LocalDateTime.of(2026, 11, 25, 12, 0), Settings(), HijriCalendar.bundled())
        var month by androidx.compose.runtime.mutableIntStateOf(1)
        compose.setContent {
            MonthBackground(MonthStyle.of(month)) {
                TodayScreen(model = base.copy(hijri = HijriDate(1448, month, 10, true), lookMonth = month), dataAgeDays = null, onBackToToday = null)
            }
        }
        for (special in listOf(1, 7, 9, 12)) {
            month = special
            compose.onNodeWithTag("month_style", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("month_background", useUnmergedTree = true).assertIsDisplayed()
        }
        month = 2
        compose.onNodeWithTag("month_style", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("month_background", useUnmergedTree = true).assertDoesNotExist()
    }
}
