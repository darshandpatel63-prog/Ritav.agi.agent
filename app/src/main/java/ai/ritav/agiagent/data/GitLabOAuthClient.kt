package ai.ritav.agiagent.data

/**
 * GitLab.com Authorization Code + PKCE for Android public clients.
 * The owner supplies the public Application ID. Ritav never accepts or embeds a client secret.
 */
enum class GitLabOAuthScope(val wireValue: String, val label: String) {
    READ_USER("read_user", "Read profile"),
    READ_API("read_api", "Read GitLab API"),
    READ_REPOSITORY("read_repository", "Read private repositories")
}

object GitLabOAuthClient {
    const val AUTHORIZATION_ENDPOINT = "https://gitlab.com/oauth/authorize"
    const val TOKEN_ENDPOINT = "https://gitlab.com/oauth/token"
    const val REDIRECT_URI = "ai.ritav.agiagent:/oauth/gitlab"

    fun defaultScopes(): List<GitLabOAuthScope> =
        listOf(GitLabOAuthScope.READ_USER, GitLabOAuthScope.READ_API)

    fun createAuthorizationSession(
        clientId: String,
        scopes: List<GitLabOAuthScope>
    ): Result<OAuthPkceSession> {
        if (scopes.isEmpty() || scopes.distinct().size != scopes.size) {
            return Result.failure(IllegalArgumentException("Select at least one unique GitLab OAuth scope."))
        }
        if (GitLabOAuthScope.READ_USER !in scopes) {
            return Result.failure(IllegalArgumentException(
                "GitLab read_user is required to verify the signed-in account safely."
            ))
        }
        return OAuthPkce.createAuthorizationSession(
            authorizationEndpoint = AUTHORIZATION_ENDPOINT,
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            scopes = scopes.map { it.wireValue },
            scopeParameterName = "scope"
        )
    }

    suspend fun exchangeAuthorizationCode(
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String
    ): Result<OAuthTokenSet> {
        if (!validateRedirectUri(redirectUri)) {
            return Result.failure(IllegalArgumentException("GitLab redirect URI does not match Ritav's registered mobile callback."))
        }
        return OAuthTokenClient.exchangeAuthorizationCode(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            authorizationCode = authorizationCode,
            codeVerifier = codeVerifier
        ).mapCatching(::requireExpiringBearerToken)
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<OAuthTokenSet> =
        OAuthTokenClient.refreshAccessToken(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            refreshToken = refreshToken,
            requestedScopes = emptyList(),
            redirectUri = REDIRECT_URI
        ).mapCatching(::requireExpiringBearerToken)

    fun validateRedirectUri(rawUri: String): Boolean = rawUri == REDIRECT_URI

    private fun requireExpiringBearerToken(tokens: OAuthTokenSet): OAuthTokenSet {
        require(tokens.tokenType == "Bearer") {
            "GitLab returned an unsupported token type. Reconnect the account."
        }
        require(tokens.expiresInSeconds != null) {
            "GitLab did not return an access-token expiry. The token was not saved."
        }
        return tokens
    }
}
