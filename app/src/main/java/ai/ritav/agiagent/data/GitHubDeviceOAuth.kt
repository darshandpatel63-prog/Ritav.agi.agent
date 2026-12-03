package ai.ritav.agiagent.data

import ai.ritav.agiagent.security.BoundedHttpResponseReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class GitHubOAuthScope(val wireValue: String, val label: String) {
    READ_USER("read:user", "Read profile"),
    USER_EMAIL("user:email", "Read email addresses"),
    PUBLIC_REPOSITORIES("public_repo", "Public repositories"),
    PRIVATE_REPOSITORIES("repo", "Private repositories (broad access)"),
    READ_ORGANIZATIONS("read:org", "Read organization membership"),
    OFFLINE_ACCESS("offline_access", "Allow expiring tokens and refresh")
}

/** Device codes stay in the authorization worker and are never shown or exported. */
class GitHubDeviceAuthorization internal constructor(
    internal val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSeconds: Long,
    val intervalSeconds: Long
) {
    override fun toString(): String =
        "GitHubDeviceAuthorization(deviceCode=<redacted>, userCode=$userCode, verificationUri=$verificationUri, expiresInSeconds=$expiresInSeconds, intervalSeconds=$intervalSeconds)"
}

sealed interface GitHubDevicePollResult {
    class Authorized(val tokens: OAuthTokenSet) : GitHubDevicePollResult {
        override fun toString(): String = "Authorized(tokens=<redacted>)"
    }
    data object AuthorizationPending : GitHubDevicePollResult
    data object SlowDown : GitHubDevicePollResult
    data object AccessDenied : GitHubDevicePollResult
    data object Expired : GitHubDevicePollResult
    data class Rejected(val errorCode: String) : GitHubDevicePollResult
}

/**
 * GitHub OAuth Device Authorization Grant.
 * The owner must register their own OAuth App and enable Device Flow in its settings.
 * The public client ID is supplied by the owner; no confidential app credential is embedded.
 * Device Flow has user-code phishing risk, so UI must show the official verification URL
 * and requested scopes before polling. Browser launch and connector binding are separate UI work.
 */
object GitHubDeviceOAuth {
    const val AUTHORIZATION_ENDPOINT = "https://github.com/login/device/code"
    const val TOKEN_ENDPOINT = "https://github.com/login/oauth/access_token"
    const val VERIFICATION_URI = "https://github.com/login/device"

    private const val MAX_RESPONSE_BYTES = 64 * 1024
    private const val MAX_CLIENT_ID_LENGTH = 256
    private const val MAX_DEVICE_CODE_LENGTH = 4096
    private const val MAX_DEVICE_LIFETIME_SECONDS = 3600L
    private const val SLOW_DOWN_INCREMENT_SECONDS = 5L

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun defaultScopes(): List<GitHubOAuthScope> =
        listOf(GitHubOAuthScope.READ_USER, GitHubOAuthScope.OFFLINE_ACCESS)

    internal fun buildDeviceCodeForm(clientId: String, scopes: List<GitHubOAuthScope>): FormBody {
        validateClientId(clientId)
        validateScopes(scopes)
        return FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", scopes.joinToString(" ") { it.wireValue })
            .build()
    }

