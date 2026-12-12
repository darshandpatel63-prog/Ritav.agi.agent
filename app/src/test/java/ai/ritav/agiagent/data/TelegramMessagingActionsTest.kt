package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramMessagingActionsTest {
    private fun connector(
        baseUrl: String = "https://api.telegram.org/bot__RITAV_SECRET_PATH__",
        enabled: Boolean = true,
        authType: ConnectorAuthType = ConnectorAuthType.URL_PATH_TOKEN,
        preset: BuiltInConnectorPreset = BuiltInConnectorPreset.TELEGRAM_BOT
    ) = SavedIntegrationConnector(
        id = "telegram-bot-test",
        projectId = "project-test",
        name = "Telegram bot",
        preset = preset,
        baseUrl = baseUrl,
        authType = authType,
        enabled = enabled
    )

    @Test
    fun outboundMessagingRequiresAnEnabledOfficialTelegramBotConnector() {
        assertTrue(TelegramMessagingActions.canSendMessage(connector()))
        assertFalse(TelegramMessagingActions.canSendMessage(connector(enabled = false)))
        assertFalse(TelegramMessagingActions.canSendMessage(connector(authType = ConnectorAuthType.NONE)))
        assertFalse(TelegramMessagingActions.canSendMessage(connector(preset = BuiltInConnectorPreset.DISCORD_WEBHOOK)))
        assertFalse(TelegramMessagingActions.canSendMessage(connector(baseUrl = "https://api.telegram.org.evil/bot__RITAV_SECRET_PATH__")))
        assertFalse(TelegramMessagingActions.canSendMessage(connector(baseUrl = "https://example.org/bot__RITAV_SECRET_PATH__")))
    }

    @Test
    fun messageBodyUsesValidatedChatTargetAndJsonEscaping() {
        val body = TelegramMessagingActions.buildSendMessageBody(
            chatId = " @RitavUpdates ",
            message = "Hello Ritav\nJSON \"quoted\" text"
        ).getOrThrow()
        val json = Json.parseToJsonElement(body).jsonObject
        assertEquals("@RitavUpdates", json["chat_id"]?.jsonPrimitive?.content)
        assertEquals("Hello Ritav\nJSON \"quoted\" text", json["text"]?.jsonPrimitive?.content)
        assertEquals("/sendMessage", TelegramMessagingActions.SEND_MESSAGE_PATH)
    }

    @Test
    fun acceptsPositiveAndNegativeNumericChatIdsAndPublicUsernames() {
        listOf("123456789", "-1001234567890", "@RitavUpdates").forEach { chat ->
            assertTrue(TelegramMessagingActions.buildSendMessageBody(chat, "hello").isSuccess)
        }
    }

    @Test
    fun rejectsMalformedChatTargetsEmptyMessagesAndUnsafeContent() {
        listOf("", "0", "-0", "00123", "+123", "@ab", "@_hidden", "https://t.me/name", "123/extra", "9223372036854775808")
            .forEach { chat ->
                assertTrue(TelegramMessagingActions.buildSendMessageBody(chat, "hello").isFailure)
            }
        assertTrue(TelegramMessagingActions.buildSendMessageBody("123456789", " \n ").isFailure)
        assertTrue(TelegramMessagingActions.buildSendMessageBody("123456789", "x".repeat(4_097)).isFailure)
        assertTrue(TelegramMessagingActions.buildSendMessageBody("123456789", "hello\u0000world").isFailure)
    }

    @Test
    fun deliveryRequiresOkTrueAndPositiveMessageIdWithoutLeakingProviderErrors() {
        assertTrue(
            TelegramMessagingActions.parseSendMessageResponse(
                """{"ok":true,"result":{"message_id":42,"date":1700000000}}"""
            ).isSuccess
        )
        val rejected = TelegramMessagingActions.parseSendMessageResponse(
            """{"ok":false,"error_code":403,"description":"private provider detail"}"""
        )
        assertTrue(rejected.isFailure)
        assertTrue(rejected.exceptionOrNull() is TelegramMessageRejectedException)
        assertTrue(rejected.exceptionOrNull()?.message.orEmpty().contains("Start the bot"))
        assertFalse(rejected.exceptionOrNull()?.message.orEmpty().contains("private provider detail"))
        assertTrue(TelegramMessagingActions.parseSendMessageResponse("""{"ok":true,"result":{}}""").isFailure)
        assertTrue(TelegramMessagingActions.parseSendMessageResponse("not-json").isFailure)
        assertTrue(TelegramMessagingActions.parseSendMessageResponse(" ".repeat(16_385)).isFailure)
    }

    @Test
    fun genericWorkflowRequestsCannotBypassTelegramSendConfirmation() {
        val saved = connector()
        val allowed = UniversalApiRequest(
            url = TelegramMessagingActions.SEND_MESSAGE_PATH,
            method = "POST",
            connector = saved,
            isLocalOnlyProject = false,
            ownerConfirmedTelegramSend = true
        )
        assertTrue(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(ownerConfirmedTelegramSend = false)))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(method = "GET")))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(url = "/getUpdates")))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(connector = saved.copy(enabled = false))))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(isLocalOnlyProject = true)))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedTelegramSend(allowed.copy(connector = null)))
    }
}
