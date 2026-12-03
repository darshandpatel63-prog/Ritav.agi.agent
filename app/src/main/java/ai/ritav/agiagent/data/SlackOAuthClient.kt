package ai.ritav.agiagent.data

enum class SlackOAuthScope(val wireValue: String, val label: String) {
    CHAT_WRITE("chat:write", "Send messages"),
    USERS_READ("users:read", "Read member profiles"),
    CHANNELS_READ("channels:read", "List channels"),
    CHANNELS_HISTORY("channels:history", "Read channel messages")
}

/**
 * Slack mobile/public-client OAuth. The owner must enable PKCE, register the
 * exact custom URI and request User Token Scopes. Custom-scheme redirects cannot
 * receive bot scopes. No confidential client secret is accepted or embedded.
 */
object SlackOAuthClient {
    const val AUTHORIZATION_ENDPOINT = "https://slack.com/oauth/v2/authorize"
    const val TOKEN_ENDPOINT = "https://slack.com/api/oauth.v2.access"
    const val REDIRECT_URI = "ai.ritav.agiagent:/oauth/slack"
    const val REFRESH_TOKEN_LIFETIME_SECONDS = 2_592_000L

    fun createAuthorizationSession(clientId: String, scopes: List<SlackOAuthScope>): Result<OAuthPkceSession> {
        if (scopes.isEmpty() || scopes.distinct().size != scopes.size) {
            return Result.failure(IllegalArgumentException("Select at least one unique Slack user scope."))
        }
        return OAuthPkce.createAuthorizationSession(
            authorizationEndpoint = AUTHORIZATION_ENDPOINT,
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            scopes = scopes.map { it.wireValue },
            scopeParameterName = "user_scope"
        )
    }

    suspend fun exchangeAuthorizationCode(
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String
    ): Result<OAuthTokenSet> {
        if (redirectUri != REDIRECT_URI) {
            return Result.failure(IllegalArgumentException("Slack redirect URI does not match Ritav's registered mobile callback."))
        }
        return OAuthTokenClient.exchangeAuthorizationCode(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            authorizationCode = authorizationCode,
            codeVerifier = codeVerifier
        ).mapCatching(::requireRotatingUserToken)
    }

    suspend fun refreshAccessToken(clientId: String, refreshToken: String): Result<OAuthTokenSet> =
        OAuthTokenClient.refreshAccessToken(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            refreshToken = refreshToken,
            requestedScopes = emptyList()
        ).mapCatching(::requireRotatingUserToken)

    fun validateRedirectUri(rawUri: String): Boolean = rawUri == REDIRECT_URI

    private fun requireRotatingUserToken(tokens: OAuthTokenSet): OAuthTokenSet {
        require(tokens.tokenType == "user") {
            "Slack returned a non-user token. Mobile OAuth requires user scopes only; bot scopes are not supported."
        }
        require(tokens.expiresInSeconds != null && tokens.refreshToken != null) {
            "Slack did not return a rotating user token. Check that PKCE is enabled and the custom redirect URI is registered."
        }
        return OAuthTokenSet(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            tokenType = "user",
            expiresInSeconds = tokens.expiresInSeconds,
            refreshTokenExpiresInSeconds = tokens.refreshTokenExpiresInSeconds ?: REFRESH_TOKEN_LIFETIME_SECONDS,
            grantedScopes = tokens.grantedScopes
        )
    }
}