    internal fun buildDeviceTokenForm(clientId: String, deviceCode: String): FormBody {
        validateClientId(clientId)
        require(deviceCode.isNotBlank() && deviceCode.length <= MAX_DEVICE_CODE_LENGTH &&
            deviceCode.none { it.isWhitespace() || it.isISOControl() }) {
            "GitHub device authorization code is invalid."
        }
        return FormBody.Builder()
            .add("client_id", clientId)
            .add("device_code", deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
    }

    suspend fun requestDeviceAuthorization(
        clientId: String,
        scopes: List<GitHubOAuthScope> = defaultScopes()
    ): Result<GitHubDeviceAuthorization> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(AUTHORIZATION_ENDPOINT)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-store")
                .post(buildDeviceCodeForm(clientId, scopes))
                .build()
            executeJsonRequest(request).mapCatching(::parseDeviceAuthorization)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    /** Refreshes a GitHub Device Flow token pair without any confidential app credential. */
    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<OAuthTokenSet> =
        OAuthTokenClient.refreshAccessToken(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            refreshToken = refreshToken,
            requestedScopes = emptyList()
        )

    suspend fun pollDeviceAuthorization(
        clientId: String,
        authorization: GitHubDeviceAuthorization
    ): Result<GitHubDevicePollResult> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-store")
                .post(buildDeviceTokenForm(clientId, authorization.deviceCode))
                .build()
            executeJsonRequest(request, acceptProviderErrorResponse = true).mapCatching(::parseDevicePollResponse)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    /** Polls at the provider interval and adds five seconds after slow_down. */
    suspend fun awaitAuthorization(
        clientId: String,
        authorization: GitHubDeviceAuthorization,
        onWaiting: (nextIntervalSeconds: Long) -> Unit = {}
    ): Result<OAuthTokenSet> {
        var interval = authorization.intervalSeconds
        val deadlineNanos = System.nanoTime() + authorization.expiresInSeconds * 1_000_000_000L
        while (true) {
            val remainingNanos = deadlineNanos - System.nanoTime()
            if (remainingNanos <= 0L) {
                return Result.failure(IllegalStateException("GitHub device authorization expired. Start again."))
            }
            val waitMs = minOf(interval * 1000L, (remainingNanos / 1_000_000L).coerceAtLeast(1L))
            delay(waitMs)
            if (System.nanoTime() >= deadlineNanos) {
                return Result.failure(IllegalStateException("GitHub device authorization expired. Start again."))
            }
            when (val result = pollDeviceAuthorization(clientId, authorization).getOrElse {
                return Result.failure(it)
            }) {
                is GitHubDevicePollResult.Authorized -> return Result.success(result.tokens)
                GitHubDevicePollResult.AuthorizationPending -> onWaiting(interval)
                GitHubDevicePollResult.SlowDown -> {
                    interval = (interval + SLOW_DOWN_INCREMENT_SECONDS).coerceAtMost(120L)
                    onWaiting(interval)
                }
                GitHubDevicePollResult.AccessDenied ->
                    return Result.failure(IllegalStateException("GitHub authorization was denied by the user."))
                GitHubDevicePollResult.Expired ->
                    return Result.failure(IllegalStateException("GitHub device authorization expired. Start again."))
                is GitHubDevicePollResult.Rejected ->
                    return Result.failure(IllegalStateException("GitHub device authorization failed (provider error)."))
            }
        }
    }

    internal fun parseDeviceAuthorization(rawJson: String): GitHubDeviceAuthorization {
        val root = parseObject(rawJson)
        val deviceCode = stringField(root, "device_code")
            ?: throw IllegalArgumentException("GitHub did not return a device code.")
        val userCode = stringField(root, "user_code")
            ?: throw IllegalArgumentException("GitHub did not return a user code.")
        val verificationUri = stringField(root, "verification_uri")
            ?: throw IllegalArgumentException("GitHub did not return a verification URL.")
        val expiresIn = numberField(root, "expires_in")
        val interval = numberField(root, "interval")

        require(deviceCode.length in 20..MAX_DEVICE_CODE_LENGTH &&
            deviceCode.none { it.isWhitespace() || it.isISOControl() }) {
            "GitHub device code is invalid."
        }
        require(userCode.matches(Regex("^[A-Z0-9]{4,8}-[A-Z0-9]{4,8}$"))) {
            "GitHub user code is invalid."
        }
        require(verificationUri == VERIFICATION_URI) {
            "GitHub returned an unexpected device verification URL."
        }
        require(expiresIn in 60..MAX_DEVICE_LIFETIME_SECONDS) { "GitHub device code expiry is invalid." }
        require(interval in 1..60) { "GitHub device polling interval is invalid." }

        return GitHubDeviceAuthorization(
            deviceCode = deviceCode,
            userCode = userCode,
            verificationUri = VERIFICATION_URI,
            expiresInSeconds = expiresIn,
            intervalSeconds = interval
        )
    }

    internal fun parseDevicePollResponse(rawJson: String): GitHubDevicePollResult {
        val root = parseObject(rawJson)
        when (stringField(root, "error")) {
            "authorization_pending" -> return GitHubDevicePollResult.AuthorizationPending
            "slow_down" -> return GitHubDevicePollResult.SlowDown
            "access_denied" -> return GitHubDevicePollResult.AccessDenied
            "expired_token", "token_expired" -> return GitHubDevicePollResult.Expired
            null -> Unit
            else -> {
                val error = stringField(root, "error").orEmpty()
                val safeCode = error.takeIf { it.matches(Regex("^[a-z][a-z0-9_]{0,63}$")) }
                    ?: "unknown_error"
                return GitHubDevicePollResult.Rejected(safeCode)
            }
        }
        val tokens = OAuthTokenClient.parseTokenResponse(rawJson).getOrElse { throw it }
        return GitHubDevicePollResult.Authorized(tokens)
    }

    private fun executeJsonRequest(
        request: Request,
        acceptProviderErrorResponse: Boolean = false
    ): Result<String> = runCatching {
        http.newCall(request).execute().use { response ->
            val body = BoundedHttpResponseReader.readUtf8(response.body, MAX_RESPONSE_BYTES)
            if (!response.isSuccessful && !acceptProviderErrorResponse) {
                throw IOException("GitHub OAuth endpoint rejected the request (HTTP ${response.code}).")
            }
            body
        }
    }.recoverCatching { error -> throw safeFailure(error) }

    private fun parseObject(rawJson: String): JsonObject {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "GitHub OAuth response exceeds the configured size limit."
        }
        return json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("GitHub OAuth response is not a JSON object.")
    }

    private fun stringField(root: JsonObject, name: String): String? {
        val primitive = root[name] as? JsonPrimitive ?: return null
        return if (primitive.isString) primitive.contentOrNull else null
    }

    private fun numberField(root: JsonObject, name: String): Long {
        val primitive = root[name] as? JsonPrimitive
            ?: throw IllegalArgumentException("GitHub OAuth response omitted $name.")
        return primitive.contentOrNull?.toLongOrNull()
            ?: throw IllegalArgumentException("GitHub OAuth response has invalid $name.")
    }

    private fun validateClientId(clientId: String) {
        require(clientId.isNotBlank() && clientId.length <= MAX_CLIENT_ID_LENGTH &&
            clientId.none { it.isWhitespace() || it.isISOControl() }) {
            "GitHub OAuth client ID is invalid."
        }
    }

    private fun validateScopes(scopes: List<GitHubOAuthScope>) {
        require(scopes.isNotEmpty() && scopes.distinct().size == scopes.size) {
            "Select at least one unique GitHub OAuth scope."
        }
    }

    private fun safeFailure(error: Throwable): Exception = when (error) {
        is IllegalArgumentException -> IllegalArgumentException(error.message ?: "GitHub OAuth request rejected.")
        is IOException -> IOException("GitHub OAuth request failed; response details were not exposed.")
        else -> IllegalStateException("GitHub OAuth request could not be completed.")
    }
}
