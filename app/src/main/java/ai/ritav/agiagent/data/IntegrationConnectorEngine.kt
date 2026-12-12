package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.security.BoundedHttpResponseReader
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class UniversalApiRequest(
    val url: String,
    val method: String = "GET", // GET, POST, PUT, PATCH, DELETE, GRAPHQL
    val headers: Map<String, String> = emptyMap(),
    val queryParams: Map<String, String> = emptyMap(),
    val body: String = "",
    val graphqlVariables: String = "",
    val connector: SavedIntegrationConnector? = null,
    val isLocalOnlyProject: Boolean = true,
    val responseJsonPath: String = "",
    /** Set only by the explicit Integrations Hub Telegram review/confirm flow. */
    val ownerConfirmedTelegramSend: Boolean = false,
    /** Set only by the explicit Integrations Hub Discord webhook review/confirm flow. */
    val ownerConfirmedDiscordSend: Boolean = false
)

data class UniversalApiResponse(
    val success: Boolean,
    val httpCode: Int = 0,
    val latencyMs: Long = 0L,
    val responseBody: String = "",
    val extractedValue: String? = null,
    val responseHeaders: Map<String, String> = emptyMap(),
    val errorMessage: String? = null,
    val locationLabel: String = "HTTP API",
    val reauthorizationRequired: Boolean = false
)

data class OpenApiEndpointAction(
    val method: String,
    val path: String,
    val fullUrl: String,
    val operationId: String,
    val summary: String,
    val hasRequestBody: Boolean
)

data class ParsedOpenApiSpec(
    val title: String,
    val version: String,
    val baseUrl: String,
    val endpoints: List<OpenApiEndpointAction>
)

data class LegacyConnectorPathCredential(
    val normalizedConnector: SavedIntegrationConnector,
    val secret: String
)

/**
 * Phase 3 Universal REST / GraphQL Connector Engine, OpenAPI 3.x & Swagger 2.0 Importer,
 * JSON Dot-Path Extractor, and Constant-Time HMAC-SHA256 Webhook Verifier.
 *
 * Zero-Trust & Play Policy guarantees:
 * - Strictly refuses outbound network calls on LOCAL-ONLY projects.
 * - Enforces HTTPS & private/loopback SSRF protection via SecurityEngine.validateEndpointUrl.
 * - Disables HTTP redirects so an external host cannot redirect onto loopback/metadata IPs.
 * - Resolves secrets exclusively at request time from Android KeystoreSecretVault.
 */
object IntegrationConnectorEngine {

    private const val MAX_OPENAPI_BYTES = 2_000_000
    private const val MAX_HTTP_REQUEST_BYTES = 512 * 1024
    private const val MAX_HTTP_RESPONSE_BYTES = 512 * 1024
    private const val PATH_TOKEN_PLACEHOLDER = "__RITAV_SECRET_PATH__"
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val textMediaType = "text/plain; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()


    fun vaultSecretKey(connectorId: String): String = "conn_secret_$connectorId"

    fun isValidPathTokenSecret(preset: BuiltInConnectorPreset, rawSecret: String): Boolean {
        val secret = rawSecret.trim()
        if (secret.length !in 8..256 || secret.any { it.isWhitespace() || it.isISOControl() || it == '?' || it == '#' }) {
            return false
        }
        return when (preset) {
            BuiltInConnectorPreset.TELEGRAM_BOT ->
                secret.matches(Regex("^[0-9]{5,16}:[A-Za-z0-9_-]{20,80}$"))
            BuiltInConnectorPreset.SLACK_WEBHOOK -> {
                val parts = secret.split('/')
                parts.size == 3 &&
                    parts[0].matches(Regex("^T[A-Z0-9]{5,31}$")) &&
                    parts[1].matches(Regex("^B[A-Z0-9]{5,31}$")) &&
                    parts[2].matches(Regex("^[A-Za-z0-9_-]{16,128}$"))
            }
            BuiltInConnectorPreset.DISCORD_WEBHOOK -> {
                val parts = secret.split('/')
                parts.size == 2 &&
                    parts[0].matches(Regex("^[0-9]{15,24}$")) &&
                    parts[1].matches(Regex("^[A-Za-z0-9_-]{20,128}$"))
            }
            else -> false
        }
    }

