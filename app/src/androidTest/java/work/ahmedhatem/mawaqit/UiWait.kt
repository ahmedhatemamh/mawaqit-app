package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.isRoot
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

/** What the screen shows right now (every Compose root, so an open dialog is included), as text; used only in failure messages. Never throws. */
private fun ComposeTestRule.screenText(): String =
    runCatching { onAllNodes(isRoot()).printToString(maxDepth = 6) }.getOrElse { "could not read the screen: ${it.message}" }

/**
 * Same as [waitUntil], but when time runs out the failure message also says what the screen showed (a blank screen, or
 * another one), so a rare timeout on CI can be traced instead of guessed (DEC-087). The wait itself is not changed:
 * it ends as soon as [condition] is true, and it still fails after [timeoutMillis].
 */
fun ComposeTestRule.waitUntilShowingScreen(timeoutMillis: Long = UI_WAIT_MS, condition: () -> Boolean) {
    try {
        waitUntil(timeoutMillis, condition)
    } catch (timeout: ComposeTimeoutException) {
        throw AssertionError("The condition was still false after $timeoutMillis ms. The screen:\n${screenText()}", timeout)
    }
}
