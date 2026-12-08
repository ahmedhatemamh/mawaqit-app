package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.printToString

/**
 * How long an emulator test waits for a screen. A CI emulator is slow, so one generous value is shared by all tests.
 * It is only a limit: a test goes on as soon as the screen is there, so a longer value costs nothing when the emulator is fast.
 * 30 s was not enough now and then, on a different test each time (runs 47761813267, 47768207732, 47783553405).
 */
const val UI_WAIT_MS = 60_000L

/**
 * Runs [check] (any assertion) again and again until it passes or [timeoutMillis] is over. Use it after something that
 * reaches the screen by another thread (a saved setting, a flow): the screen is a moment behind the saved value, and the
 * first look can be too early. The check itself is not weakened: when time runs out the last failure is thrown as it was.
 */
fun ComposeTestRule.eventually(timeoutMillis: Long = UI_WAIT_MS, check: () -> Unit) {
    var last: AssertionError? = null
    try {
        waitUntil(timeoutMillis) {
            try {
                check()
                true
            } catch (e: AssertionError) {
                last = e
                false
            }
        }
    } catch (timeout: ComposeTimeoutException) {
        throw AssertionError("still failing after $timeoutMillis ms: ${last?.message?.lineSequence()?.take(2)?.joinToString(" | ")}. The screen:\n${screenText()}", last)
    }
}

/**
 * What the screen shows right now, as text; used only in failure messages. Never throws. A bare "no nodes" is ambiguous, so it
 * also says how many Compose roots and nodes there are (merged and unmerged tree) and what state the activity is in (DEC-093).
 */
private val anyNode = SemanticsMatcher("any node") { true }

private fun ComposeTestRule.screenText(): String {
    fun part(read: () -> String) = runCatching(read).getOrElse { "could not read: ${it.message}" }
    val roots = part { onAllNodes(isRoot()).fetchSemanticsNodes().size.toString() }
    val merged = part { onAllNodes(anyNode).fetchSemanticsNodes().size.toString() }
    val unmerged = part { onAllNodes(anyNode, useUnmergedTree = true).fetchSemanticsNodes().size.toString() }
    val activityState = part { (this as AndroidComposeTestRule<*, *>).activity.lifecycle.currentState.toString() }
    // The CI log keeps only the first line of a multi-line failure message, so the nodes are also listed on that one line.
    val nodes = part {
        onAllNodes(anyNode, useUnmergedTree = true).fetchSemanticsNodes().joinToString(" | ") { node ->
            val config = node.config
            val tag = if (SemanticsProperties.TestTag in config) config[SemanticsProperties.TestTag] else "-"
            val text = if (SemanticsProperties.Text in config) config[SemanticsProperties.Text].joinToString("") { it.text } else ""
            if (text.isEmpty()) tag else "$tag=\"${text.take(30)}\""
        }
    }
    val tree = part { onAllNodes(isRoot()).printToString(maxDepth = 6) }
    return "roots=$roots, merged nodes=$merged, unmerged nodes=$unmerged, activity=$activityState, nodes: [$nodes]\n$tree"
}

/**
 * Same as [waitUntil], but when time runs out the failure message also says what the screen showed (a blank screen, or
 * another one), so a rare timeout on CI can be traced instead of guessed (DEC-087). The wait itself is not changed:
 * it ends as soon as [condition] is true, and it still fails after [timeoutMillis].
 */
fun ComposeTestRule.waitUntilShowingScreen(
    timeoutMillis: Long = UI_WAIT_MS,
    context: () -> String = { "" },
    condition: () -> Boolean,
) {
    try {
        waitUntil(timeoutMillis, condition)
    } catch (timeout: ComposeTimeoutException) {
        val extra = runCatching(context).getOrElse { "could not read: ${it.message}" }
        throw AssertionError("The condition was still false after $timeoutMillis ms. $extra\nThe screen: ${screenText()}", timeout)
    }
}