    fun isValidPathTokenTemplate(baseUrl: String, preset: BuiltInConnectorPreset): Boolean {
        val parsed = baseUrl.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val segments = parsed.pathSegments
        return when (preset) {
            BuiltInConnectorPreset.TELEGRAM_BOT ->
                parsed.host == "api.telegram.org" &&
                    segments.size == 1 && segments[0] == "bot$PATH_TOKEN_PLACEHOLDER"
            BuiltInConnectorPreset.SLACK_WEBHOOK ->
                parsed.host == "hooks.slack.com" &&
                    segments == listOf("services", PATH_TOKEN_PLACEHOLDER)
            BuiltInConnectorPreset.DISCORD_WEBHOOK ->
                parsed.host == "discord.com" &&
                    segments == listOf("api", "webhooks", PATH_TOKEN_PLACEHOLDER)
            else -> false
        }
    }

    fun buildPathTokenRequestUrl(
        resolvedUrl: String,
        connector: SavedIntegrationConnector,
        rawSecret: String
    ): String? {
        if (connector.authType != ConnectorAuthType.URL_PATH_TOKEN) return null
        if (!isValidPathTokenTemplate(connector.baseUrl, connector.preset)) return null
        if (!isValidPathTokenSecret(connector.preset, rawSecret)) return null
        val parsed = resolvedUrl.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        val pathOccurrences = parsed.encodedPath.windowed(PATH_TOKEN_PLACEHOLDER.length)
            .count { it == PATH_TOKEN_PLACEHOLDER }
        if (pathOccurrences != 1) return null
        val expanded = resolvedUrl.replace(PATH_TOKEN_PLACEHOLDER, rawSecret.trim())
        return expanded.toHttpUrlOrNull()?.takeIf {
            it.scheme == "https" && it.host == parsed.host && it.port == parsed.port &&
                it.username.isEmpty() && it.password.isEmpty()
        }?.toString()
    }

    fun migrateLegacyPathCredential(connector: SavedIntegrationConnector): LegacyConnectorPathCredential? {
        if (connector.authType != ConnectorAuthType.NONE) return null
        val descriptor = legacyPathDescriptor(connector) ?: return null
        if (!isValidPathTokenSecret(connector.preset, descriptor.secret)) return null
        val normalized = connector.copy(
            baseUrl = descriptor.templateUrl,
            authType = ConnectorAuthType.URL_PATH_TOKEN
        )
        return LegacyConnectorPathCredential(normalized, descriptor.secret)
    }

    /**
     * Backups never retain bot/webhook credentials embedded in older endpoint paths.
     * Imported connectors that require a Keystore secret remain disabled until recreated.
     */
    fun sanitizeConnectorForBackup(connector: SavedIntegrationConnector): SavedIntegrationConnector {
        val descriptor = legacyPathDescriptor(connector)
        if (descriptor != null) {
            return connector.copy(
                baseUrl = descriptor.templateUrl,
                authType = ConnectorAuthType.URL_PATH_TOKEN,
                maskedSecretTail = "",
                enabled = false
            )
        }
        return if (connector.authType != ConnectorAuthType.NONE) connector.copy(enabled = false) else connector
    }

    fun displayConnectorBaseUrl(connector: SavedIntegrationConnector): String =
        connector.baseUrl.replace(PATH_TOKEN_PLACEHOLDER, "••••")

    private data class LegacyPathDescriptor(val templateUrl: String, val secret: String)

    /**
     * Removes Keystore-backed credentials and common wire encodings from data exposed to the UI.
     * Covers URL-path, header, query-parameter, bearer, API-key and Basic authentication.
     */
    fun redactConnectorSecretEcho(
        value: String,
        connector: SavedIntegrationConnector?,
        rawSecret: String
    ): String {
        if (connector == null || connector.authType == ConnectorAuthType.NONE || rawSecret.isBlank()) return value

        val variants = linkedSetOf<String>()
        variants += rawSecret
        val bearerPayload = rawSecret.removePrefix("Bearer ").removePrefix("bearer ")
        if (bearerPayload.isNotBlank() && bearerPayload != rawSecret) variants += bearerPayload
        variants += java.net.URLEncoder.encode(rawSecret, StandardCharsets.UTF_8.name()).replace("+", "%20")
        variants += rawSecret.replace("/", "%2F", ignoreCase = true)
        variants += rawSecret.replace("/", "%252F", ignoreCase = true)
        variants += Base64.getEncoder().encodeToString(rawSecret.toByteArray(StandardCharsets.UTF_8))
        if (rawSecret.startsWith("Bearer ", ignoreCase = true)) {
            val bare = rawSecret.substringAfter(' ').trim()
            if (bare.isNotBlank()) {
                variants += bare
                variants += java.net.URLEncoder.encode(bare, StandardCharsets.UTF_8.name()).replace("+", "%20")
            }
        }

        val marker = "[REDACTED_CONNECTOR_SECRET]"
        return variants.asSequence()
            .filter { it.isNotBlank() }
            .sortedByDescending { it.length }
            .fold(value) { current, candidate -> current.replace(candidate, marker) }
    }

