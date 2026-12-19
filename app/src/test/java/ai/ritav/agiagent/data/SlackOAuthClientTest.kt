package ai.ritav.agiagent.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlackOAuthClientTest {
    @Test
    fun createsPkceAuthorizationWithSlackUserScopesAndNoBotScopes() {
        val session = SlackOAuthClient.createAuthorizationSession(
            "123.456",
            listOf(SlackOAuthScope.CHAT_WRITE, SlackOAuthScope.USERS_READ)
        ).getOrThrow()
        val url = session.authorizationUrl.toHttpUrlOrNull()!!
        assertEquals("chat:write users:read", url.queryParameter("user_scope"))
        assertEquals(null, url.queryParameter("scope"))
        assertEquals(SlackOAuthClient.REDIRECT_URI, url.queryParameter("redirect_uri"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertFalse(session.authorizationUrl.contains("client_secret"))
    }

    @Test
    fun refusesEmptyDuplicateScopesAndUnregisteredRedirect() {
        assertTrue(SlackOAuthClient.createAuthorizationSession("123.456", emptyList()).isFailure)
        assertTrue(SlackOAuthClient.createAuthorizationSession(
            "123.456",
            listOf(SlackOAuthScope.CHAT_WRITE, SlackOAuthScope.CHAT_WRITE)
        ).isFailure)
        assertFalse(SlackOAuthClient.validateRedirectUri("https://attacker.example/callback"))
    }

    @Test
    fun acceptsOnlySlackConfirmationThatTheAccessTokenWasActuallyRevoked() {
        assertTrue(
            SlackOAuthClient.parseAccessTokenRevocationResponse(
                """{"ok":true,"revoked":true}"""
            ).isSuccess
        )
        assertTrue(
            SlackOAuthClient.parseAccessTokenRevocationResponse(
                """{"ok":true,"revoked":false}"""
            ).isFailure
        )
        assertTrue(
            SlackOAuthClient.parseAccessTokenRevocationResponse(
                """{"ok":false,"error":"invalid_auth"}"""
            ).isFailure
        )
        assertTrue(SlackOAuthClient.parseAccessTokenRevocationResponse("{}").isFailure)
        assertTrue(SlackOAuthClient.parseAccessTokenRevocationResponse("not-json").isFailure)
    }

    @Test
    fun rejectsOversizedSlackRevocationResponses() {
        assertTrue(
            SlackOAuthClient.parseAccessTokenRevocationResponse(" ".repeat(16 * 1024 + 1)).isFailure
        )
    }

    @Test
    fun unknownAccessTokenExpiryRequiresRefreshBeforeUse() {
        val now = 1_000_000L
        assertTrue(SlackOAuthAccessTokenResolver.shouldRefreshAccessToken(null, now))
        assertFalse(SlackOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_001L, now))
        assertTrue(SlackOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_000L, now))
        assertTrue(SlackOAuthAccessTokenResolver.shouldRefreshAccessToken(now - 1L, now))
    }

    @Test
    fun recordsSlackThirtyDayRefreshTokenLifetime() {
        assertEquals(2_592_000L, SlackOAuthClient.REFRESH_TOKEN_LIFETIME_SECONDS)
    }
}
