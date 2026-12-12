package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets

/**
 * Owner-confirmed plain-text messages through one saved Discord incoming webhook.
 * The webhook URL token remains in Android Keystore and is expanded only in memory.
 */
object DiscordMessagingActions {
    /** The saved connector base URL is the complete webhook path; no caller path is accepted. */
    const val EXECUTE_PATH = ""
    const val MAX_MESSAGE_LENGTH = 2_000
    private const val MAX_RESPONSE_BYTES = 16 * 1024

    private val snowflakePattern = Regex("^[1-9][0-9]{14,23}$")

    fun canSendMessage(connector: SavedIntegrationConnector): Boolean =
        connector.enabled &&
            !connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.DISCORD_WEBHOOK &&
            connector.authType == ConnectorAuthType.URL_PATH_TOKEN &&
            IntegrationConnectorEngine.isValidPathTokenTemplate(
                connector.baseUrl,
                BuiltInConnectorPreset.DISCORD_WEBHOOK
            )

    fun buildExecuteBody(message: String): Result<String> = runCatching {
        val normalized = validateMessage(message)
        buildJsonObject {
            put("content", normalized)
            // Prevent accidental @everyone, role and user mention notifications.
            put("allowed_mentions", buildJsonObject {
                put("parse", buildJsonArray {})
            })
        }.toString()
    }

    /** Prevents the owner-confirmation bit from authorizing arbitrary webhook JSON. */
    fun isSafeExecuteBody(rawJson: String): Boolean = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= 8 * 1024)
        val body = Json.parseToJsonElement(rawJson) as? JsonObject ?: return@runCatching false
        require(body.keys == setOf("content", "allowed_mentions"))
        val content = body["content"]?.jsonPrimitive?.contentOrNull ?: return@runCatching false
        validateMessage(content)
        val mentions = body["allowed_mentions"] as? JsonObject ?: return@runCatching false
        require(mentions.keys == setOf("parse"))
        val parse = mentions["parse"] as? JsonArray ?: return@runCatching false
        parse.isEmpty()
    }.getOrDefault(false)

    private fun validateMessage(message: String): String {
        val normalized = message.trim()
        require(normalized.isNotEmpty()) { "Write a message before reviewing it." }
        require(normalized.length <= MAX_MESSAGE_LENGTH) {
            "Discord messages are limited to $MAX_MESSAGE_LENGTH characters in Ritav."
        }
        require(normalized.none {
            it.isISOControl() && it != '\n' && it != '\r' && it != '\t'
        }) { "The message contains unsupported control characters." }
        return normalized
    }

    /** Execute Webhook with wait=true returns a Message object; accept only a positive snowflake. */
    fun parseExecuteResponse(rawJson: String): Result<Unit> = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "Discord response exceeded the configured size limit."
        }
        val response = Json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Discord returned an invalid message receipt.")
        val messageId = response["id"]?.jsonPrimitive?.contentOrNull
        require(messageId != null && snowflakePattern.matches(messageId)) {
            "Discord did not return a valid message receipt."
        }
        Unit
    }
}
