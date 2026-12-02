package work.ahmedhatem.mawaqit.alerts

import work.ahmedhatem.mawaqit.engine.alerts.AlertKind
import work.ahmedhatem.mawaqit.engine.alerts.Question

/**
 * The buttons an alert's notification has (decision of 2026-12-02): an alarm that asks "did you pray?" has "I prayed" (two
 * buttons, Fajr and Duha, for the question before Dhuhr) and "stop"; any other alarm has "stop"; a reminder has none.
 * Pure, so the choice is tested; the notification and the receiver only follow it.
 */
object AlertActions {
    enum class Kind { PRAYED, PRAYED_FAJR, PRAYED_DUHA, STOP }

    class Button(val kind: Kind, val label: String)

    fun buttonsFor(a: FiredAlert): List<Button> = when {
        a.kind == AlertKind.REMINDER -> emptyList()
        a.question == Question.FAJR_AND_DUHA -> listOf(
            Button(Kind.PRAYED_FAJR, "صليت الفجر"),
            Button(Kind.PRAYED_DUHA, "صليت الضحى"),
            Button(Kind.STOP, STOP_LABEL),
        )
        a.question != null -> listOf(Button(Kind.PRAYED, "صليت"), Button(Kind.STOP, STOP_LABEL))
        else -> listOf(Button(Kind.STOP, STOP_LABEL))
    }

    private const val STOP_LABEL = "إيقاف"
}
