package work.ahmedhatem.mawaqit

import androidx.compose.ui.test.junit4.ComposeTestRule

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
    } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
        throw AssertionError("still failing after $timeoutMillis ms: ${last?.message?.lineSequence()?.take(2)?.joinToString(" | ")}", last)
    }
}
