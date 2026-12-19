package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubDeviceOAuthTest {

    @Test
    fun defaultScopesAreLeastPrivilegeAndRequestHasNoConfidentialCredentialField() {
        val scopes = GitHubDeviceOAuth.defaultScopes()
        assertEquals(listOf("read:user", "offline_access"), scopes.map { it.wireValue })
        val form = GitHubDeviceOAuth.buildDeviceCodeForm("ritav-public-client", scopes)
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
        assertEquals("ritav-public-client", fields["client_id"])
        assertEquals("read:user offline_access", fields["scope"])
        assertFalse(fields.keys.any { it.contains("secret", ignoreCase = true) })
    }

    @Test
    fun deviceTokenFormUsesOfficialGrantType() {
        val deviceCode = "1234567890123456789012345678901234567890"
        val form = GitHubDeviceOAuth.buildDeviceTokenForm("ritav-public-client", deviceCode)
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
        assertEquals("ritav-public-client", fields["client_id"])
        assertEquals(deviceCode, fields["device_code"])
        assertEquals("urn:ietf:params:oauth:grant-type:device_code", fields["grant_type"])
    }

    @Test
    fun parsesValidDeviceCodeAndRedactsDeviceCredentialFromToString() {
        val deviceCode = "1234567890123456789012345678901234567890"
        val authorization = GitHubDeviceOAuth.parseDeviceAuthorization(
            """{"device_code":"$deviceCode","user_code":"WDJB-MJHT","verification_uri":"https://github.com/login/device","expires_in":900,"interval":5}"""
        )
        assertEquals("WDJB-MJHT", authorization.userCode)
        assertEquals(GitHubDeviceOAuth.VERIFICATION_URI, authorization.verificationUri)
        assertEquals(900L, authorization.expiresInSeconds)
        assertEquals(5L, authorization.intervalSeconds)
        assertFalse(authorization.toString().contains(deviceCode))
    }

    @Test
    fun rejectsUntrustedVerificationUrlsAndInvalidPollingMetadata() {
        val unsafe = """{"device_code":"1234567890123456789012345678901234567890","user_code":"WDJB-MJHT","verification_uri":"https://attacker.example","expires_in":900,"interval":5}"""
        val invalidInterval = """{"device_code":"1234567890123456789012345678901234567890","user_code":"WDJB-MJHT","verification_uri":"https://github.com/login/device","expires_in":900,"interval":0}"""
        assertTrue(runCatching { GitHubDeviceOAuth.parseDeviceAuthorization(unsafe) }.isFailure)
        assertTrue(runCatching { GitHubDeviceOAuth.parseDeviceAuthorization(invalidInterval) }.isFailure)
    }

    @Test
    fun mapsPendingSlowDownDeniedAndExpiredStates() {
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"authorization_pending"}""") is GitHubDevicePollResult.AuthorizationPending)
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"slow_down"}""") is GitHubDevicePollResult.SlowDown)
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"access_denied"}""") is GitHubDevicePollResult.AccessDenied)
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"expired_token"}""") is GitHubDevicePollResult.Expired)
    }

    @Test
    fun mapsSuccessfulDevicePollToRedactedBearerTokens() {
        val result = GitHubDeviceOAuth.parseDevicePollResponse(
            """{"access_token":"access-secret-value","refresh_token":"refresh-secret-value","token_type":"bearer","expires_in":28800,"refresh_token_expires_in":15897600,"scope":"read:user,repo"}"""
        )
        assertTrue(result is GitHubDevicePollResult.Authorized)
        val tokens = (result as GitHubDevicePollResult.Authorized).tokens
        assertEquals("Bearer", tokens.tokenType)
        assertEquals(28800L, tokens.expiresInSeconds)
        assertEquals(15897600L, tokens.refreshTokenExpiresInSeconds)
        assertEquals(listOf("read:user", "repo"), tokens.grantedScopes)
        assertFalse(tokens.toString().contains("access-secret-value"))
        assertFalse(tokens.toString().contains("refresh-secret-value"))
    }

    @Test
    fun deviceFlowParserAcceptsBothDocumentedExpiryErrorSpellings() {
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"expired_token"}""") is GitHubDevicePollResult.Expired)
        assertTrue(GitHubDeviceOAuth.parseDevicePollResponse("""{"error":"token_expired"}""") is GitHubDevicePollResult.Expired)
    }

    @Test
    fun accessTokenRefreshPolicyUsesTheOneMinuteEarlyWindow() {
        val now = 1_000_000L
        assertTrue(GitHubOAuthAccessTokenResolver.shouldRefreshAccessToken(null, now))
        assertFalse(GitHubOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_001L, now))
        assertTrue(GitHubOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_000L, now))
        assertTrue(GitHubOAuthAccessTokenResolver.shouldRefreshAccessToken(now - 1L, now))
    }

    @Test
    fun expiredRefreshCredentialsAreRejectedBeforeNetworkRefresh() {
        val now = 1_000_000L
        assertFalse(GitHubOAuthAccessTokenResolver.isRefreshTokenExpired(null, now))
        assertFalse(GitHubOAuthAccessTokenResolver.isRefreshTokenExpired(now + 1L, now))
        assertTrue(GitHubOAuthAccessTokenResolver.isRefreshTokenExpired(now, now))
        assertTrue(GitHubOAuthAccessTokenResolver.isRefreshTokenExpired(now - 1L, now))
    }

    @Test
    fun refusesEmptyDuplicateScopesAndMalformedClientIds() {
        assertTrue(runCatching { GitHubDeviceOAuth.buildDeviceCodeForm("client", emptyList()) }.isFailure)
        assertTrue(runCatching {
            GitHubDeviceOAuth.buildDeviceCodeForm(
                "client",
                listOf(GitHubOAuthScope.READ_USER, GitHubOAuthScope.READ_USER)
            )
        }.isFailure)
        assertTrue(runCatching {
            GitHubDeviceOAuth.buildDeviceCodeForm("bad\nclient", GitHubDeviceOAuth.defaultScopes())
        }.isFailure)
    }
    @Test
    fun queuedResolverUsesElapsedLockWaitAndSaturatesEpochOverflow() {
        assertEquals(
            12_500L,
            OAuthAccessTokenResolverSupport.epochMillisAfterLockWait(
                requestEpochMs = 10_000L,
                lockWaitStartedAtNanos = 1_000_000_000L,
                nowNanos = 3_500_000_000L
            )
        )
        assertEquals(
            Long.MAX_VALUE,
            OAuthAccessTokenResolverSupport.epochMillisAfterLockWait(
                requestEpochMs = Long.MAX_VALUE - 500L,
                lockWaitStartedAtNanos = 1_000L,
                nowNanos = 1_000_000_001L
            )
        )
        assertEquals(
            10_000L,
            OAuthAccessTokenResolverSupport.epochMillisAfterLockWait(
                requestEpochMs = 10_000L,
                lockWaitStartedAtNanos = 2_000L,
                nowNanos = 1_000L
            )
        )
    }

    @Test
    fun accessTokenFallbackRequiresKnownFutureExpiry() {
        assertTrue(OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(1_001L, 1_000L))
        assertFalse(OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(1_000L, 1_000L))
        assertFalse(OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(999L, 1_000L))
        assertFalse(OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(null, 1_000L))
    }

    @Test
    fun oauthGrantSnapshotRedactsStoredCredentials() {
        val snapshot = OAuthTokenVaultSnapshot(
            accessToken = "access-secret-value",
            refreshToken = "refresh-secret-value",
            accessExpiryValue = "123456789",
            refreshExpiryValue = "987654321",
            accountFingerprint = "v1:" + "a".repeat(64)
        )
        assertFalse(snapshot.toString().contains("access-secret-value"))
        assertFalse(snapshot.toString().contains("refresh-secret-value"))
        assertFalse(snapshot.toString().contains("123456789"))
        assertFalse(snapshot.toString().contains("987654321"))
        assertFalse(snapshot.toString().contains("v1:"))
    }

}
