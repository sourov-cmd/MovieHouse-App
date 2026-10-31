package dev.sourovstore.moviehouse.account

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-10-31: the server's resend wait is 60 s, then 3 min, then 10 min (mh-account auth.js
 * ahResendWait). The phone's own clock must never offer "Resend" before the server will accept
 * it, or the viewer presses a button that only answers "too soon".
 */
class LadderMatchesServerTest {
    private fun server(n: Int) = if (n >= 3) 600 else if (n == 2) 180 else 60

    @Test fun phoneNeverOffersResendBeforeTheServerAccepts() {
        for (sent in 1..5) assertTrue("after $sent", LadderRules.waitSecondsAfter(sent) >= server(sent))
    }
}
