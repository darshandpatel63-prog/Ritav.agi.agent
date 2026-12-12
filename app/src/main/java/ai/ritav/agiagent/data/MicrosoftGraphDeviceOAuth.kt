package ai.ritav.agiagent.data

import ai.ritav.agiagent.security.BoundedHttpResponseReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class MicrosoftGraphDeviceAuthorization internal constructor(
    internal val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSeconds: Long,
    val intervalSeconds: Long
) {
    override fun toString(): String =
        "MicrosoftGraphDeviceAuthorization(deviceCode=<redacted>, userCode=$userCode, verificationUri=$verificationUri, expiresInSeconds=$expiresInSeconds, intervalSeconds=$intervalSeconds)"
}

sealed interface MicrosoftGraphDevicePollResult {
    class Authorized(val tokens: OAuthTokenSet) : MicrosoftGraphDevicePollResult {
        override fun toString(): String = "Authorized(tokens=<redacted>)"
    }
    data object AuthorizationPending : MicrosoftGraphDevicePollResult
    data object AuthorizationDeclined : MicrosoftGraphDevicePollResult
    data object BadVerificationCode : MicrosoftGraphDevicePollResult
    data object SlowDown : MicrosoftGraphDevicePollResult
    data object Expired : MicrosoftGraphDevicePollResult
    data class Rejected(val errorCode: String) : MicrosoftGraphDevicePollResult
}

/** Fixed public-cloud Device Code flow for an owner-registered Microsoft Entra public client. */
object MicrosoftGraphDeviceOAuth {
    const val DEVICE_CODE_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/devicecode"
    const val TOKEN_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
    const val VERIFICATION_URI = "https://microsoft.com/devicelogin"
    const val USER_READ_SCOPE = "User.Read"
    const val OFFLINE_ACCESS_SCOPE = "offline_access"

    private const val MAX_RESPONSE_BYTES = 64 * 1024
    private const val MAX_DEVICE_CODE_LENGTH = 4096
    private const val MAX_DEVICE_LIFETIME_SECONDS = 1800L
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

    fun defaultScopes(): List<String> = listOf(USER_READ_SCOPE, OFFLINE_ACCESS_SCOPE)

    internal fun buildDeviceCodeForm(clientId: String): FormBody {
        validateClientId(clientId)
        return FormBody.Builder().add("client_id", clientId)
            .add("scope", defaultScopes().joinToString(" ")).build()
    }

    internal fun buildDeviceTokenForm(clientId: String, deviceCode: String): FormBody {
        validateClientId(clientId)
        require(deviceCode.isNotBlank() && deviceCode.length <= MAX_DEVICE_CODE_LENGTH &&
            deviceCode.none { it.isWhitespace() || it.isISOControl() }) {
            "Microsoft device authorization code is invalid."
        }
        return FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .add("device_code", deviceCode)
            .build()
    }

