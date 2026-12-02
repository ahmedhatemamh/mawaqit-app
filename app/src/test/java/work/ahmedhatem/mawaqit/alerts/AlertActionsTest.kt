package work.ahmedhatem.mawaqit.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.ahmedhatem.mawaqit.engine.alerts.AlertKind
import work.ahmedhatem.mawaqit.engine.alerts.AlertRole
import work.ahmedhatem.mawaqit.engine.alerts.AlertTarget
import work.ahmedhatem.mawaqit.engine.alerts.Question

class AlertActionsTest {
    private fun alert(kind: AlertKind, role: AlertRole = AlertRole.BEFORE, question: Question? = null, target: AlertTarget = AlertTarget.ASR) =
        FiredAlert("r", kind, target, role, if (role == AlertRole.BEFORE) -30 else 5, question, 1_000_000L)

    private fun kinds(a: FiredAlert) = AlertActions.buttonsFor(a).map { it.kind }

    @Test
    fun aReminderHasNoButtons() {
        assertTrue(AlertActions.buttonsFor(alert(AlertKind.REMINDER)).isEmpty())
    }

    @Test
    fun aQuestionAlarmHasIPrayedAndStop() {
        val buttons = AlertActions.buttonsFor(alert(AlertKind.ALARM, question = Question.DHUHR))
        assertEquals(listOf(AlertActions.Kind.PRAYED, AlertActions.Kind.STOP), buttons.map { it.kind })
        assertEquals(listOf("صليت", "إيقاف"), buttons.map { it.label })
    }

    @Test
    fun theQuestionBeforeDhuhrHasTwoPrayedButtonsAndStop() {
        val buttons = AlertActions.buttonsFor(alert(AlertKind.ALARM, question = Question.FAJR_AND_DUHA, target = AlertTarget.DHUHR))
        assertEquals(listOf(AlertActions.Kind.PRAYED_FAJR, AlertActions.Kind.PRAYED_DUHA, AlertActions.Kind.STOP), buttons.map { it.kind })
        assertEquals(listOf("صليت الفجر", "صليت الضحى", "إيقاف"), buttons.map { it.label })
    }

    @Test
    fun anAlarmWithNoQuestionHasOnlyStop() {
        assertEquals(listOf(AlertActions.Kind.STOP), kinds(alert(AlertKind.ALARM, AlertRole.AFTER)))
    }
}
