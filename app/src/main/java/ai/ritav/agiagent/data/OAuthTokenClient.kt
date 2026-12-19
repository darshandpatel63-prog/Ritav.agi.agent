package ai.ritav.agiagent.data

import ai.ritav.agiagent.security.BoundedHttpResponseReader
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * OAuth access/refresh credentials. Never persist this value in Room, workspace
 * exports, graph state, logs, or model memory. Prefer [toString] redaction too.
 */
class OAuthTokenSet internal constructor(
    val accessToken: String,
    val refreshToken: String?,
    val tokenType: String,
    val expiresInSeconds: Long?,
    val refreshTokenExpiresInSeconds: Long?,
    val grantedScopes: List<String>
) {
    override fun toString(): String =
        "OAuthTokenSet(accessToken=<redacted>, refreshToken=<redacted>, tokenType=$tokenType, expiresInSeconds=$expiresInSeconds, refreshTokenExpiresInSeconds=$refreshTokenExpiresInSeconds, grantedScopes=$grantedScopes)"
}

class OAuthReauthorizationRequiredException(
    message: String = "Provider authorization is no longer valid. Reconnect this account to continue."
) : IllegalStateException(message)

private val OAUTH_REAUTHORIZATION_ERROR_CODES = setOf(
    "invalid_grant", "invalid_token", "invalid_refresh_token", "bad_refresh_token",
    "token_revoked", "revoked_token", "token_expired"
)

data class OAuthTokenMetadata(
    val tokenType: String,
    val expiresAtEpochMs: Long?,
    val refreshExpiresAtEpochMs: Long?,
    val grantedScopes: List<String>,
    val hasRefreshToken: Boolean
)

/**
 * Public-client OAuth token transport for Authorization Code + PKCE.
 *
 * This client never accepts or sends confidential client credentials. Native Android apps are
 * public clients and cannot keep an embedded client secret confidential.
 * Provider endpoints must come from reviewed, provider-specific configuration,
 * not model-generated URLs or agent-controlled input.
 */
object OAuthTokenClient {
    private const val MAX_TOKEN_RESPONSE_BYTES = 64 * 1024
    private const val MAX_TOKEN_LENGTH = 16 * 1024
    private const val MAX_LIFETIME_SECONDS = 31_536_000L
    private const val MAX_CLIENT_ID_LENGTH = 512
    private const val MAX_REDIRECT_URI_LENGTH = 2048

