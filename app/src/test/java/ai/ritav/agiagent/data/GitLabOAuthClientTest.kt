package ai.ritav.agiagent.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitLabOAuthClientTest {
    @Test
    fun createsPkceAuthorizationWithOnlySelectedReadScopes() {
        val session = GitLabOAuthClient.createAuthorizationSession(
            "gitlab-public-client",
            listOf(GitLabOAuthScope.READ_USER, GitLabOAuthScope.READ_API)
        ).getOrThrow()
        val url = session.authorizationUrl.toHttpUrlOrNull()!!
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals("gitlab-public-client", url.queryParameter("client_id"))
        assertEquals(GitLabOAuthClient.REDIRECT_URI, url.queryParameter("redirect_uri"))
        assertEquals("read_user read_api", url.queryParameter("scope"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertFalse(session.authorizationUrl.contains("client_secret"))
        assertFalse(session.authorizationUrl.contains("scope=api"))
    }

    @Test
    fun requiresReadUserScopeForAccountIdentityVerification() {
        assertTrue(GitLabOAuthClient.createAuthorizationSession(
            "gitlab-public-client",
            listOf(GitLabOAuthScope.READ_API)
        ).isFailure)
        assertTrue(GitLabOAuthClient.createAuthorizationSession(
            "gitlab-public-client",
            listOf(GitLabOAuthScope.READ_USER)
        ).isSuccess)
    }

    @Test
    fun refusesEmptyDuplicateScopesAndUnregisteredRedirect() {
        assertTrue(GitLabOAuthClient.createAuthorizationSession("client", emptyList()).isFailure)
        assertTrue(GitLabOAuthClient.createAuthorizationSession(
            "client",
            listOf(GitLabOAuthScope.READ_API, GitLabOAuthScope.READ_API)
        ).isFailure)
        assertFalse(GitLabOAuthClient.validateRedirectUri("https://attacker.example/callback"))
    }

    @Test
    fun refreshFormIncludesTheOriginalRedirectUriWithoutAClientSecret() {
        val form = OAuthTokenClient.refreshTokenForm(
            clientId = "gitlab-public-client",
            refreshToken = "refresh-token-value",
            requestedScopes = emptyList(),
            redirectUri = GitLabOAuthClient.REDIRECT_URI
        )
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
        assertEquals("refresh_token", fields["grant_type"])
        assertEquals("gitlab-public-client", fields["client_id"])
        assertEquals("refresh-token-value", fields["refresh_token"])
        assertEquals(GitLabOAuthClient.REDIRECT_URI, fields["redirect_uri"])
        assertFalse(fields.keys.any { it.contains("secret", ignoreCase = true) })
    }

    @Test
    fun usesAOneMinuteEarlyRefreshWindowAndRejectsExpiredAccessTokens() {
        val now = 1_000_000L
        assertTrue(GitLabOAuthAccessTokenResolver.shouldRefreshAccessToken(null, now))
        assertFalse(GitLabOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_001L, now))
        assertTrue(GitLabOAuthAccessTokenResolver.shouldRefreshAccessToken(now + 60_000L, now))
        assertTrue(GitLabOAuthAccessTokenResolver.shouldRefreshAccessToken(now - 1L, now))
        assertFalse(GitLabOAuthAccessTokenResolver.isAccessTokenExpired(now + 1L, now))
        assertTrue(GitLabOAuthAccessTokenResolver.isAccessTokenExpired(now, now))
        assertTrue(GitLabOAuthAccessTokenResolver.isAccessTokenExpired(null, now))
    }
}
