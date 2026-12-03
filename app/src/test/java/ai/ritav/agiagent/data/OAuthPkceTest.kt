package ai.ritav.agiagent.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthPkceTest {

    private val redirectUri = "ai.ritav.agiagent:/oauth2redirect"

    @Test
    fun createsAuthorizationCodeRequestWithS256AndFreshState() {
        val first = OAuthPkce.createAuthorizationSession(
            authorizationEndpoint = "https://identity.example.com/authorize",
            clientId = "ritav-mobile",
            redirectUri = redirectUri,
            scopes = listOf("profile", "read:projects")
        ).getOrThrow()
        val second = OAuthPkce.createAuthorizationSession(
            authorizationEndpoint = "https://identity.example.com/authorize",
            clientId = "ritav-mobile",
            redirectUri = redirectUri,
            scopes = listOf("profile", "read:projects")
        ).getOrThrow()

        assertEquals(43, first.state.length)
        assertEquals(43, first.codeVerifier.length)
        assertEquals(first.codeChallenge, OAuthPkce.codeChallengeS256(first.codeVerifier))
        assertFalse(first.state == second.state)
        assertFalse(first.codeVerifier == second.codeVerifier)

        val url = first.authorizationUrl.toHttpUrlOrNull()!!
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals("ritav-mobile", url.queryParameter("client_id"))
        assertEquals(redirectUri, url.queryParameter("redirect_uri"))
        assertEquals("profile read:projects", url.queryParameter("scope"))
        assertEquals(first.state, url.queryParameter("state"))
        assertEquals(first.codeChallenge, url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
    }

    @Test
    fun supportsSlackUserScopeParameterWithoutAddingBotScope() {
        val session = OAuthPkce.createAuthorizationSession(
            authorizationEndpoint = "https://slack.com/oauth/v2/authorize",
            clientId = "123.456",
            redirectUri = "ai.ritav.agiagent:/oauth/slack",
            scopes = listOf("chat:write", "users:read"),
            scopeParameterName = "user_scope"
        ).getOrThrow()
        val url = session.authorizationUrl.toHttpUrlOrNull()!!
        assertEquals("chat:write users:read", url.queryParameter("user_scope"))
        assertEquals(null, url.queryParameter("scope"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertTrue(OAuthPkce.validateCallback(
            "ai.ritav.agiagent:/oauth/slack?code=sample&state=${session.state}",
            "ai.ritav.agiagent:/oauth/slack",
            session.state
        ) is OAuthCallbackResult.Authorized)
    }

    @Test
    fun acceptsOnlyMatchingRedirectAndState() {
        val session = session()
        val callback = "$redirectUri?code=one-time-code&state=${session.state}"

        val result = OAuthPkce.validateCallback(callback, redirectUri, session.state)

        assertTrue(result is OAuthCallbackResult.Authorized)
        assertEquals("one-time-code", (result as OAuthCallbackResult.Authorized).authorizationCode)
    }

    @Test
    fun rejectsMismatchedStateAndRedirect() {
        val session = session()
        val badState = "$redirectUri?code=one-time-code&state=wrong"
        val badRedirect = "ai.attacker.app:/oauth2redirect?code=one-time-code&state=${session.state}"

        assertTrue(OAuthPkce.validateCallback(badState, redirectUri, session.state) is OAuthCallbackResult.Rejected)
        assertTrue(OAuthPkce.validateCallback(badRedirect, redirectUri, session.state) is OAuthCallbackResult.Rejected)
    }

    @Test
    fun rejectsDuplicateStateAndAmbiguousCodeParameters() {
        val session = session()
        val duplicateState = "$redirectUri?code=one-time-code&state=${session.state}&state=${session.state}"
        val duplicateCode = "$redirectUri?code=one&code=two&state=${session.state}"

        assertTrue(OAuthPkce.validateCallback(duplicateState, redirectUri, session.state) is OAuthCallbackResult.Rejected)
        assertTrue(OAuthPkce.validateCallback(duplicateCode, redirectUri, session.state) is OAuthCallbackResult.Rejected)
    }

    @Test
    fun providerDenialIsNotReportedAsAuthorizationSuccess() {
        val session = session()
        val callback = "$redirectUri?error=access_denied&state=${session.state}"

        val result = OAuthPkce.validateCallback(callback, redirectUri, session.state)

        assertTrue(result is OAuthCallbackResult.Denied)
        assertEquals("access_denied", (result as OAuthCallbackResult.Denied).errorCode)
    }

    @Test
    fun refusesInsecureOrConflictingAuthorizationEndpoints() {
        val insecure = OAuthPkce.createAuthorizationSession(
            "http://identity.example.com/authorize", "client", redirectUri, listOf("profile")
        )
        val conflicting = OAuthPkce.createAuthorizationSession(
            "https://identity.example.com/authorize?state=attacker",
            "client",
            redirectUri,
            listOf("profile")
        )

        assertTrue(insecure.isFailure)
        assertTrue(conflicting.isFailure)
    }

    @Test
    fun rejectsUnsafeRedirectSchemesAndMalformedVerifiers() {
        val unsafeRedirect = OAuthPkce.createAuthorizationSession(
            "https://identity.example.com/authorize",
            "client",
            "javascript:/oauth",
            listOf("profile")
        )

        assertTrue(unsafeRedirect.isFailure)
        assertTrue(runCatching { OAuthPkce.codeChallengeS256("too-short") }.isFailure)
    }

    private fun session(): OAuthPkceSession = OAuthPkce.createAuthorizationSession(
        authorizationEndpoint = "https://identity.example.com/authorize",
        clientId = "ritav-mobile",
        redirectUri = redirectUri,
        scopes = listOf("profile")
    ).getOrThrow()
}