    private val parser = Json { ignoreUnknownKeys = true; isLenient = false }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /**
     * Exchanges a single-use authorization code using its original PKCE verifier.
     * Redirects are disabled and the response is bounded before parsing.
     */
    suspend fun exchangeAuthorizationCode(
        tokenEndpoint: String,
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String
    ): Result<OAuthTokenSet> = withContext(Dispatchers.IO) {
        try {
            val endpoint = validateTokenEndpoint(tokenEndpoint).getOrThrow()
            validateClientId(clientId)
            validateRedirectUriInput(redirectUri)
            require(isSafeSecretInput(authorizationCode, MAX_TOKEN_LENGTH)) {
                "OAuth authorization code is invalid."
            }
            OAuthPkce.codeChallengeS256(codeVerifier)

            val body = authorizationCodeForm(clientId, redirectUri, authorizationCode, codeVerifier)
            executeTokenRequest(endpoint, body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    /**
     * Refreshes an access token for a public client. The caller must supply the
     * refresh token read from Android Keystore at the moment of use. If the
     * provider rotates it, persist the newly returned refresh token before
     * discarding the old one.
     */
    suspend fun refreshAccessToken(
        tokenEndpoint: String,
        clientId: String,
        refreshToken: String,
        requestedScopes: List<String> = emptyList(),
        redirectUri: String? = null
    ): Result<OAuthTokenSet> = withContext(Dispatchers.IO) {
        try {
            val endpoint = validateTokenEndpoint(tokenEndpoint).getOrThrow()
            validateClientId(clientId)
            require(isSafeSecretInput(refreshToken, MAX_TOKEN_LENGTH)) {
                "OAuth refresh credential is invalid."
            }
            require(requestedScopes.size <= 100 &&
                requestedScopes.all { scope ->
                    scope.isNotBlank() && scope.length <= 256 &&
                        scope.all { it in '!'..'~' && it != '"' && it != '\\' }
                } && requestedScopes.distinct().size == requestedScopes.size) {
                "OAuth refresh scopes are invalid."
            }

            val body = refreshTokenForm(clientId, refreshToken, requestedScopes, redirectUri)
            executeTokenRequest(endpoint, body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    /** Validates HTTPS, rejects private/loopback/metadata hosts, and forbids URL credentials. */
    fun validateTokenEndpoint(rawEndpoint: String): Result<String> = runCatching {
        val endpoint = rawEndpoint.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("OAuth token endpoint is malformed.")
        require(endpoint.scheme == "https" && endpoint.username.isEmpty() &&
            endpoint.password.isEmpty() && endpoint.fragment == null &&
            endpoint.queryParameterNames.isEmpty()) {
            "OAuth token endpoint must be a clean HTTPS URL without credentials, query, or fragment."
        }
        val verdict = SecurityEngine.validateEndpointUrl(endpoint.toString(), markedAsLocalServer = false)
        require(verdict.allowed) { "OAuth token endpoint blocked by TLS/SSRF policy." }
        endpoint.toString()
    }

    internal fun authorizationCodeForm(
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String
    ): FormBody {
        validateClientId(clientId)
        validateRedirectUriInput(redirectUri)
        require(isSafeSecretInput(authorizationCode, MAX_TOKEN_LENGTH))
        OAuthPkce.codeChallengeS256(codeVerifier)
        return FormBody.Builder(StandardCharsets.UTF_8)
            .add("grant_type", "authorization_code")
            .add("client_id", clientId)
            .add("redirect_uri", redirectUri)
            .add("code", authorizationCode)
            .add("code_verifier", codeVerifier)
            .build()
    }

    internal fun refreshTokenForm(
        clientId: String,
        refreshToken: String,
        requestedScopes: List<String>,
        redirectUri: String? = null
    ): FormBody {
        validateClientId(clientId)
        require(isSafeSecretInput(refreshToken, MAX_TOKEN_LENGTH))
        require(requestedScopes.size <= 100 &&
            requestedScopes.all { it.isNotBlank() && it.length <= 256 &&
                it.all { c -> c in '!'..'~' && c != '"' && c != '\\' } } &&
            requestedScopes.distinct().size == requestedScopes.size)
        return FormBody.Builder(StandardCharsets.UTF_8)
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .apply {
                if (requestedScopes.isNotEmpty()) add("scope", requestedScopes.joinToString(" "))
                if (redirectUri != null) {
                    validateRedirectUriInput(redirectUri)
                    add("redirect_uri", redirectUri)
                }
            }
            .build()
    }

    internal fun parseTokenResponse(rawJson: String): Result<OAuthTokenSet> = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= MAX_TOKEN_RESPONSE_BYTES) {
            "OAuth token response exceeds the configured size limit."
        }
        val root = parser.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("OAuth token response is not a JSON object.")
        val providerError = (root["error"] as? JsonPrimitive)?.contentOrNull?.lowercase()
        if (providerError in OAUTH_REAUTHORIZATION_ERROR_CODES) throw OAuthReauthorizationRequiredException()
        val okValue = (root["ok"] as? JsonPrimitive)?.contentOrNull
        require(okValue != "false") { "OAuth provider rejected the authorization request." }

        fun stringField(source: JsonObject, name: String): String? {
            val value = source[name] as? JsonPrimitive ?: return null
            return value.takeIf { it.isString }?.contentOrNull
        }

        // Slack may return a top-level bot token alongside a separate authed_user
        // user token. Prefer that nested user credential so a bot token can never
        // be mistaken for the public-client user token.
        val nestedUser = root["authed_user"] as? JsonObject
        val tokenSource = if (
            nestedUser != null &&
            stringField(nestedUser, "token_type").equals("user", ignoreCase = true) &&
            !stringField(nestedUser, "access_token").isNullOrBlank()
        ) nestedUser else root

        val accessToken = stringField(tokenSource, "access_token")
            ?: throw IllegalArgumentException("OAuth token response omitted the access token.")
        require(isSafeSecretInput(accessToken, MAX_TOKEN_LENGTH)) {
            "OAuth access token is invalid."
        }

        val tokenType = stringField(tokenSource, "token_type")
            ?: throw IllegalArgumentException("OAuth token response omitted the token type.")
        val normalizedTokenType = when {
            tokenType.equals("Bearer", ignoreCase = true) -> "Bearer"
            tokenType.equals("user", ignoreCase = true) -> "user"
            else -> throw IllegalArgumentException("OAuth token type is not supported.")
        }

        val refreshToken = stringField(tokenSource, "refresh_token")?.also {
            require(isSafeSecretInput(it, MAX_TOKEN_LENGTH)) { "OAuth refresh token is invalid." }
        }

        val expiresPrimitive = tokenSource["expires_in"] as? JsonPrimitive
        val expiresInSeconds = expiresPrimitive?.contentOrNull?.toLongOrNull()
        require(expiresPrimitive == null || (expiresInSeconds != null &&
            expiresInSeconds in 1..MAX_LIFETIME_SECONDS)) {
            "OAuth token expiry is invalid."
        }
        val refreshExpiresPrimitive = tokenSource["refresh_token_expires_in"] as? JsonPrimitive
        val refreshTokenExpiresInSeconds = refreshExpiresPrimitive?.contentOrNull?.toLongOrNull()
        require(refreshExpiresPrimitive == null || (refreshToken != null &&
            refreshTokenExpiresInSeconds != null && refreshTokenExpiresInSeconds in 1..MAX_LIFETIME_SECONDS)) {
            "OAuth refresh-token expiry is invalid."
        }

        val scope = stringField(tokenSource, "scope").orEmpty()
        val scopes = if (scope.isBlank()) emptyList() else scope.split(Regex("[,\\s]+")).filter { it.isNotBlank() }
        require(scopes.size <= 100 && scopes.all { scope -> scope.length <= 256 && scope.none { it.isISOControl() } }) {
            "OAuth granted scopes are invalid."
        }

        OAuthTokenSet(
            accessToken = accessToken,
            refreshToken = refreshToken,
            tokenType = normalizedTokenType,
            expiresInSeconds = expiresInSeconds,
            refreshTokenExpiresInSeconds = refreshTokenExpiresInSeconds,
            grantedScopes = scopes.distinct()
        )
    }

    private fun executeTokenRequest(endpoint: String, body: FormBody): Result<OAuthTokenSet> {
        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .post(body)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = BoundedHttpResponseReader.readUtf8(response.body, MAX_TOKEN_RESPONSE_BYTES)
                if (!response.isSuccessful) {
                    val errorCode = runCatching {
                        val errorJson = parser.parseToJsonElement(rawBody) as? JsonObject
                        (errorJson?.get("error") as? JsonPrimitive)?.contentOrNull?.lowercase()
                    }.getOrNull()
                    if (errorCode in OAUTH_REAUTHORIZATION_ERROR_CODES) {
                        Result.failure(OAuthReauthorizationRequiredException())
                    } else {
                        Result.failure(IOException("OAuth token endpoint rejected the request (HTTP ${response.code})."))
                    }
                } else {
                    parseTokenResponse(rawBody)
                }
            }
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    private fun validateClientId(clientId: String) {
        require(clientId.isNotBlank() && clientId.length <= MAX_CLIENT_ID_LENGTH &&
            clientId.none { it.isWhitespace() || it.isISOControl() }) {
            "OAuth client ID is invalid."
        }
    }

    private fun validateRedirectUriInput(redirectUri: String) {
        require(redirectUri.isNotBlank() && redirectUri.length <= MAX_REDIRECT_URI_LENGTH &&
            redirectUri.none { it.isISOControl() }) {
            "OAuth redirect URI is invalid."
        }
    }

    private fun isSafeSecretInput(value: String, maxLength: Int): Boolean =
        value.isNotBlank() && value.length <= maxLength &&
            value.none { it.isWhitespace() || it.isISOControl() }

    private fun safeFailure(error: Exception): Exception =
        when (error) {
            is OAuthReauthorizationRequiredException -> error
            is IllegalArgumentException -> IllegalArgumentException(error.message ?: "OAuth request rejected.")
            is IOException -> IOException("OAuth token request failed; response details were not exposed.")
            else -> IllegalStateException("OAuth token request could not be completed.")
        }
}

/**
 * Persists OAuth secrets only through the Android Keystore vault. The returned
 * metadata contains no bearer credentials and may be stored in connector state.
 */
/**
 * Shared timing and fallback rules for serialized OAuth refresh.
 *
 * The caller supplies the wall-clock time observed when its request began. Once
 * it acquires the per-connector mutex, elapsed monotonic wait time is added so a
 * queued request evaluates the newly stored token against the correct time.
 */
internal object OAuthAccessTokenResolverSupport {
    fun epochMillisAfterLockWait(
        requestEpochMs: Long,
        lockWaitStartedAtNanos: Long,
        nowNanos: Long = System.nanoTime()
    ): Long {
        val elapsedNanos = nowNanos - lockWaitStartedAtNanos
        if (elapsedNanos <= 0L) return requestEpochMs
        val elapsedMillis = elapsedNanos / 1_000_000L
        if (elapsedMillis <= 0L) return requestEpochMs
        return if (requestEpochMs > Long.MAX_VALUE - elapsedMillis) {
            Long.MAX_VALUE
        } else {
            requestEpochMs + elapsedMillis
        }
    }

    /** An access token may be used without refresh only when its expiry is known and still future. */
    fun isAccessTokenStillUsable(expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean =
        expiresAtEpochMs != null && expiresAtEpochMs > nowEpochMs
}

/**
 * Short-lived in-memory backup of one connector's Keystore values during
 * reauthorization. Never serialize this object or include it in diagnostics.
 */
internal class OAuthTokenVaultSnapshot internal constructor(
    internal val accessToken: String?,
    internal val refreshToken: String?,
    internal val accessExpiryValue: String?,
    internal val refreshExpiryValue: String?,
    internal val accountFingerprint: String?
) {
    override fun toString(): String = "OAuthTokenVaultSnapshot(credentials=<redacted>, expiry=<redacted>)"
}

object OAuthTokenVault {
    private const val MAX_CONNECTOR_ID_LENGTH = 96

    fun accessKey(connectorId: String): String = "oauth_access_${validatedConnectorId(connectorId)}"
    fun refreshKey(connectorId: String): String = "oauth_refresh_${validatedConnectorId(connectorId)}"
    private fun expiresKey(connectorId: String): String = "oauth_expires_${validatedConnectorId(connectorId)}"
    private fun refreshExpiresKey(connectorId: String): String = "oauth_refresh_expires_${validatedConnectorId(connectorId)}"
    private fun accountFingerprintKey(connectorId: String): String = "oauth_account_fingerprint_${validatedConnectorId(connectorId)}"

    fun store(
        vault: KeystoreSecretVault,
        connectorId: String,
        tokens: OAuthTokenSet,
        previousRefreshToken: String? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
        previousRefreshExpiresAtEpochMs: Long? = null,
        replaceGrant: Boolean = false
    ): Result<OAuthTokenMetadata> = runCatching {
        val accessKey = accessKey(connectorId)
        val refreshKey = refreshKey(connectorId)
        val expiresKey = expiresKey(connectorId)
        val refreshExpiresKey = refreshExpiresKey(connectorId)
        val previousAccess = vault.readSecret(accessKey)
        val previousRefresh = vault.readSecret(refreshKey) ?: previousRefreshToken
        val previousExpires = vault.readSecret(expiresKey)
        val previousRefreshExpires = vault.readSecret(refreshExpiresKey)
            ?: previousRefreshExpiresAtEpochMs?.toString()
        val nextRefresh = tokens.refreshToken ?: if (replaceGrant) null else previousRefresh

        val expiresAt = tokens.expiresInSeconds?.let { seconds ->
            runCatching { Math.addExact(nowEpochMs, Math.multiplyExact(seconds, 1000L)) }.getOrNull()
        }
        val refreshExpiresAt = tokens.refreshTokenExpiresInSeconds?.let { seconds ->
            runCatching { Math.addExact(nowEpochMs, Math.multiplyExact(seconds, 1000L)) }.getOrNull()
        } ?: if (replaceGrant) null else previousRefreshExpires?.toLongOrNull()

        try {
            if (nextRefresh != null && nextRefresh != previousRefresh) {
                storeAndVerify(vault, refreshKey, nextRefresh)
            } else if (replaceGrant && nextRefresh == null) {
                vault.wipeSecret(refreshKey)
            }
            storeAndVerify(vault, accessKey, tokens.accessToken)
            storeAndVerify(vault, expiresKey, expiresAt?.toString() ?: "unknown")
            if (refreshExpiresAt != null) storeAndVerify(vault, refreshExpiresKey, refreshExpiresAt.toString())
            else if (replaceGrant) vault.wipeSecret(refreshExpiresKey)
        } catch (error: Exception) {
            restoreSecret(vault, accessKey, previousAccess)
            restoreSecret(vault, refreshKey, previousRefresh)
            restoreSecret(vault, expiresKey, previousExpires)
            restoreSecret(vault, refreshExpiresKey, previousRefreshExpires)
            throw IllegalStateException("OAuth credentials and expiry metadata could not be verified in Android Keystore.")
        }

        OAuthTokenMetadata(
            tokenType = tokens.tokenType,
            expiresAtEpochMs = expiresAt,
            refreshExpiresAtEpochMs = refreshExpiresAt,
            grantedScopes = tokens.grantedScopes,
            hasRefreshToken = nextRefresh != null
        )
    }

    /**
     * Captures the current grant before replacing it. Values remain only in
     * process memory and are used solely to roll back a rejected workspace update.
     */
    internal fun snapshot(vault: KeystoreSecretVault, connectorId: String): Result<OAuthTokenVaultSnapshot> = runCatching {
        OAuthTokenVaultSnapshot(
            accessToken = vault.readSecret(accessKey(connectorId)),
            refreshToken = vault.readSecret(refreshKey(connectorId)),
            accessExpiryValue = vault.readSecret(expiresKey(connectorId)),
            refreshExpiryValue = vault.readSecret(refreshExpiresKey(connectorId)),
            accountFingerprint = vault.readSecret(accountFingerprintKey(connectorId))
        )
    }

    /**
     * Restores all five previous Keystore values and verifies every write/removal.
     * Every field is attempted even if another field cannot be restored.
     */
    internal fun restoreSnapshot(
        vault: KeystoreSecretVault,
        connectorId: String,
        snapshot: OAuthTokenVaultSnapshot
    ): Result<Unit> = runCatching {
        val failures = listOf(
            accessKey(connectorId) to snapshot.accessToken,
            refreshKey(connectorId) to snapshot.refreshToken,
            expiresKey(connectorId) to snapshot.accessExpiryValue,
            refreshExpiresKey(connectorId) to snapshot.refreshExpiryValue,
            accountFingerprintKey(connectorId) to snapshot.accountFingerprint
        ).mapNotNull { (key, value) ->
            runCatching { restoreSecretStrict(vault, key, value) }.exceptionOrNull()
        }
        check(failures.isEmpty()) {
            "One or more previous OAuth Keystore values could not be restored and verified."
        }
    }

    fun readMetadata(
        vault: KeystoreSecretVault,
        connectorId: String,
        fallback: OAuthTokenMetadata
    ): OAuthTokenMetadata {
        val storedExpires = vault.readSecret(expiresKey(connectorId))
        val storedRefreshExpires = vault.readSecret(refreshExpiresKey(connectorId))
        return fallback.copy(
            expiresAtEpochMs = storedExpires?.toLongOrNull() ?: if (storedExpires == null) fallback.expiresAtEpochMs else null,
            refreshExpiresAtEpochMs = storedRefreshExpires?.toLongOrNull() ?: if (storedRefreshExpires == null) fallback.refreshExpiresAtEpochMs else null
        )
    }

    fun readAccessToken(vault: KeystoreSecretVault, connectorId: String): String? =
        vault.readSecret(accessKey(connectorId))

    fun readRefreshToken(vault: KeystoreSecretVault, connectorId: String): String? =
        vault.readSecret(refreshKey(connectorId))

    internal fun readAccountFingerprint(vault: KeystoreSecretVault, connectorId: String): String? =
        vault.readSecret(accountFingerprintKey(connectorId))

    internal fun storeAccountFingerprint(
        vault: KeystoreSecretVault,
        connectorId: String,
        fingerprint: String
    ): Result<Unit> = runCatching {
        require(fingerprint.matches(Regex("^v1:[0-9a-f]{64}$"))) {
            "OAuth account fingerprint is invalid."
        }
        storeAndVerify(vault, accountFingerprintKey(connectorId), fingerprint)
    }

    fun revokeLocal(vault: KeystoreSecretVault, connectorId: String) {
        vault.wipeSecret(accessKey(connectorId))
        vault.wipeSecret(refreshKey(connectorId))
        vault.wipeSecret(expiresKey(connectorId))
        vault.wipeSecret(refreshExpiresKey(connectorId))
        vault.wipeSecret(accountFingerprintKey(connectorId))
    }

    private fun restoreSecretStrict(vault: KeystoreSecretVault, key: String, previousValue: String?) {
        if (previousValue == null) {
            vault.wipeSecret(key)
            check(vault.readSecret(key) == null) {
                "Keystore value removal could not be verified."
            }
            return
        }
        storeAndVerify(vault, key, previousValue)
    }

    private fun restoreSecret(vault: KeystoreSecretVault, key: String, previousValue: String?) {
        if (previousValue == null) {
            vault.wipeSecret(key)
            return
        }
        runCatching { storeAndVerify(vault, key, previousValue) }
            .onFailure { vault.wipeSecret(key) }
    }

    private fun storeAndVerify(vault: KeystoreSecretVault, key: String, value: String) {
        require(value.isNotBlank())
        vault.storeSecret(key, value)
        val readBack = vault.readSecret(key)
        val verified = readBack != null && MessageDigest.isEqual(
            value.toByteArray(StandardCharsets.UTF_8),
            readBack.toByteArray(StandardCharsets.UTF_8)
        )
        if (!verified) {
            vault.wipeSecret(key)
            throw IllegalStateException("Keystore write verification failed.")
        }
    }

    private fun validatedConnectorId(connectorId: String): String {
        require(connectorId.length in 1..MAX_CONNECTOR_ID_LENGTH &&
            connectorId.matches(Regex("^[A-Za-z0-9._-]+$"))) {
            "OAuth connector ID is invalid."
        }
        return connectorId
    }
}
