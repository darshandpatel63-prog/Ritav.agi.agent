package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.security.BoundedHttpResponseReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Ephemeral identity returned by a provider's signed-in-user endpoint.
 * Raw provider IDs are never serialized into workspace data or diagnostics.
 */
internal class OAuthAccountIdentity internal constructor(
    internal val providerKey: String,
    internal val accountId: String,
    internal val workspaceOrTenantId: String?
) {
    fun fingerprint(): String {
        val canonical = listOf(providerKey, workspaceOrTenantId.orEmpty(), accountId)
            .joinToString("\n")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "v1:$hex"
    }

    override fun toString(): String =
        "OAuthAccountIdentity(provider=$providerKey, account=<redacted>, workspace=<redacted>)"
}

/**
 * Resolves only the currently authenticated account using fixed, provider-owned
 * read-only endpoints. No caller-supplied URL, method, query, or account ID exists.
 */
internal object OAuthAccountIdentityClient {
    private const val MAX_RESPONSE_BYTES = 16 * 1024
    private const val MAX_ACCESS_TOKEN_LENGTH = 16 * 1024

    const val GITHUB_IDENTITY_ENDPOINT = "https://api.github.com/user"
    const val SLACK_IDENTITY_ENDPOINT = "https://slack.com/api/auth.test"
    const val GITLAB_IDENTITY_ENDPOINT = "https://gitlab.com/api/v4/user"
    const val MICROSOFT_GRAPH_IDENTITY_ENDPOINT = "https://graph.microsoft.com/v1.0/me?%24select=id"

    private val parser = Json { ignoreUnknownKeys = true; isLenient = false }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun resolve(
        preset: BuiltInConnectorPreset,
        accessToken: String
    ): Result<OAuthAccountIdentity> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank() &&
                accessToken.length <= MAX_ACCESS_TOKEN_LENGTH &&
                accessToken.none { it.isWhitespace() || it.isISOControl() }
            ) { "OAuth access token is not valid for account verification." }

            val request = identityRequest(preset, accessToken)
            http.newCall(request).execute().use { response ->
                val raw = BoundedHttpResponseReader.readUtf8(response.body, MAX_RESPONSE_BYTES)
                if (!response.isSuccessful) {
                    throw IOException("Provider account verification was rejected (HTTP ${response.code}).")
                }
                Result.success(parseIdentityResponse(preset, raw))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(
                IllegalStateException(
                    "The provider's signed-in account could not be verified. The connector was not changed.",
                    error
                )
            )
        }
    }

    internal fun parseIdentityResponse(
        preset: BuiltInConnectorPreset,
        rawJson: String
    ): OAuthAccountIdentity {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "OAuth account identity response exceeds the configured size limit."
        }
        val root = parser.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("OAuth account identity response is not a JSON object.")

        fun field(name: String): String? {
            val primitive = root[name] as? JsonPrimitive ?: return null
            return primitive.contentOrNull?.takeIf { it.isNotBlank() }
        }

        fun requiredIdentifier(name: String): String {
            val value = field(name)
                ?: throw IllegalArgumentException("Provider account identity omitted a required identifier.")
            require(value.length <= 128 &&
                value.none { it.isWhitespace() || it.isISOControl() }
            ) { "Provider account identity contains an invalid identifier." }
            return value
        }

        return when (preset) {
            BuiltInConnectorPreset.GITHUB -> {
                val id = requiredIdentifier("id")
                require(id.matches(Regex("^[0-9]{1,24}$"))) {
                    "GitHub returned an invalid authenticated-user ID."
                }
                OAuthAccountIdentity("github", id, null)
            }
            BuiltInConnectorPreset.SLACK_WEB_API -> {
                val ok = (root["ok"] as? JsonPrimitive)?.booleanOrNull == true
                require(ok) { "Slack did not confirm the current authenticated account." }
                val userId = requiredIdentifier("user_id")
                val workspaceId = field("team_id") ?: field("enterprise_id")
                    ?: throw IllegalArgumentException("Slack did not return a workspace or enterprise identifier.")
                require(workspaceId.length <= 128 &&
                    workspaceId.none { it.isWhitespace() || it.isISOControl() }
                ) { "Slack returned an invalid workspace identifier." }
                OAuthAccountIdentity("slack", userId, workspaceId)
            }
            BuiltInConnectorPreset.GITLAB -> {
                val id = requiredIdentifier("id")
                require(id.matches(Regex("^[0-9]{1,24}$"))) {
                    "GitLab returned an invalid authenticated-user ID."
                }
                OAuthAccountIdentity("gitlab", id, null)
            }
            BuiltInConnectorPreset.MICROSOFT_GRAPH -> {
                val id = requiredIdentifier("id")
                require(id.matches(Regex("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"))) {
                    "Microsoft Graph returned an invalid signed-in-user ID."
                }
                OAuthAccountIdentity("microsoft-graph", id.lowercase(), null)
            }
            else -> throw IllegalArgumentException("This connector does not support a mobile OAuth account identity.")
        }
    }

    internal fun isValidFingerprint(value: String): Boolean =
        value.matches(Regex("^v1:[0-9a-f]{64}$"))

    private fun identityRequest(
        preset: BuiltInConnectorPreset,
        accessToken: String
    ): Request {
        val builder = Request.Builder()
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .header("User-Agent", "Ritav-Android-OAuth")

        return when (preset) {
            BuiltInConnectorPreset.GITHUB -> builder
                .url(GITHUB_IDENTITY_ENDPOINT)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2026-03-10")
                .get()
                .build()
            BuiltInConnectorPreset.SLACK_WEB_API -> builder
                .url(SLACK_IDENTITY_ENDPOINT)
                .post(FormBody.Builder().build())
                .build()
            BuiltInConnectorPreset.GITLAB -> builder
                .url(GITLAB_IDENTITY_ENDPOINT)
                .get()
                .build()
            BuiltInConnectorPreset.MICROSOFT_GRAPH -> builder
                .url(MICROSOFT_GRAPH_IDENTITY_ENDPOINT)
                .get()
                .build()
            else -> throw IllegalArgumentException("This connector does not support a mobile OAuth account identity.")
        }
    }
}
