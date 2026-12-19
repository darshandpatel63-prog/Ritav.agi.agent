package ai.ritav.agiagent.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Short-lived OAuth 2.0 Authorization Code + PKCE request material.
 *
 * Keep this object in memory only. In particular, never log [state], [codeVerifier],
 * or [authorizationUrl]. The verifier is needed only by the token exchange that
 * follows a validated callback.
 */
class OAuthPkceSession internal constructor(
    val authorizationUrl: String,
    val state: String,
    val codeVerifier: String,
    val codeChallenge: String,
    internal val createdAtEpochMs: Long = System.currentTimeMillis()
) {
    internal fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        nowEpochMs < createdAtEpochMs || nowEpochMs - createdAtEpochMs >= 10 * 60 * 1000L

    override fun toString(): String =
        "OAuthPkceSession(authorizationUrl=<redacted>, state=<redacted>, codeVerifier=<redacted>, codeChallenge=<redacted>)"
}

/**
 * Result of validating a provider redirect against the registered redirect URI
 * and the state generated for the pending authorization request.
 */
sealed interface OAuthCallbackResult {
    class Authorized(val authorizationCode: String) : OAuthCallbackResult {
        override fun toString(): String = "Authorized(authorizationCode=<redacted>)"
    }

    data class Denied(val errorCode: String) : OAuthCallbackResult

    data class Rejected(val reason: String) : OAuthCallbackResult
}

/**
 * Provider-neutral OAuth 2.0 Authorization Code + PKCE (S256) primitives.
 *
 * This object deliberately does not perform token exchange, refresh, persistence,
 * browser launching, or provider registration. Those operations must be wired to
 * a provider-specific consent flow and the Keystore vault separately.
 */
object OAuthPkce {
    private const val RANDOM_BYTES = 32
    private const val MAX_CLIENT_ID_LENGTH = 512
    private const val MAX_SCOPE_COUNT = 100
    private const val MAX_SCOPE_LENGTH = 256
    private const val MAX_CALLBACK_QUERY_LENGTH = 8192
    private const val MAX_AUTHORIZATION_CODE_LENGTH = 4096
    private val reservedAuthorizationParameters = setOf(
        "response_type",
        "client_id",
        "redirect_uri",
        "scope",
        "user_scope",
        "state",
        "code_challenge",
        "code_challenge_method"
    )
    private val forbiddenRedirectSchemes = setOf(
        "http", "file", "content", "javascript", "data", "intent", "ftp"
    )

    /**
     * Builds an HTTPS authorization URL with fresh 256-bit state and verifier
     * values. Provider-specific client IDs, redirect URIs and scopes must be
     * registered and consented to by the owner before this is called.
     */
    fun createAuthorizationSession(
        authorizationEndpoint: String,
        clientId: String,
        redirectUri: String,
        scopes: List<String>,
        random: SecureRandom = SecureRandom(),
        scopeParameterName: String = "scope"
    ): Result<OAuthPkceSession> = runCatching {
        require(clientId.isNotBlank() && clientId.length <= MAX_CLIENT_ID_LENGTH &&
            clientId.none { it.isWhitespace() || it.isISOControl() }) {
            "OAuth client ID is invalid."
        }

        val endpoint = authorizationEndpoint.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("OAuth authorization endpoint is malformed.")
        require(endpoint.scheme == "https" && endpoint.username.isEmpty() &&
            endpoint.password.isEmpty() && endpoint.fragment == null) {
            "OAuth authorization endpoint must be HTTPS without embedded credentials or a fragment."
        }
        require(endpoint.queryParameterNames.none { it.lowercase() in reservedAuthorizationParameters }) {
            "OAuth authorization endpoint already contains a reserved authorization parameter."
        }

        validateRegisteredRedirectUri(redirectUri)
        require(scopeParameterName in setOf("scope", "user_scope")) {
            "OAuth scope parameter name is not supported."
        }
        require(scopes.size <= MAX_SCOPE_COUNT &&
            scopes.all { scope ->
                scope.isNotBlank() && scope.length <= MAX_SCOPE_LENGTH &&
                    scope.all { it in '!'..'~' && it != '"' && it != '\\' }
            } &&
            scopes.distinct().size == scopes.size) {
            "OAuth scopes must be unique, printable, non-empty tokens."
        }

        val verifierBytes = ByteArray(RANDOM_BYTES).also(random::nextBytes)
        val stateBytes = ByteArray(RANDOM_BYTES).also(random::nextBytes)
        val verifier = base64Url(verifierBytes)
        val state = base64Url(stateBytes)
        val challenge = codeChallengeS256(verifier)

        val authorizationUrl = endpoint.newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("redirect_uri", redirectUri)
            .apply {
                if (scopes.isNotEmpty()) addQueryParameter(scopeParameterName, scopes.joinToString(" "))
            }
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .build()
            .toString()

        OAuthPkceSession(
            authorizationUrl = authorizationUrl,
            state = state,
            codeVerifier = verifier,
            codeChallenge = challenge
        )
    }

