package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets

/**
 * Owner-confirmed Slack user-token messaging.
 *
 * This is intentionally separate from SlackReadOnlyActions: one explicit user
 * review is required for every outbound message. It accepts only a validated
 * Slack channel ID and a fixed API method, never an arbitrary URL or method.
 */
class SlackMessageRejectedException(message: String) : IllegalStateException(message)

object SlackMessagingActions {
    const val POST_MESSAGE_PATH = "/chat.postMessage"
    const val REQUIRED_SCOPE = "chat:write"
    const val MAX_MESSAGE_LENGTH = 4_000
    private const val MAX_RESPONSE_BYTES = 16 * 1024

    private val channelIdPattern = Regex("^[CDG][A-Z0-9]{8,31}$")

    fun canSendMessage(connector: SavedIntegrationConnector): Boolean =
        connector.enabled &&
            connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.SLACK_WEB_API &&
            SlackReadOnlyActions.isOfficialApiBaseUrl(connector.baseUrl) &&
            REQUIRED_SCOPE in connector.oauthGrantedScopes

    fun buildPostMessageBody(channelId: String, message: String): Result<String> = runCatching {
        val normalizedChannel = channelId.trim()
        require(channelIdPattern.matches(normalizedChannel)) {
            "Enter a valid Slack channel or conversation ID."
        }
        val normalizedMessage = message.trim()
        require(normalizedMessage.isNotEmpty()) {
            "Write a message before reviewing it."
        }
        require(normalizedMessage.length <= MAX_MESSAGE_LENGTH) {
            "Slack messages are limited to $MAX_MESSAGE_LENGTH characters in Ritav."
        }
        require(normalizedMessage.none {
            it.isISOControl() && it != '\n' && it != '\r' && it != '\t'
        }) {
            "The message contains unsupported control characters."
        }
        buildJsonObject {
            put("channel", normalizedChannel)
            put("text", normalizedMessage)
        }.toString()
    }

    /**
     * Slack may return HTTP 200 with {"ok":false}. Treat only ok:true as sent.
     * Never expose the provider's raw response or arbitrary error description.
     */
    fun parsePostMessageResponse(rawJson: String): Result<Unit> = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "Slack response exceeded the configured size limit."
        }
        val response = Json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Slack returned an invalid message response.")
        val ok = response["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) {
            val errorCode = response["error"]?.jsonPrimitive?.contentOrNull
            val safeMessage = when (errorCode) {
                "missing_scope" ->
                    "Slack rejected the message because chat:write permission is missing. Reauthorize the Slack connector."
                "not_in_channel", "channel_not_found" ->
                    "Slack could not post to that conversation. Check the ID and confirm the connected user can access it."
                "restricted_action", "no_permission" ->
                    "Slack does not allow the connected user to post in that conversation."
                "ratelimited", "rate_limited" ->
                    "Slack rate-limited this message. Wait before trying again."
                else ->
                    "Slack did not confirm that the message was sent. Check the connector and conversation permissions."
            }
            throw SlackMessageRejectedException(safeMessage)
        }
        Unit
    }
}
