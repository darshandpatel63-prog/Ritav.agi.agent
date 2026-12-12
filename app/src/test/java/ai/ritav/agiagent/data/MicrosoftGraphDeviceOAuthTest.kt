package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicrosoftGraphDeviceOAuthTest {
    private val clientId = "11111111-1111-4111-8111-111111111111"
    private val deviceCode = "abcdefghijklmnopqrstuvwxyz0123456789ABCDE"

    @Test
    fun deviceCodeFormRequestsOnlyUserReadAndOfflineAccessWithoutSecret() {
        val fields = MicrosoftGraphDeviceOAuth.buildDeviceCodeForm(clientId).toFields()
        assertEquals(clientId, fields["client_id"])
        assertEquals("User.Read offline_access", fields["scope"])
        assertFalse(fields.keys.any { it.contains("secret", ignoreCase = true) })
    }

    @Test
    fun deviceTokenFormUsesTheOfficialDeviceGrant() {
        val fields = MicrosoftGraphDeviceOAuth.buildDeviceTokenForm(clientId, deviceCode).toFields()
        assertEquals(clientId, fields["client_id"])
        assertEquals(deviceCode, fields["device_code"])
        assertEquals("urn:ietf:params:oauth:grant-type:device_code", fields["grant_type"])
    }

    @Test
    fun parsesOfficialDeviceResponseAndRedactsPrivateDeviceCode() {
        val authorization = MicrosoftGraphDeviceOAuth.parseDeviceAuthorization(
            """{"device_code":"$deviceCode","user_code":"AB12CD34","verification_uri":"https://microsoft.com/devicelogin","expires_in":900,"interval":5}"""
        )
        assertEquals("AB12CD34", authorization.userCode)
        assertEquals(MicrosoftGraphDeviceOAuth.VERIFICATION_URI, authorization.verificationUri)
        assertEquals(900L, authorization.expiresInSeconds)
        assertEquals(5L, authorization.intervalSeconds)
        assertFalse(authorization.toString().contains(deviceCode))
        assertFalse(authorization.toString().contains("AB12CD34"))
    }

    @Test
    fun rejectsUntrustedVerificationUrlsAndInvalidPollingMetadata() {
        val unsafeUrl = """{"device_code":"$deviceCode","user_code":"AB12CD34","verification_uri":"https://attacker.example","expires_in":900,"interval":5}"""
        val invalidInterval = """{"device_code":"$deviceCode","user_code":"AB12CD34","verification_uri":"https://microsoft.com/devicelogin","expires_in":900,"interval":0}"""
        val excessiveExpiry = """{"device_code":"$deviceCode","user_code":"AB12CD34","verification_uri":"https://microsoft.com/devicelogin","expires_in":99999,"interval":5}"""
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.parseDeviceAuthorization(unsafeUrl) }.isFailure)
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.parseDeviceAuthorization(invalidInterval) }.isFailure)
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.parseDeviceAuthorization(excessiveExpiry) }.isFailure)
    }

    @Test
    fun mapsPendingSlowDownDeniedInvalidCodeAndExpiredResponses() {
        assertTrue(MicrosoftGraphDeviceOAuth.parseDevicePollResponse("""{"error":"authorization_pending"}""") is MicrosoftGraphDevicePollResult.AuthorizationPending)
        assertTrue(MicrosoftGraphDeviceOAuth.parseDevicePollResponse("""{"error":"slow_down"}""") is MicrosoftGraphDevicePollResult.SlowDown)
        assertTrue(MicrosoftGraphDeviceOAuth.parseDevicePollResponse("""{"error":"authorization_declined"}""") is MicrosoftGraphDevicePollResult.AuthorizationDeclined)
        assertTrue(MicrosoftGraphDeviceOAuth.parseDevicePollResponse("""{"error":"bad_verification_code"}""") is MicrosoftGraphDevicePollResult.BadVerificationCode)
        assertTrue(MicrosoftGraphDeviceOAuth.parseDevicePollResponse("""{"error":"expired_token"}""") is MicrosoftGraphDevicePollResult.Expired)
    }

    @Test
    fun successfulPollRequiresBearerUserReadAndRefreshCredentials() {
        val result = MicrosoftGraphDeviceOAuth.parseDevicePollResponse(
            """{"access_token":"access-secret-value","refresh_token":"refresh-secret-value","token_type":"Bearer","expires_in":3600,"scope":"User.Read offline_access"}"""
        )
        assertTrue(result is MicrosoftGraphDevicePollResult.Authorized)
        val tokens = (result as MicrosoftGraphDevicePollResult.Authorized).tokens
        assertEquals("Bearer", tokens.tokenType)
        assertEquals(3600L, tokens.expiresInSeconds)
        assertEquals(listOf("User.Read", "offline_access"), tokens.grantedScopes)
        assertFalse(tokens.toString().contains("access-secret-value"))
        assertFalse(tokens.toString().contains("refresh-secret-value"))

        val noRefresh = """{"access_token":"access","token_type":"Bearer","expires_in":3600,"scope":"User.Read"}"""
        val noUserRead = """{"access_token":"access","refresh_token":"refresh","token_type":"Bearer","expires_in":3600,"scope":"Mail.Read"}"""
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.parseDevicePollResponse(noRefresh) }.isFailure)
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.parseDevicePollResponse(noUserRead) }.isFailure)
    }

    @Test
    fun resolverRefreshWindowAndClientIdValidationAreBounded() {
        val now = 1_000_000L
        assertTrue(MicrosoftGraphOAuthAccessTokenResolver.shouldRefreshAccessToken(null, now))
        assertFalse(MicrosoftGraphOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_001L, now))
        assertTrue(MicrosoftGraphOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_000L, now))
        assertTrue(runCatching { MicrosoftGraphDeviceOAuth.buildDeviceCodeForm("not-a-guid") }.isFailure)
    }

    private fun okhttp3.FormBody.toFields(): Map<String, String> =
        (0 until size).associate { name(it) to value(it) }
}
