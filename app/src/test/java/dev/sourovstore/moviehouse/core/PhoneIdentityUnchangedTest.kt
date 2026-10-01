package dev.sourovstore.moviehouse.core

import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.data.AppIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shared module (2026-10-01) must not change one byte of what the PHONE tells the servers.
 * The gateway serves recipe rows by the version in User-Agent and mh-account gates sign-in on
 * X-App-Version, so these two strings are the contract.
 */
class PhoneIdentityUnchangedTest {
    @Test fun userAgentIsExactlyWhatThePhoneAlwaysSent() {
        assertEquals("MovieHouse-Android/" + BuildConfig.VERSION_NAME, AppIdentity.userAgent)
    }

    @Test fun versionCodeIsThePhonesOwn() {
        assertEquals(BuildConfig.VERSION_CODE, AppIdentity.apiVersionCode)
        assertEquals(BuildConfig.VERSION_NAME, AppIdentity.apiVersionName)
    }

    @Test fun thePhoneSendsNoExtraHeaders() {
        assertEquals("android", AppIdentity.variant)
        assertTrue(AppIdentity.extraHeaders().isEmpty())
    }

    @Test fun samePublicHostsAsBefore() {
        assertEquals("https://api.sourovstore.dev", AppIdentity.apiBase)
        assertEquals("https://account.sourovstore.dev", AppIdentity.accountBase)
    }
}
