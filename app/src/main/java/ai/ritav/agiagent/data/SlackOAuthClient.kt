package ai.ritav.agiagent.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets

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

    /**
     * Slack auth.revoke revokes one access token, not the workspace app installation.
     * Require both response flags before Ritav removes the local rotating credentials.
     */
    internal fun parseAccessTokenRevocationResponse(rawJson: String): Result<Unit> = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= 16 * 1024) {
            "Slack revocation response exceeds the configured size limit."
        }
        val response = Json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Slack revocation response is not a JSON object.")
        val ok = response["ok"]?.jsonPrimitive?.booleanOrNull == true
        val revoked = response["revoked"]?.jsonPrimitive?.booleanOrNull == true
        require(ok && revoked) {
            "Slack did not confirm revocation of the current access token. Local credentials were kept."
        }
    }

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