    private fun shouldExposeResponseHeader(name: String, connector: SavedIntegrationConnector?): Boolean {
        val normalized = name.trim().lowercase()
        val sensitiveNames = setOf(
            "authorization", "proxy-authorization", "cookie", "set-cookie",
            "www-authenticate", "proxy-authenticate", "api-key", "x-api-key",
            "x-auth-token", "x-access-token", "x-amz-security-token"
        )
        if (normalized in sensitiveNames) return false
        val configuredAuthHeader = connector?.authHeaderName?.trim().orEmpty()
        return connector?.authType == ConnectorAuthType.NONE ||
            configuredAuthHeader.isBlank() ||
            !normalized.equals(configuredAuthHeader, ignoreCase = true)
    }

    private fun legacyPathDescriptor(connector: SavedIntegrationConnector): LegacyPathDescriptor? {
        val url = connector.baseUrl.toHttpUrlOrNull() ?: return null
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.encodedQuery != null || url.encodedFragment != null
        ) return null
        val segments = url.pathSegments
        val (secret, templatePath) = when (connector.preset) {
            BuiltInConnectorPreset.TELEGRAM_BOT -> {
                if (url.host != "api.telegram.org" || segments.size != 1 ||
                    !segments[0].startsWith("bot") || segments[0] == "bot$PATH_TOKEN_PLACEHOLDER"
                ) return null
                segments[0].removePrefix("bot") to "/bot$PATH_TOKEN_PLACEHOLDER"
            }
            BuiltInConnectorPreset.SLACK_WEBHOOK -> {
                if (url.host != "hooks.slack.com" || segments.size != 4 || segments[0] != "services") return null
                segments.drop(1).joinToString("/") to "/services/$PATH_TOKEN_PLACEHOLDER"
            }
            BuiltInConnectorPreset.DISCORD_WEBHOOK -> {
                if (url.host != "discord.com" || segments.size != 4 ||
                    segments[0] != "api" || segments[1] != "webhooks"
                ) return null
                segments.drop(2).joinToString("/") to "/api/webhooks/$PATH_TOKEN_PLACEHOLDER"
            }
            else -> return null
        }
        val template = url.newBuilder().encodedPath(templatePath).build().toString()
        return LegacyPathDescriptor(template, secret)
    }

    /**
     * Parses header lines of form `Header-Name: Value` while rejecting CR/LF header injection.
     */
    fun parseHeadersBlock(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val idx = trimmed.indexOf(':')
            if (idx > 0) {
                val key = trimmed.substring(0, idx).trim().replace("\r", "").replace("\n", "")
                val value = trimmed.substring(idx + 1).trim().replace("\r", "").replace("\n", "")
                if (key.isNotBlank() && isSafeHeaderToken(key)) {
                    result[key] = value
                }
            }
        }
        return result
    }

    /**
     * Parses query param lines (`key=value` or `key=value&k2=v2`).
     */
    fun parseQueryParamsBlock(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        raw.split("\n", "&").forEach { token ->
            val trimmed = token.trim()
            if (trimmed.isEmpty()) return@forEach
            val idx = trimmed.indexOf('=')
            if (idx > 0) {
                val k = trimmed.substring(0, idx).trim()
                val v = trimmed.substring(idx + 1).trim()
                if (k.isNotBlank()) result[k] = v
            }
        }
        return result
    }

    private fun isSafeHeaderToken(name: String): Boolean =
        name.all { c -> c in '!'..'~' && c != ':' }

    /**
     * Builds a compliant GraphQL JSON payload `{"query": ..., "variables": ...}`.
     */
    fun buildGraphQlJsonBody(queryOrRawJson: String, variablesJson: String = ""): String {
        val trimmed = queryOrRawJson.trim()
        if (trimmed.startsWith("{")) {
            val existing = runCatching { jsonParser.parseToJsonElement(trimmed).jsonObject }.getOrNull()
            if (existing != null && "query" in existing) {
                if (variablesJson.isNotBlank() && "variables" !in existing) {
                    val varsEl = runCatching { jsonParser.parseToJsonElement(variablesJson.trim()).jsonObject }.getOrNull()
                    if (varsEl != null) {
                        val merged = buildJsonObject {
                            existing.forEach { (k, v) -> put(k, v) }
                            put("variables", varsEl)
                        }
                        return merged.toString()
                    }
                }
                return existing.toString()
            }
        }
        val payload = buildJsonObject {
            put("query", trimmed.ifBlank { "query { __typename }" })
            if (variablesJson.isNotBlank()) {
                val varsObj = runCatching { jsonParser.parseToJsonElement(variablesJson.trim()).jsonObject }.getOrNull()
                if (varsObj != null) {
                    put("variables", varsObj)
                }
            }
        }
        return payload.toString()
    }

    /**
     * Resolves a request URL against an optional SavedIntegrationConnector baseUrl.
     */
    fun resolveTargetUrl(rawUrl: String, connector: SavedIntegrationConnector?): String {
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val base = connector?.baseUrl?.trim()?.trimEnd('/').orEmpty()
        if (base.isBlank()) return trimmed
        if (trimmed.isBlank()) return base
        val rel = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return "$base$rel"
    }

    /**
     * Only the fixed Telegram text-send flow may carry this in-memory authorization bit.
     * Generic REST, agent and workflow requests leave it false by default.
     */
    fun isOwnerConfirmedTelegramSend(request: UniversalApiRequest): Boolean {
        val connector = request.connector ?: return false
        return request.ownerConfirmedTelegramSend &&
            !request.isLocalOnlyProject &&
            request.method.trim().equals("POST", ignoreCase = true) &&
            request.url.trim() == TelegramMessagingActions.SEND_MESSAGE_PATH &&
            connector.enabled &&
            !connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.TELEGRAM_BOT &&
            connector.authType == ConnectorAuthType.URL_PATH_TOKEN &&
            isValidPathTokenTemplate(connector.baseUrl, BuiltInConnectorPreset.TELEGRAM_BOT)
    }

    /**
     * Only the Integrations Hub may authorize one plain-text Discord webhook send.
     * Arbitrary routes, extra query options, headers, JSON fields and agent requests fail closed.
     */
    fun isOwnerConfirmedDiscordSend(request: UniversalApiRequest): Boolean {
        val connector = request.connector ?: return false
        return request.ownerConfirmedDiscordSend &&
            !request.isLocalOnlyProject &&
            request.method.trim().equals("POST", ignoreCase = true) &&
            request.url.isBlank() &&
            request.queryParams == mapOf("wait" to "true") &&
            request.headers.isEmpty() &&
            request.responseJsonPath.isBlank() &&
            connector.enabled &&
            !connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.DISCORD_WEBHOOK &&
            connector.authType == ConnectorAuthType.URL_PATH_TOKEN &&
            isValidPathTokenTemplate(connector.baseUrl, BuiltInConnectorPreset.DISCORD_WEBHOOK) &&
            DiscordMessagingActions.isSafeExecuteBody(request.body)
    }


    /**
     * A saved connector is a credential boundary. Its stored secret may only be sent
     * to the exact configured scheme, host, and port inside its owning project.
     */
    fun validateConnectorTargetUrl(
        rawUrl: String,
        connector: SavedIntegrationConnector,
        expectedProjectId: String? = null
    ): Result<String> = runCatching {
        require(connector.enabled) { "Connector is disabled." }
        if (expectedProjectId != null) {
            require(connector.projectId == expectedProjectId) {
                "Connector belongs to a different project; cross-project access is denied."
            }
        }
        val base = connector.baseUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Saved connector base URL is malformed.")
        val target = resolveTargetUrl(rawUrl, connector).toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Connector request URL is malformed.")
        require(base.username.isEmpty() && base.password.isEmpty() &&
            target.username.isEmpty() && target.password.isEmpty()) {
            "Connector URLs cannot contain embedded credentials."
        }
        require(target.scheme == base.scheme && target.host.equals(base.host, ignoreCase = true) && target.port == base.port) {
            "Blocked: saved credentials may only be sent to the connector's exact configured origin."
        }
        target.toString()
    }

    /**
     * Executes a real REST or GraphQL request with Keystore-backed auth, SSRF guard,
     * LOCAL-ONLY enforcement, and optional JSON dot-path extraction.
     */
    suspend fun executeUniversalRequest(
        request: UniversalApiRequest,
        vault: KeystoreSecretVault? = null,
        expectedProjectId: String? = null
    ): UniversalApiResponse = withContext(Dispatchers.IO) {
        if (request.isLocalOnlyProject) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Blocked: Active project is LOCAL-ONLY. Outbound REST/GraphQL calls are forbidden.",
                locationLabel = "LOCAL-ONLY Guard"
            )
        }

        val connector = request.connector
        val candidateTelegramUrl = resolveTargetUrl(request.url, connector).toHttpUrlOrNull()
        val isTelegramSendMessage = candidateTelegramUrl?.let {
            it.host == "api.telegram.org" && it.pathSegments.lastOrNull() == "sendMessage"
        } == true
        val approvedTelegramSend = isOwnerConfirmedTelegramSend(request)
        if ((isTelegramSendMessage || request.ownerConfirmedTelegramSend) && !approvedTelegramSend) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Blocked: Telegram sendMessage requires the Integrations Hub review and explicit owner confirmation.",
                locationLabel = "Telegram Messaging Confirmation Guard"
            )
        }

        val candidateDiscordUrl = resolveTargetUrl(request.url, connector).toHttpUrlOrNull()
        val isDiscordWebhookExecute = candidateDiscordUrl?.let {
            it.host == "discord.com" &&
                it.pathSegments.size >= 3 &&
                it.pathSegments[0] == "api" &&
                it.pathSegments[1] == "webhooks"
        } == true
        val approvedDiscordSend = isOwnerConfirmedDiscordSend(request)
        if ((isDiscordWebhookExecute || request.ownerConfirmedDiscordSend) && !approvedDiscordSend) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Blocked: Discord webhook sends require the Integrations Hub review and explicit owner confirmation.",
                locationLabel = "Discord Webhook Messaging Confirmation Guard"
            )
        }

        val resolvedUrl = if (connector != null) {
            validateConnectorTargetUrl(request.url, connector, expectedProjectId).getOrElse { error ->
                return@withContext UniversalApiResponse(
                    success = false,
                    errorMessage = error.message ?: "Connector target rejected.",
                    locationLabel = "Connector Origin / Project Guard"
                )
            }
        } else {
            resolveTargetUrl(request.url, null)
        }
        if (resolvedUrl.isBlank()) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Configure a valid HTTPS endpoint URL.",
                locationLabel = "HTTP Connector"
            )
        }

        val allowLocal = connector?.isLocalServer == true
        val urlCheck = SecurityEngine.validateEndpointUrl(resolvedUrl, markedAsLocalServer = allowLocal)
        if (!urlCheck.allowed) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = urlCheck.reason,
                locationLabel = "SSRF / TLS Guard"
            )
        }

        // Read secret strictly at dispatch time from Android Keystore. URL-path credentials
        // are expanded only for this in-memory dispatch and never copied into the workspace.
        val rawSecret = if (connector != null && connector.authType != ConnectorAuthType.NONE) {
            if (connector.usesOAuthTokens) {
                val secretVault = vault ?: return@withContext UniversalApiResponse(
                    success = false,
                    errorMessage = "OAuth credentials are unavailable. Reconnect the provider account.",
                    locationLabel = "OAuth Token Guard"
                )
                val tokenResult = when (connector.preset) {
                    BuiltInConnectorPreset.GITHUB ->
                        GitHubOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)
                    BuiltInConnectorPreset.SLACK_WEB_API ->
                        SlackOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)
                    BuiltInConnectorPreset.GITLAB ->
                        GitLabOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)
                    BuiltInConnectorPreset.MICROSOFT_GRAPH ->
                        MicrosoftGraphOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)
                    else -> Result.failure(IllegalStateException("This OAuth provider is not enabled for connector dispatch."))
                }
                val tokenFailure = tokenResult.exceptionOrNull()
                if (tokenFailure != null) {
                    return@withContext UniversalApiResponse(
                        success = false,
                        errorMessage = tokenFailure.message ?: "OAuth authorization needs attention.",
                        locationLabel = "OAuth Token Guard",
                        reauthorizationRequired = tokenFailure is OAuthReauthorizationRequiredException
                    )
                }
                tokenResult.getOrNull()?.trim().orEmpty()
            } else {
                vault?.readSecret(vaultSecretKey(connector.id))?.trim().orEmpty()
            }
        } else {
            ""
        }
        if (connector != null && connector.authType != ConnectorAuthType.NONE && rawSecret.isBlank()) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = if (connector?.usesOAuthTokens == true) "OAuth access token is unavailable. Reconnect the provider account." else "Connector credential is unavailable in Android Keystore. Re-enter it before retrying.",
                locationLabel = "Connector Credential Guard",
                reauthorizationRequired = connector?.usesOAuthTokens == true
            )
        }
        if (connector?.authType == ConnectorAuthType.URL_PATH_TOKEN &&
            !isValidPathTokenSecret(connector.preset, rawSecret)
        ) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Stored URL-path credential is invalid for this connector. Recreate it with the current token.",
                locationLabel = "Connector Credential Guard"
            )
        }
        val dispatchUrl = if (connector?.authType == ConnectorAuthType.URL_PATH_TOKEN) {
            buildPathTokenRequestUrl(resolvedUrl, connector, rawSecret)
                ?: return@withContext UniversalApiResponse(
                    success = false,
                    errorMessage = "URL-path credential placeholder or origin is invalid.",
                    locationLabel = "Connector Credential Guard"
                )
        } else resolvedUrl
        val dispatchUrlCheck = SecurityEngine.validateEndpointUrl(dispatchUrl, markedAsLocalServer = allowLocal)
        if (!dispatchUrlCheck.allowed) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = dispatchUrlCheck.reason,
                locationLabel = "SSRF / TLS Guard"
            )
        }
        val parsedHttpUrl = dispatchUrl.toHttpUrlOrNull()
            ?: return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Malformed HTTP(S) URL.",
                locationLabel = "URL Validator"
            )
        if (request.body.toByteArray(StandardCharsets.UTF_8).size > MAX_HTTP_REQUEST_BYTES ||
            request.graphqlVariables.toByteArray(StandardCharsets.UTF_8).size > MAX_HTTP_REQUEST_BYTES
        ) {
            return@withContext UniversalApiResponse(
                success = false,
                errorMessage = "Request body exceeds the 512 KB connector limit.",
                locationLabel = "HTTP Request Size Guard"
            )
        }

        val mergedQuery = linkedMapOf<String, String>()
        connector?.defaultQueryParams?.let { mergedQuery.putAll(it) }
        mergedQuery.putAll(request.queryParams)
        if (connector?.authType == ConnectorAuthType.QUERY_PARAM_KEY && rawSecret.isNotBlank()) {
            val paramName = connector.authQueryParamName.ifBlank { "api_key" }
            mergedQuery[paramName] = rawSecret
        }

        val finalUrlBuilder = parsedHttpUrl.newBuilder()
        mergedQuery.forEach { (k, v) ->
            if (k.isNotBlank()) finalUrlBuilder.setQueryParameter(k, v)
        }
        val finalUrl = finalUrlBuilder.build()

        val mergedHeaders = linkedMapOf<String, String>()
        connector?.defaultHeaders?.let { mergedHeaders.putAll(it) }
        mergedHeaders.putAll(request.headers)

        // Apply connector authentication header
        if (connector != null && rawSecret.isNotBlank()) {
            when (connector.authType) {
                ConnectorAuthType.BEARER_TOKEN -> {
                    val headerName = connector.authHeaderName.ifBlank { "Authorization" }
                    mergedHeaders[headerName] = if (rawSecret.startsWith("Bearer ", ignoreCase = true)) {
                        rawSecret
                    } else {
                        "Bearer $rawSecret"
                    }
                }
                ConnectorAuthType.API_KEY_HEADER -> {
                    val headerName = connector.authHeaderName.ifBlank { "X-API-Key" }
                    mergedHeaders[headerName] = rawSecret
                }
                ConnectorAuthType.BASIC_AUTH -> {
                    val encoded = Base64.getEncoder().encodeToString(rawSecret.toByteArray(StandardCharsets.UTF_8))
                    mergedHeaders["Authorization"] = "Basic $encoded"
                }
                ConnectorAuthType.NONE, ConnectorAuthType.QUERY_PARAM_KEY, ConnectorAuthType.URL_PATH_TOKEN -> Unit
            }
        }

        val normalizedMethod = request.method.trim().uppercase().ifBlank { "GET" }
        val okMethod = if (normalizedMethod == "GRAPHQL") "POST" else normalizedMethod

        val reqBuilder = Request.Builder().url(finalUrl)
        mergedHeaders.forEach { (k, v) ->
            val safeKey = k.replace("\r", "").replace("\n", "").trim()
            val safeVal = v.replace("\r", "").replace("\n", "").trim()
            if (safeKey.isNotBlank() && isSafeHeaderToken(safeKey)) {
                reqBuilder.header(safeKey, safeVal)
            }
        }
        if (!mergedHeaders.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
            reqBuilder.header("User-Agent", "Ritav-AgiAgent-Android/3.0")
        }

        when (okMethod) {
            "GET" -> reqBuilder.get()
            "DELETE" -> {
                if (request.body.isNotBlank()) {
                    reqBuilder.delete(request.body.toRequestBody(jsonMediaType))
                } else {
                    reqBuilder.delete()
                }
            }
            "POST", "PUT", "PATCH" -> {
                val wireBody = if (normalizedMethod == "GRAPHQL") {
                    buildGraphQlJsonBody(request.body, request.graphqlVariables)
                } else {
                    request.body.ifBlank { "{}" }
                }
                val contentTypeHeader = mergedHeaders.entries.firstOrNull {
                    it.key.equals("Content-Type", ignoreCase = true)
                }?.value
                val mediaType = when {
                    normalizedMethod == "GRAPHQL" -> jsonMediaType
                    contentTypeHeader != null -> runCatching { contentTypeHeader.toMediaType() }.getOrDefault(jsonMediaType)
                    wireBody.trimStart().startsWith("{") || wireBody.trimStart().startsWith("[") -> jsonMediaType
                    else -> textMediaType
                }
                reqBuilder.method(okMethod, wireBody.toRequestBody(mediaType))
            }
            else -> reqBuilder.get()
        }

        val started = System.currentTimeMillis()
        runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                val rawRespBody = redactConnectorSecretEcho(
                    BoundedHttpResponseReader.readUtf8(resp.body, MAX_HTTP_RESPONSE_BYTES), connector, rawSecret
                )
                val safeHeaders = linkedMapOf<String, String>()
                resp.headers.names().take(12).forEach { name ->
                    if (shouldExposeResponseHeader(name, connector)) {
                        safeHeaders[name] = redactConnectorSecretEcho(resp.headers[name].orEmpty(), connector, rawSecret)
                    }
                }
                val extracted = if (request.responseJsonPath.isNotBlank() && rawRespBody.isNotBlank()) {
                    extractJsonDotPath(rawRespBody, request.responseJsonPath)
                } else {
                    null
                }
                val loc = "${if (normalizedMethod == "GRAPHQL") "GraphQL" else "HTTP"} (${finalUrl.host})"
                if (resp.isSuccessful) {
                    UniversalApiResponse(
                        success = true,
                        httpCode = resp.code,
                        latencyMs = elapsed,
                        responseBody = rawRespBody.take(12_000),
                        extractedValue = extracted,
                        responseHeaders = safeHeaders,
                        locationLabel = loc
                    )
                } else {
                    UniversalApiResponse(
                        success = false,
                        httpCode = resp.code,
                        latencyMs = elapsed,
                        responseBody = rawRespBody.take(4_000),
                        extractedValue = extracted,
                        responseHeaders = safeHeaders,
                        errorMessage = "HTTP ${resp.code}: ${rawRespBody.take(280).ifBlank { resp.message }}",
                        locationLabel = loc
                    )
                }
            }
        }.getOrElse { err ->
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            UniversalApiResponse(
                success = false,
                latencyMs = elapsed,
                errorMessage = if (connector != null && connector.authType != ConnectorAuthType.NONE) {
                    "Connector request failed; transport details were redacted to protect its authentication credential."
                } else err.message ?: err.javaClass.simpleName,
                locationLabel = "HTTP (${finalUrl.host})"
            )
        }
    }

    /**
     * Extracts a nested value from a JSON object/array using dot-path syntax
     * (e.g. `data.user.login` or `items.0.title`).
     */
    fun extractJsonDotPath(jsonText: String, dotPath: String): String? {
        val cleanPath = dotPath.trim().removePrefix("$.")
        if (cleanPath.isBlank() || jsonText.isBlank()) return null

        val trimmed = jsonText.trim()
        val objIdx = trimmed.indexOf('{')
        val arrIdx = trimmed.indexOf('[')
        val startIdx = when {
            objIdx >= 0 && arrIdx >= 0 -> minOf(objIdx, arrIdx)
            objIdx >= 0 -> objIdx
            arrIdx >= 0 -> arrIdx
            else -> return null
        }
        val slice = trimmed.substring(startIdx)
        var current: JsonElement = runCatching {
            jsonParser.parseToJsonElement(slice)
        }.getOrNull() ?: return null

        val segments = cleanPath.split(".").filter { it.isNotBlank() }
        for (segment in segments) {
            current = when (current) {
                is JsonObject -> current[segment] ?: return null
                is JsonArray -> {
                    val idx = segment.toIntOrNull() ?: return null
                    if (idx in 0 until current.size) current[idx] else return null
                }
                else -> return null
            }
            if (current is JsonNull) return null
        }
        return when (val finalEl = current) {
            is JsonPrimitive -> finalEl.contentOrNull
            else -> finalEl.toString()
        }
    }

    /**
     * Computes a real lowercase hex HMAC-SHA256 digest for webhook signing (GitHub / Slack / Stripe style).
     */
    fun computeWebhookHmacSha256(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time HMAC-SHA256 webhook signature verifier.
     * Accepts either `sha256=<hex>` or raw `<hex>`.
     */
    fun verifyWebhookHmacSha256(
        payload: String,
        secret: String,
        receivedSignature: String
    ): Boolean {
        if (secret.isBlank() || receivedSignature.isBlank()) return false
        val normalized = receivedSignature.trim().removePrefix("sha256=").removePrefix("SHA256=").lowercase()
        val expected = computeWebhookHmacSha256(payload, secret)
        if (normalized.length != expected.length) return false
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            normalized.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    /**
     * Parses an OpenAPI 3.x or Swagger 2.0 JSON specification into executable endpoints
     * ready to spawn as pre-configured Blueprint HTTP_REQUEST nodes.
     */
    fun parseOpenApiSpecJson(rawJson: String): Result<ParsedOpenApiSpec> = runCatching {
        require(rawJson.isNotBlank()) { "OpenAPI specification JSON is empty." }
        require(rawJson.length <= MAX_OPENAPI_BYTES) { "OpenAPI JSON exceeds 2MB safety limit." }

        val root = jsonParser.parseToJsonElement(rawJson.trim()).jsonObject
        val isOpenApi3 = "openapi" in root
        val isSwagger2 = "swagger" in root
        require(isOpenApi3 || isSwagger2 || "paths" in root) {
            "Not a valid OpenAPI 3.x / Swagger 2.0 JSON document (missing 'openapi'/'paths')."
        }

        val info = root["info"] as? JsonObject
        val title = info?.str("title").orEmpty().ifBlank { "Imported API" }
        val version = info?.str("version").orEmpty().ifBlank {
            root.str("openapi").ifBlank { root.str("swagger").ifBlank { "3.0" } }
        }

        val baseUrl = if (isOpenApi3) {
            val servers = root["servers"] as? JsonArray
            val firstServer = (servers?.firstOrNull() as? JsonObject)?.str("url").orEmpty().trim()
            firstServer.trimEnd('/')
        } else {
            val host = root.str("host").trim()
            val schemes = root["schemes"] as? JsonArray
            val scheme = (schemes?.firstOrNull() as? JsonPrimitive)?.contentOrNull.orEmpty().ifBlank { "https" }
            val basePath = root.str("basePath").trim().trimEnd('/')
            if (host.isNotBlank()) "$scheme://$host$basePath" else ""
        }

        val pathsObj = root["paths"] as? JsonObject
            ?: error("OpenAPI spec contains no 'paths' object.")

        val allowedMethods = setOf("get", "post", "put", "patch", "delete")
        val endpoints = mutableListOf<OpenApiEndpointAction>()
        for ((path, pathVal) in pathsObj) {
            val pathItem = pathVal as? JsonObject ?: continue
            for ((rawMethod, opVal) in pathItem) {
                if (rawMethod.lowercase() !in allowedMethods) continue
                val opObj = opVal as? JsonObject ?: continue
                val opId = opObj.str("operationId").ifBlank {
                    "${rawMethod.uppercase()} $path"
                }
                val summary = opObj.str("summary").ifBlank {
                    opObj.str("description").take(120)
                }
                val hasBody = "requestBody" in opObj ||
                    rawMethod.lowercase() in setOf("post", "put", "patch")
                val normalizedPath = if (path.startsWith("/")) path else "/$path"
                val fullUrl = if (baseUrl.isNotBlank()) "$baseUrl$normalizedPath" else normalizedPath
                endpoints.add(
                    OpenApiEndpointAction(
                        method = rawMethod.uppercase(),
                        path = normalizedPath,
                        fullUrl = fullUrl,
                        operationId = opId,
                        summary = summary,
                        hasRequestBody = hasBody
                    )
                )
            }
        }
        require(endpoints.isNotEmpty()) { "No HTTP endpoints (GET/POST/PUT/PATCH/DELETE) found in OpenAPI spec." }

        ParsedOpenApiSpec(
            title = title,
            version = version,
            baseUrl = baseUrl,
            endpoints = endpoints.sortedWith(compareBy({ it.path }, { it.method }))
        )
    }

    /**
     * Fetches an OpenAPI 3.x / Swagger 2.0 JSON spec from a remote HTTPS URL (blocked on LOCAL-ONLY projects).
     */
    suspend fun fetchAndParseOpenApiFromUrl(
        specUrl: String,
        isLocalOnlyProject: Boolean
    ): Result<ParsedOpenApiSpec> = withContext(Dispatchers.IO) {
        if (isLocalOnlyProject) {
            return@withContext Result.failure(
                IllegalStateException("Blocked: Active project is LOCAL-ONLY. Import OpenAPI JSON from local file or paste instead.")
            )
        }
        val check = SecurityEngine.validateEndpointUrl(specUrl, markedAsLocalServer = false)
        if (!check.allowed) {
            return@withContext Result.failure(IllegalArgumentException(check.reason))
        }
        val resp = executeUniversalRequest(
            request = UniversalApiRequest(
                url = specUrl.trim(),
                method = "GET",
                headers = mapOf("Accept" to "application/json"),
                isLocalOnlyProject = false
            )
        )
        if (!resp.success) {
            return@withContext Result.failure(IllegalStateException(resp.errorMessage ?: "Failed to fetch OpenAPI JSON"))
        }
        parseOpenApiSpecJson(resp.responseBody)
    }
}
