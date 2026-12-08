package work.ahmedhatem.mawaqit.alerts

import work.ahmedhatem.mawaqit.engine.alerts.AlertKind

/**
 * The buttons an alert's notification has (decisions of 2026-12-02 and DEC-068): an alarm that asks "did you pray?" has one
 * "I prayed" button and "stop" (the question before Dhuhr is "الصبح والضحى", a period of its own, with its own answer);
 * any other alarm has "stop"; a reminder has none.
 * Pure, so the choice is tested; the notification and the receiver only follow it.
 */
object AlertActions {
    enum class Kind { PRAYED, STOP }

    class Button(val kind: Kind, val label: String)

    fun buttonsFor(a: FiredAlert): List<Button> = when {
        a.kind == AlertKind.REMINDER -> emptyList()
        a.question != null -> listOf(Button(Kind.PRAYED, "صليت"), Button(Kind.STOP, STOP_LABEL))
        else -> listOf(Button(Kind.STOP, STOP_LABEL))
    }

    private const val STOP_LABEL = "إيقاف"
}
