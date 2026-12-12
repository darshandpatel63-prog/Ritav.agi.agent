package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets

/**
 * Owner-confirmed Telegram Bot API text messaging.
 *
 * The action is bound to one saved Telegram bot connector and the fixed
 * sendMessage method. It is deliberately not exposed as a generic workflow tool.
 */
class TelegramMessageRejectedException(message: String) : IllegalStateException(message)

object TelegramMessagingActions {
    const val SEND_MESSAGE_PATH = "/sendMessage"
    const val MAX_MESSAGE_LENGTH = 4_096
    private const val MAX_RESPONSE_BYTES = 16 * 1024

    private val numericChatIdPattern = Regex("^-?[1-9][0-9]{0,18}$")
    private val publicUsernamePattern = Regex("^@[A-Za-z][A-Za-z0-9_]{4,31}$")

    fun canSendMessage(connector: SavedIntegrationConnector): Boolean =
        connector.enabled &&
            !connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.TELEGRAM_BOT &&
            connector.authType == ConnectorAuthType.URL_PATH_TOKEN &&
            IntegrationConnectorEngine.isValidPathTokenTemplate(
                connector.baseUrl,
                BuiltInConnectorPreset.TELEGRAM_BOT
            )

    fun buildSendMessageBody(chatId: String, message: String): Result<String> = runCatching {
        val normalizedChat = chatId.trim()
        val numericId = normalizedChat.toLongOrNull()
        val validNumericId = numericId != null &&
            numericId != 0L &&
            numericChatIdPattern.matches(normalizedChat) &&
            numericId.toString() == normalizedChat
        require(validNumericId || publicUsernamePattern.matches(normalizedChat)) {
            "Enter a valid Telegram numeric chat ID or public @username."
        }

        val normalizedMessage = message.trim()
        require(normalizedMessage.isNotEmpty()) {
            "Write a message before reviewing it."
        }
        require(normalizedMessage.length <= MAX_MESSAGE_LENGTH) {
            "Telegram messages are limited to $MAX_MESSAGE_LENGTH characters in Ritav."
        }
        require(normalizedMessage.none { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }) {
            "The message contains unsupported control characters."
        }

        buildJsonObject {
            put("chat_id", normalizedChat)
            put("text", normalizedMessage)
        }.toString()
    }

    /**
     * Telegram confirms sendMessage with ok:true and a returned Message object.
     * Require a positive message_id; never show raw provider error descriptions.
     */
    fun parseSendMessageResponse(rawJson: String): Result<Unit> = runCatching {
        require(rawJson.toByteArray(StandardCharsets.UTF_8).size <= MAX_RESPONSE_BYTES) {
            "Telegram response exceeded the configured size limit."
        }
        val response = Json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Telegram returned an invalid message response.")

        val ok = response["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) {
            val errorCode = response["error_code"]?.jsonPrimitive?.intOrNull
            val safeMessage = when (errorCode) {
                400 -> "Telegram rejected the chat ID or message. Check the recipient and message text."
                401 -> "Telegram rejected the bot token. Re-enter the token in the saved connector."
                403 -> "The bot cannot post to this chat. Start the bot, add it to the group, or check its posting permissions."
                429 -> "Telegram rate-limited this message. Wait before trying again."
                else -> "Telegram did not confirm that the message was sent. Check the bot and recipient permissions."
            }
            throw TelegramMessageRejectedException(safeMessage)
        }

        val result = response["result"] as? JsonObject
            ?: throw IllegalArgumentException("Telegram did not return a message receipt.")
        val messageId = result["message_id"]?.jsonPrimitive?.longOrNull
        require(messageId != null && messageId > 0L) {
            "Telegram returned an unrecognized message receipt."
        }
        Unit
    }
}
