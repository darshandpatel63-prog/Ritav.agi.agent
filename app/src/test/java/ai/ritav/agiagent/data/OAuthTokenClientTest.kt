package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthTokenClientTest {

    @Test
    fun authorizationCodeFormUsesPkceAndNeverEmbedsClientSecret() {
        val verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-"
        val form = OAuthTokenClient.authorizationCodeForm(
            clientId = "ritav-mobile",
            redirectUri = "ai.ritav.agiagent:/oauth2redirect",
            authorizationCode = "single-use-code",
            codeVerifier = verifier
        )
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }

        assertEquals("authorization_code", fields["grant_type"])
        assertEquals("ritav-mobile", fields["client_id"])
        assertEquals("ai.ritav.agiagent:/oauth2redirect", fields["redirect_uri"])
        assertEquals("single-use-code", fields["code"])
        assertEquals(verifier, fields["code_verifier"])
        assertFalse(fields.containsKey("client_secret"))
    }

    @Test
    fun refreshFormUsesStoredRefreshTokenAndPublicClientId() {
        val form = OAuthTokenClient.refreshTokenForm(
            clientId = "ritav-mobile",
            refreshToken = "refresh-token-value",
            requestedScopes = listOf("profile", "read:projects")
        )
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }

        assertEquals("refresh_token", fields["grant_type"])
        assertEquals("ritav-mobile", fields["client_id"])
        assertEquals("refresh-token-value", fields["refresh_token"])
        assertEquals("profile read:projects", fields["scope"])
        assertFalse(fields.containsKey("client_secret"))
    }

    @Test
    fun parsesBearerTokenResponseWithoutExposingSecretsInStringOutput() {
        val tokens = OAuthTokenClient.parseTokenResponse(
            """{"access_token":"access-secret-value","refresh_token":"refresh-secret-value","token_type":"Bearer","expires_in":3600,"scope":"profile read:projects"}"""
        ).getOrThrow()

        assertEquals("Bearer", tokens.tokenType)
        assertEquals(3600L, tokens.expiresInSeconds)
        assertEquals(listOf("profile", "read:projects"), tokens.grantedScopes)
        assertFalse(tokens.toString().contains("access-secret-value"))
        assertFalse(tokens.toString().contains("refresh-secret-value"))
    }

    @Test
    fun parsesSlackPublicClientUserTokenWithoutExposingCredentials() {
        val tokens = OAuthTokenClient.parseTokenResponse(
            """{"access_token":"xoxp-user-token","refresh_token":"xoxe-refresh-token","token_type":"user","expires_in":43200,"scope":"chat:write,users:read"}"""
        ).getOrThrow()
        assertEquals("user", tokens.tokenType)
        assertEquals(43200L, tokens.expiresInSeconds)
        assertEquals(listOf("chat:write", "users:read"), tokens.grantedScopes)
        assertFalse(tokens.toString().contains("xoxp-user-token"))
        assertFalse(tokens.toString().contains("xoxe-refresh-token"))
    }

    @Test
    fun prefersNestedSlackUserTokenOverTopLevelBotToken() {
        val tokens = OAuthTokenClient.parseTokenResponse(
            """{
              "ok": true,
              "access_token": "xoxb-bot-token",
              "token_type": "bot",
              "expires_in": 43200,
              "refresh_token": "xoxe-bot-refresh",
              "authed_user": {
                "id": "U12345",
                "scope": "chat:write,users:read",
                "access_token": "xoxp-user-token",
                "token_type": "user",
                "expires_in": 43200,
                "refresh_token": "xoxe-user-refresh"
              }
            }"""
        ).getOrThrow()
        assertEquals("user", tokens.tokenType)
        assertEquals("xoxp-user-token", tokens.accessToken)
        assertEquals("xoxe-user-refresh", tokens.refreshToken)
        assertEquals(listOf("chat:write", "users:read"), tokens.grantedScopes)
        assertFalse(tokens.toString().contains("xoxp-user-token"))
        assertFalse(tokens.toString().contains("xoxb-bot-token"))
    }

    @Test
    fun acceptsRefreshResponseThatOmitsRotatedRefreshToken() {
        val tokens = OAuthTokenClient.parseTokenResponse(
            """{"access_token":"new-access-token","token_type":"bearer","expires_in":"1800"}"""
        ).getOrThrow()

        assertEquals("Bearer", tokens.tokenType)
        assertNull(tokens.refreshToken)
        assertEquals(1800L, tokens.expiresInSeconds)
    }

    @Test
    fun rejectsMissingAccessTokenUnsupportedTokenTypeAndInvalidExpiry() {
        assertTrue(OAuthTokenClient.parseTokenResponse("""{"token_type":"Bearer"}""").isFailure)
        assertTrue(OAuthTokenClient.parseTokenResponse("""{"access_token":"access-token","token_type":"MAC"}""").isFailure)
        assertTrue(OAuthTokenClient.parseTokenResponse("""{"access_token":"xoxb-token","token_type":"bot"}""").isFailure)
        assertTrue(OAuthTokenClient.parseTokenResponse("""{"access_token":"access-token","token_type":"Bearer","expires_in":-1}""").isFailure)
    }

    @Test
    fun invalidGrantAndRevokedRefreshErrorsAreClassifiedWithoutExposingProviderBodies() {
        val invalidGrant = OAuthTokenClient.parseTokenResponse("""{"error":"invalid_grant","error_description":"refresh token was revoked"}""")
        assertTrue(invalidGrant.exceptionOrNull() is OAuthReauthorizationRequiredException)
        val invalidRefresh = OAuthTokenClient.parseTokenResponse("""{"error":"invalid_refresh_token"}""")
        assertTrue(invalidRefresh.exceptionOrNull() is OAuthReauthorizationRequiredException)
        val invalidClient = OAuthTokenClient.parseTokenResponse("""{"error":"invalid_client"}""")
        assertFalse(invalidClient.exceptionOrNull() is OAuthReauthorizationRequiredException)
        assertFalse(invalidGrant.exceptionOrNull()?.message.orEmpty().contains("refresh token was revoked"))
    }

    @Test
    fun tokenEndpointRequiresPublicHttpsWithoutEmbeddedCredentials() {
        assertTrue(OAuthTokenClient.validateTokenEndpoint("https://identity.example.com/oauth/token").isSuccess)
        assertTrue(OAuthTokenClient.validateTokenEndpoint("http://identity.example.com/token").isFailure)
        assertTrue(OAuthTokenClient.validateTokenEndpoint("https://user:pass@identity.example.com/token").isFailure)
        assertTrue(OAuthTokenClient.validateTokenEndpoint("https://127.0.0.1/token").isFailure)
        assertTrue(OAuthTokenClient.validateTokenEndpoint("https://identity.example.com/token?access_token=x").isFailure)
    }

    @Test
    fun rejectsControlCharactersAndMalformedConnectorIds() {
        assertTrue(runCatching {
            OAuthTokenClient.authorizationCodeForm(
                "bad\nclient",
                "ai.ritav.agiagent:/oauth2redirect",
                "one-time-code",
                "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-"
            )
        }.isFailure)
        assertTrue(runCatching { OAuthTokenVault.accessKey("../other-project") }.isFailure)
    }
}
