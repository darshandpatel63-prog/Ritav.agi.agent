package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlackReadOnlyActionsTest {
    @Test
    fun onlyAcceptsTheOfficialSlackApiOrigin() {
        assertTrue(SlackReadOnlyActions.isOfficialApiBaseUrl("https://slack.com/api"))
        assertTrue(SlackReadOnlyActions.isOfficialApiBaseUrl(" https://slack.com/api/ "))
        assertFalse(SlackReadOnlyActions.isOfficialApiBaseUrl("https://slack.com/api.evil"))
        assertFalse(SlackReadOnlyActions.isOfficialApiBaseUrl("https://evil.example/api"))
        assertFalse(SlackReadOnlyActions.isOfficialApiBaseUrl("http://slack.com/api"))
    }

    @Test
    fun workspaceMembersAndPublicChannelsUseFixedGetPaths() {
        assertEquals(
            "/users.list?limit=100",
            SlackReadOnlyActions.buildPath(SlackReadOnlyAction.WORKSPACE_MEMBERS).getOrThrow()
        )
        assertEquals(
            "/conversations.list?types=public_channel&exclude_archived=true&limit=100",
            SlackReadOnlyActions.buildPath(SlackReadOnlyAction.PUBLIC_CHANNELS).getOrThrow()
        )
    }

    @Test
    fun publicChannelHistoryRequiresCanonicalPublicChannelId() {
        assertEquals(
            "/conversations.history?channel=C012ABCDEF3&limit=50",
            SlackReadOnlyActions.buildPath(SlackReadOnlyAction.PUBLIC_CHANNEL_HISTORY, "C012ABCDEF3").getOrThrow()
        )
        listOf("", "D012ABCDEF3", "G012ABCDEF3", "c012abcdef3", "C123", "C012ABCDEF3/other", "C012ABCDEF3?limit=999", "%43").forEach { invalid ->
            assertTrue(
                "Expected invalid Slack channel ID to be rejected: $invalid",
                SlackReadOnlyActions.buildPath(SlackReadOnlyAction.PUBLIC_CHANNEL_HISTORY, invalid).isFailure
            )
        }
    }

    @Test
    fun everyShortcutDeclaresTheLeastPrivilegeScopeAndIsReadOnly() {
        assertEquals(3, SlackReadOnlyAction.entries.size)
        assertEquals("users:read", SlackReadOnlyAction.WORKSPACE_MEMBERS.requiredScope)
        assertEquals("channels:read", SlackReadOnlyAction.PUBLIC_CHANNELS.requiredScope)
        assertEquals("channels:history", SlackReadOnlyAction.PUBLIC_CHANNEL_HISTORY.requiredScope)
        assertTrue(SlackReadOnlyAction.entries.all { it.permissionHint == it.requiredScope })
        assertFalse(SlackReadOnlyAction.entries.any { it.name.contains("SEND") || it.name.contains("ARCHIVE") || it.name.contains("DELETE") })
    }
}
