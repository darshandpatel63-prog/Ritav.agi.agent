package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordMessagingActionsTest {
    private fun connector(
        baseUrl: String = "https://discord.com/api/webhooks/__RITAV_SECRET_PATH__",
        enabled: Boolean = true,
        authType: ConnectorAuthType = ConnectorAuthType.URL_PATH_TOKEN,
        preset: BuiltInConnectorPreset = BuiltInConnectorPreset.DISCORD_WEBHOOK
    ) = SavedIntegrationConnector(
        id = "discord-webhook-test",
        projectId = "project-test",
        name = "Discord webhook",
        preset = preset,
        baseUrl = baseUrl,
        authType = authType,
        enabled = enabled
    )

    @Test
    fun outboundMessagingRequiresAnEnabledOfficialDiscordWebhookConnector() {
        assertTrue(DiscordMessagingActions.canSendMessage(connector()))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(enabled = false)))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(authType = ConnectorAuthType.NONE)))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(preset = BuiltInConnectorPreset.TELEGRAM_BOT)))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(baseUrl = "https://discord.com.evil/api/webhooks/__RITAV_SECRET_PATH__")))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(baseUrl = "https://example.org/api/webhooks/__RITAV_SECRET_PATH__")))
        assertFalse(DiscordMessagingActions.canSendMessage(connector(baseUrl = "https://discord.com/api/webhooks/__RITAV_SECRET_PATH__/extra")))
    }

    @Test
    fun messageBodyUsesOnlyPlainTextAndDisablesAllMentionParsing() {
        val body = DiscordMessagingActions.buildExecuteBody(
            "  Hello Discord\nJSON \"quoted\" @everyone  "
        ).getOrThrow()
        val json = Json.parseToJsonElement(body).jsonObject
        assertEquals("Hello Discord\nJSON \"quoted\" @everyone", json["content"]?.jsonPrimitive?.content)
        assertTrue(json["allowed_mentions"]?.jsonObject?.get("parse")?.jsonArray?.isEmpty() == true)
        assertEquals("", DiscordMessagingActions.EXECUTE_PATH)
        assertTrue(DiscordMessagingActions.isSafeExecuteBody(body))
    }

    @Test
    fun rejectsEmptyOversizedAndUnsafeMessageText() {
        assertTrue(DiscordMessagingActions.buildExecuteBody(" \n ").isFailure)
        assertTrue(DiscordMessagingActions.buildExecuteBody("x".repeat(2_001)).isFailure)
        assertTrue(DiscordMessagingActions.buildExecuteBody("hello\u0000world").isFailure)
        assertFalse(DiscordMessagingActions.isSafeExecuteBody(
            """{"content":"@everyone","allowed_mentions":{"parse":["everyone"]}}"""
        ))
        assertFalse(DiscordMessagingActions.isSafeExecuteBody(
            """{"content":"hello","allowed_mentions":{"parse":[],"users":["123"]}}"""
        ))
        assertFalse(DiscordMessagingActions.isSafeExecuteBody("""{"content":"hello","embeds":[]}"""))
    }

    @Test
    fun deliveryRequiresAValidDiscordMessageSnowflakeReceipt() {
        assertTrue(DiscordMessagingActions.parseExecuteResponse(
            """{"id":"123456789012345678","channel_id":"223456789012345678","content":"hello"}"""
        ).isSuccess)
        listOf(
            """{"id":"0"}""",
            """{"id":"00000000000000001"}""",
            """{"id":"not-a-snowflake"}""",
            """{"message":"Unknown Webhook","code":10015}""",
            "not-json",
            " ".repeat(16_385)
        ).forEach { assertTrue(DiscordMessagingActions.parseExecuteResponse(it).isFailure) }
    }

    @Test
    fun genericWorkflowRequestsCannotBypassDiscordWebhookConfirmation() {
        val saved = connector()
        val allowed = UniversalApiRequest(
            url = DiscordMessagingActions.EXECUTE_PATH,
            method = "POST",
            queryParams = mapOf("wait" to "true"),
            body = DiscordMessagingActions.buildExecuteBody("Hello").getOrThrow(),
            connector = saved,
            isLocalOnlyProject = false,
            ownerConfirmedDiscordSend = true
        )
        assertTrue(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(ownerConfirmedDiscordSend = false)))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(method = "GET")))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(queryParams = emptyMap())))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(url = "/execute")))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(body = """{"content":"@everyone"}""")))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(connector = saved.copy(enabled = false))))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(isLocalOnlyProject = true)))
        assertFalse(IntegrationConnectorEngine.isOwnerConfirmedDiscordSend(allowed.copy(connector = null)))
    }
}
