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

class SlackMessagingActionsTest {
    private fun connector(
        baseUrl: String = "https://slack.com/api",
        scopes: List<String> = listOf("chat:write"),
        enabled: Boolean = true,
        usesOAuth: Boolean = true,
        preset: BuiltInConnectorPreset = BuiltInConnectorPreset.SLACK_WEB_API
    ) = SavedIntegrationConnector(
        id = "slack-user-test",
        projectId = "project-test",
        name = "Slack user",
        preset = preset,
        baseUrl = baseUrl,
        authType = ConnectorAuthType.BEARER_TOKEN,
        usesOAuthTokens = usesOAuth,
        oauthGrantedScopes = scopes,
        enabled = enabled
    )

    @Test
    fun outboundMessagingRequiresEnabledOfficialSlackOAuthConnectorAndExactScope() {
        assertTrue(SlackMessagingActions.canSendMessage(connector()))
        assertFalse(SlackMessagingActions.canSendMessage(connector(scopes = listOf("channels:read"))))
        assertFalse(SlackMessagingActions.canSendMessage(connector(enabled = false)))
        assertFalse(SlackMessagingActions.canSendMessage(connector(usesOAuth = false)))
        assertFalse(SlackMessagingActions.canSendMessage(connector(preset = BuiltInConnectorPreset.DISCORD_WEBHOOK)))
        assertFalse(SlackMessagingActions.canSendMessage(connector(baseUrl = "https://slack.com/api.evil")))
    }

    @Test
    fun messageBodyUsesOnlyValidatedConversationIdAndJsonEscaping() {
        val body = SlackMessagingActions.buildPostMessageBody(
            channelId = " C012ABCDEF3 ",
            message = "Hello Ritav\nJSON \"quoted\" text"
        ).getOrThrow()
        val json = Json.parseToJsonElement(body).jsonObject
        assertEquals("C012ABCDEF3", json["channel"]?.jsonPrimitive?.content)
        assertEquals("Hello Ritav\nJSON \"quoted\" text", json["text"]?.jsonPrimitive?.content)
        assertEquals("/chat.postMessage", SlackMessagingActions.POST_MESSAGE_PATH)
    }

    @Test
    fun acceptsPublicPrivateAndDirectConversationIdShapes() {
        listOf("C012ABCDEF3", "G012ABCDEF3", "D012ABCDEF3").forEach { channel ->
            assertTrue(SlackMessagingActions.buildPostMessageBody(channel, "hello").isSuccess)
        }
    }

    @Test
    fun rejectsMalformedConversationIdsEmptyMessagesAndUnsafeContent() {
        listOf("", "c012abcdef3", "C123", "C012ABCDEF3/other", "C012ABCDEF3?limit=999", "%43", "X012ABCDEF3")
            .forEach { channel ->
                assertTrue(SlackMessagingActions.buildPostMessageBody(channel, "hello").isFailure)
            }
        assertTrue(SlackMessagingActions.buildPostMessageBody("C012ABCDEF3", " \n ").isFailure)
        assertTrue(SlackMessagingActions.buildPostMessageBody("C012ABCDEF3", "x".repeat(4_001)).isFailure)
        assertTrue(SlackMessagingActions.buildPostMessageBody("C012ABCDEF3", "hello\u0000world").isFailure)
    }

    @Test
    fun treatsSlackOkTrueAsSentAndNeverExposesRawProviderErrors() {
        assertTrue(
            SlackMessagingActions.parsePostMessageResponse(
                """{"ok":true,"channel":"C012ABCDEF3","ts":"1234567890.123456"}"""
            ).isSuccess
        )
        val rejected = SlackMessagingActions.parsePostMessageResponse(
            """{"ok":false,"error":"missing_scope","response_metadata":{"messages":["private detail"]}}"""
        )
        assertTrue(rejected.isFailure)
        assertTrue(rejected.exceptionOrNull() is SlackMessageRejectedException)
        assertTrue(rejected.exceptionOrNull()?.message.orEmpty().contains("chat:write"))
        assertFalse(rejected.exceptionOrNull()?.message.orEmpty().contains("private detail"))
    }

    @Test
    fun rejectsMalformedAndOversizedSlackResponses() {
        assertTrue(SlackMessagingActions.parsePostMessageResponse("not-json").isFailure)
        assertTrue(SlackMessagingActions.parsePostMessageResponse(" ".repeat(16_385)).isFailure)
        assertTrue(SlackMessagingActions.parsePostMessageResponse("""{"ok":false,"error":"not_in_channel"}""").isFailure)
    }
}
