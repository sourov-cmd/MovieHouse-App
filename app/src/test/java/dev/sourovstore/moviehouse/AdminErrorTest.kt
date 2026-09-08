package dev.sourovstore.moviehouse

import dev.sourovstore.moviehouse.admin.AdminApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * অ্যাডমিন লগইনের ভুলগুলো দর্শকের ভাষায়।
 *
 * এখানকার প্রতিটি কোড `gateway/account/admin.js`-এ সত্যিই ফেরত পাঠানো কোড
 * (`wrong_code`, `code_expired`, `too_many_attempts`, `too_soon`, `mail_failed`,
 * `unauthorized`) — অ্যাপ আগে `bad_code`/`expired` খুঁজত, যা সার্ভার কখনো পাঠায়ই না,
 * তাই কারণ না জানিয়ে শুধু "Could not reach the server." দেখানো হত।
 */
class AdminErrorTest {

    @Test
    fun `every code the server really sends has its own sentence`() {
        assertEquals("That code has expired. Send a new one.", AdminApi.adminError("code_expired", null))
        assertEquals("Too many wrong tries. Send a new code.", AdminApi.adminError("too_many_attempts", null))
        assertEquals("Please wait a moment before asking for a new code.", AdminApi.adminError("too_soon", null))
        assertEquals("Could not send the email. Try again in a minute.", AdminApi.adminError("mail_failed", null))
        assertEquals("This account is not an admin.", AdminApi.adminError("unauthorized", null))
        assertEquals("This account is not an admin.", AdminApi.adminError("not_found", null))
        // প্যানেলের পাসওয়ার্ডের পথটাও (v7) — কারণ না জানিয়ে চুপ থাকা চলবে না
        assertEquals("No panel password is set on the server yet.", AdminApi.adminError("not_configured", null))
        assertEquals("That password is not right.", AdminApi.adminError("bad_password", null))
        assertEquals("That password is not right. (2 tries left)", AdminApi.adminError("bad_password", 2))
        assertEquals("That password is not right. (1 try left)", AdminApi.adminError("bad_password", 1))
    }

    @Test
    fun `a wrong code counts the tries that are left, in words that read properly`() {
        assertEquals("That code doesn't match. Type it again.", AdminApi.adminError("wrong_code", null))
        assertEquals("That code doesn't match. Type it again. (3 tries left)", AdminApi.adminError("wrong_code", 3))
        assertEquals("That code doesn't match. Type it again. (1 try left)", AdminApi.adminError("wrong_code", 1))
    }

    @Test
    fun `an unknown answer never leaves the admin without a reason`() {
        assertTrue(AdminApi.adminError(null, null).isNotBlank())
        assertTrue(AdminApi.adminError("something_new_on_the_server", null).isNotBlank())
    }
}