    /**
     * RFC 7636 S256 challenge. The verifier must be 43–128 unreserved ASCII
     * characters; generated sessions use a fresh 43-character value.
     */
    fun codeChallengeS256(codeVerifier: String): String {
        require(codeVerifier.length in 43..128 &&
            codeVerifier.all {
                it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' ||
                    it == '-' || it == '.' || it == '_' || it == '~'
            }) {
            "OAuth PKCE code verifier must be 43–128 unreserved characters."
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return base64Url(digest)
    }

    /**
     * Validates the exact registered redirect URI and constant-time state match.
     * Duplicate state/code/error parameters, missing values, fragments and
     * provider error callbacks are never treated as successful authorization.
     */
    fun validateCallback(
        callbackUri: String,
        registeredRedirectUri: String,
        expectedState: String
    ): OAuthCallbackResult {
        val expected = runCatching { validateRegisteredRedirectUri(registeredRedirectUri) }.getOrNull()
            ?: return OAuthCallbackResult.Rejected("Registered OAuth redirect URI is invalid.")
        val actual = runCatching { URI(callbackUri) }.getOrNull()
            ?: return OAuthCallbackResult.Rejected("OAuth callback URI is malformed.")

        if (!matchesRedirect(expected, actual) || actual.rawFragment != null ||
            actual.rawUserInfo != null || actual.rawQuery.isNullOrBlank() ||
            actual.rawQuery.length > MAX_CALLBACK_QUERY_LENGTH
        ) {
            return OAuthCallbackResult.Rejected("OAuth callback does not match the registered redirect URI.")
        }

        if (!expectedState.matches(Regex("^[A-Za-z0-9_-]{43}$"))) {
            return OAuthCallbackResult.Rejected("Pending OAuth state is invalid.")
        }

        val query = runCatching { parseQuery(actual.rawQuery) }.getOrNull()
            ?: return OAuthCallbackResult.Rejected("OAuth callback query is malformed.")
        val states = query["state"].orEmpty()
        if (states.size != 1 || !constantTimeEquals(states.single(), expectedState)) {
            return OAuthCallbackResult.Rejected("OAuth callback state is missing, duplicated, or mismatched.")
        }

        val codes = query["code"].orEmpty()
        val errors = query["error"].orEmpty()
        if (codes.size + errors.size != 1) {
            return OAuthCallbackResult.Rejected("OAuth callback must contain exactly one code or provider error.")
        }

        if (errors.size == 1) {
            val error = errors.single()
            return if (isSafeCallbackValue(error, 128)) {
                OAuthCallbackResult.Denied(error)
            } else {
                OAuthCallbackResult.Rejected("OAuth provider returned an invalid error code.")
            }
        }

        val code = codes.single()
        return if (isSafeCallbackValue(code, MAX_AUTHORIZATION_CODE_LENGTH)) {
            OAuthCallbackResult.Authorized(code)
        } else {
            OAuthCallbackResult.Rejected("OAuth authorization code is invalid.")
        }
    }

    private fun validateRegisteredRedirectUri(raw: String): URI {
        val uri = URI(raw)
        require(uri.isAbsolute && !uri.isOpaque && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null) {
            "OAuth redirect URI must be an absolute hierarchical URI without credentials, query, or fragment."
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        require(scheme.isNotBlank() && scheme !in forbiddenRedirectSchemes) {
            "OAuth redirect URI scheme is not allowed."
        }
        if (scheme == "https") {
            require(!uri.host.isNullOrBlank()) { "HTTPS OAuth redirect URI must include a host." }
        } else {
            val path = uri.rawPath.orEmpty()
            require(scheme.matches(Regex("^[a-z][a-z0-9+.-]{2,}$")) &&
                uri.rawAuthority == null && path.startsWith("/") && path.length > 1) {
                "Native OAuth redirect URI must use a reverse-domain custom scheme and absolute path."
            }
        }
        return uri
    }

    private fun matchesRedirect(expected: URI, actual: URI): Boolean {
        if (!actual.isAbsolute || actual.isOpaque ||
            !expected.scheme.equals(actual.scheme, ignoreCase = true) ||
            expected.rawPath != actual.rawPath
        ) return false

        return if (expected.scheme.equals("https", ignoreCase = true)) {
            expected.host?.equals(actual.host, ignoreCase = true) == true &&
                effectiveHttpsPort(expected.port) == effectiveHttpsPort(actual.port) &&
                actual.rawAuthority != null
        } else {
            expected.rawAuthority == actual.rawAuthority
        }
    }

    private fun effectiveHttpsPort(port: Int): Int = if (port == -1) 443 else port

    private fun parseQuery(rawQuery: String): Map<String, List<String>> {
        val result = linkedMapOf<String, MutableList<String>>()
        rawQuery.split('&').forEach { pair ->
            require(pair.isNotEmpty()) { "Empty OAuth callback query item." }
            val separator = pair.indexOf('=')
            val rawName = if (separator < 0) pair else pair.substring(0, separator)
            val rawValue = if (separator < 0) "" else pair.substring(separator + 1)
            val name = URLDecoder.decode(rawName, StandardCharsets.UTF_8.name())
            val value = URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name())
            require(name.isNotBlank() && name.length <= 128 &&
                name.none { it.isISOControl() } && value.length <= MAX_AUTHORIZATION_CODE_LENGTH) {
                "Invalid OAuth callback parameter."
            }
            result.getOrPut(name) { mutableListOf() }.add(value)
        }
        return result
    }

    private fun isSafeCallbackValue(value: String, maxLength: Int): Boolean =
        value.isNotBlank() && value.length <= maxLength && value.none { it.isISOControl() }

    private fun constantTimeEquals(first: String, second: String): Boolean =
        MessageDigest.isEqual(
            first.toByteArray(StandardCharsets.UTF_8),
            second.toByteArray(StandardCharsets.UTF_8)
        )

    private fun base64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
