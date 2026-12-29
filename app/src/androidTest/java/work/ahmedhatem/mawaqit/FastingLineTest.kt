package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import work.ahmedhatem.mawaqit.engine.HijriCalendar
import work.ahmedhatem.mawaqit.settings.Settings
import work.ahmedhatem.mawaqit.today.TodayModel
import work.ahmedhatem.mawaqit.ui.TodayScreen

@RunWith(AndroidJUnit4::class)
class FastingLineTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aRecommendedDayShowsItsLine() {
        // 2026-11-26 is a Thursday.
        val model = TodayModel.forDate(LocalDate.of(2026, 11, 26), Settings(), HijriCalendar.bundled())
        compose.setContent { TodayScreen(model = model, dataAgeDays = null, onBackToToday = null) }
        compose.onNodeWithTag("fasting").assertIsDisplayed()
    }
}