    suspend fun requestDeviceAuthorization(clientId: String): Result<MicrosoftGraphDeviceAuthorization> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(DEVICE_CODE_ENDPOINT)
                    .header("Accept", "application/json").header("Cache-Control", "no-store")
                    .post(buildDeviceCodeForm(clientId)).build()
                executeJsonRequest(request).mapCatching(::parseDeviceAuthorization)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(safeFailure(error))
            }
        }

    suspend fun pollDeviceAuthorization(
        clientId: String,
        authorization: MicrosoftGraphDeviceAuthorization
    ): Result<MicrosoftGraphDevicePollResult> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(TOKEN_ENDPOINT)
                .header("Accept", "application/json").header("Cache-Control", "no-store")
                .post(buildDeviceTokenForm(clientId, authorization.deviceCode)).build()
            executeJsonRequest(request, acceptProviderErrorResponse = true)
                .mapCatching(::parseDevicePollResponse)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(safeFailure(error))
        }
    }

    suspend fun awaitAuthorization(
        clientId: String,
        authorization: MicrosoftGraphDeviceAuthorization,
        onWaiting: (nextIntervalSeconds: Long) -> Unit = {}
    ): Result<OAuthTokenSet> {
        var interval = authorization.intervalSeconds
        val deadlineNanos = System.nanoTime() + authorization.expiresInSeconds * 1_000_000_000L
        while (true) {
            val remainingNanos = deadlineNanos - System.nanoTime()
            if (remainingNanos <= 0L) return Result.failure(
                IllegalStateException("Microsoft device authorization expired. Start again.")
            )
            delay(minOf(interval * 1000L, (remainingNanos / 1_000_000L).coerceAtLeast(1L)))
            if (System.nanoTime() >= deadlineNanos) return Result.failure(
                IllegalStateException("Microsoft device authorization expired. Start again.")
            )
            when (val result = pollDeviceAuthorization(clientId, authorization).getOrElse {
                return Result.failure(it)
            }) {
                is MicrosoftGraphDevicePollResult.Authorized -> return Result.success(result.tokens)
                MicrosoftGraphDevicePollResult.AuthorizationPending -> onWaiting(interval)
                MicrosoftGraphDevicePollResult.SlowDown -> {
                    interval = (interval + SLOW_DOWN_INCREMENT_SECONDS).coerceAtMost(120L)
                    onWaiting(interval)
                }
                MicrosoftGraphDevicePollResult.AuthorizationDeclined ->
                    return Result.failure(IllegalStateException("Microsoft authorization was declined."))
                MicrosoftGraphDevicePollResult.BadVerificationCode ->
                    return Result.failure(IllegalStateException("Microsoft rejected the device verification code. Start again."))
                MicrosoftGraphDevicePollResult.Expired ->
                    return Result.failure(IllegalStateException("Microsoft device authorization expired. Start again."))
                is MicrosoftGraphDevicePollResult.Rejected ->
                    return Result.failure(IllegalStateException("Microsoft device authorization failed (provider error)."))
            }
        }
    }

    suspend fun refreshAccessToken(clientId: String, refreshToken: String): Result<OAuthTokenSet> =
        OAuthTokenClient.refreshAccessToken(
            tokenEndpoint = TOKEN_ENDPOINT,
            clientId = clientId,
            refreshToken = refreshToken,
            requestedScopes = defaultScopes()
        ).mapCatching { tokens ->
            require(tokens.tokenType == "Bearer" && tokens.expiresInSeconds != null) {
                "Microsoft returned an invalid refreshed access token."
            }
            require(tokens.grantedScopes.isEmpty() || hasUserReadScope(tokens.grantedScopes)) {
                "Microsoft refreshed a token without the required delegated User.Read scope."
            }
            OAuthTokenSet(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                tokenType = "Bearer",
                expiresInSeconds = tokens.expiresInSeconds,
                refreshTokenExpiresInSeconds = tokens.refreshTokenExpiresInSeconds,
                grantedScopes = tokens.grantedScopes.ifEmpty { defaultScopes() }
            )
        }

    internal fun parseDeviceAuthorization(rawJson: String): MicrosoftGraphDeviceAuthorization {
        val root = parseObject(rawJson)
        val deviceCode = stringField(root, "device_code")
            ?: throw IllegalArgumentException("Microsoft did not return a device code.")
        val userCode = stringField(root, "user_code")
            ?: throw IllegalArgumentException("Microsoft did not return a user code.")
        val verificationUri = stringField(root, "verification_uri")
            ?: throw IllegalArgumentException("Microsoft did not return a verification URL.")
        val expiresIn = numberField(root, "expires_in")
        val interval = numberField(root, "interval")
        require(deviceCode.length in 20..MAX_DEVICE_CODE_LENGTH &&
            deviceCode.none { it.isWhitespace() || it.isISOControl() }) {
            "Microsoft device code is invalid."
        }
        require(userCode.matches(Regex("^[A-Z0-9]{6,16}$"))) { "Microsoft user code is invalid." }
        require(verificationUri == VERIFICATION_URI) { "Microsoft returned an unexpected device verification URL." }
        require(expiresIn in 60..MAX_DEVICE_LIFETIME_SECONDS) { "Microsoft device code expiry is invalid." }
        require(interval in 1..60) { "Microsoft device polling interval is invalid." }
        return MicrosoftGraphDeviceAuthorization(deviceCode, userCode, VERIFICATION_URI, expiresIn, interval)
    }

    internal fun parseDevicePollResponse(rawJson: String): MicrosoftGraphDevicePollResult {
        val root = parseObject(rawJson)
        when (stringField(root, "error")) {
            "authorization_pending" -> return MicrosoftGraphDevicePollResult.AuthorizationPending
            "authorization_declined" -> return MicrosoftGraphDevicePollResult.AuthorizationDeclined
            "bad_verification_code" -> return MicrosoftGraphDevicePollResult.BadVerificationCode
            "slow_down" -> return MicrosoftGraphDevicePollResult.SlowDown
            "expired_token", "code_expired" -> return MicrosoftGraphDevicePollResult.Expired
            null -> Unit
            else -> {
                val rawCode = stringField(root, "error").orEmpty()
                val safeCode = rawCode.takeIf { it.matches(Regex("^[a-z][a-z0-9_]{0,63}$")) } ?: "unknown_error"
                return MicrosoftGraphDevicePollResult.Rejected(safeCode)
            }
        }
        val tokens = OAuthTokenClient.parseTokenResponse(rawJson).getOrElse { throw it }
        require(tokens.tokenType == "Bearer") { "Microsoft returned an unsupported token type." }
        require(tokens.expiresInSeconds != null) { "Microsoft did not return an access-token expiry." }
        require(!tokens.refreshToken.isNullOrBlank()) {
            "Microsoft did not return a refresh token. Ensure offline_access is enabled for the public client."
        }
        require(hasUserReadScope(tokens.grantedScopes)) {
            "Microsoft authorization did not grant the delegated User.Read permission."
        }
        return MicrosoftGraphDevicePollResult.Authorized(tokens)
    }

    private fun hasUserReadScope(scopes: List<String>): Boolean =
        scopes.any { it.equals(USER_READ_SCOPE, ignoreCase = true) ||
            it.endsWith("/$USER_READ_SCOPE", ignoreCase = true) }

    private fun parseObject(rawJson: String): JsonObject {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "Microsoft OAuth response exceeds the configured size limit."
        }
        return json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Microsoft OAuth response is not a JSON object.")
    }

    private fun stringField(root: JsonObject, name: String): String? {
        val value = root[name] as? JsonPrimitive ?: return null
        return value.takeIf { it.isString }?.contentOrNull
    }

    private fun numberField(root: JsonObject, name: String): Long {
        val value = root[name] as? JsonPrimitive
            ?: throw IllegalArgumentException("Microsoft OAuth response omitted $name.")
        return value.contentOrNull?.toLongOrNull()
            ?: throw IllegalArgumentException("Microsoft OAuth response has invalid $name.")
    }

    private fun validateClientId(clientId: String) {
        val normalized = clientId.trim()
        require(normalized.matches(Regex("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")) &&
            runCatching { UUID.fromString(normalized) }.isSuccess) {
            "Enter a valid Microsoft Entra Application (client) ID."
        }
    }

    private fun executeJsonRequest(request: Request, acceptProviderErrorResponse: Boolean = false): Result<String> =
        runCatching {
            http.newCall(request).execute().use { response ->
                val body = BoundedHttpResponseReader.readUtf8(response.body, MAX_RESPONSE_BYTES)
                if (!response.isSuccessful && !acceptProviderErrorResponse) {
                    throw IOException("Microsoft OAuth endpoint rejected the request (HTTP ${response.code}).")
                }
                body
            }
        }.recoverCatching { error -> throw safeFailure(error) }

    private fun safeFailure(error: Throwable): Exception = when (error) {
        is IllegalArgumentException -> IllegalArgumentException(error.message ?: "Microsoft OAuth request rejected.")
        is IOException -> IOException("Microsoft OAuth request failed; response details were not exposed.")
        else -> IllegalStateException("Microsoft OAuth request could not be completed.")
    }
}
