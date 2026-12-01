package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import ai.ritav.agiagent.domain.LocalModelManifest

class LocalGgufModelRuntimeTest {
    @Test
    fun catalogueEntryDefaultsToUninstalledUnverifiedAndUnshared() {
        val entry = LocalModelManifest(
            id = "catalogue-1",
            name = "Example Model",
            version = "1",
            runtime = "GGUF",
            accelerator = "CPU",
            sizeMb = 1024,
            sha256Short = "",
            isLatest = false,
            isInstalledLocally = false
        )

        assertFalse(entry.isInstalledLocally)
        assertFalse(entry.verifiedIntegrity)
        assertFalse(entry.sharedWithRitavEcosystem)
        assertEquals(null, entry.localFileId)
    }

    @Test
    fun localPromptIncludesSystemContextHistoryAndCurrentUserTurn() {
        val messages = LocalGgufModelRuntime.buildLocalChatMessages(
            systemPrompt = "You are a local Ritav agent.",
            recentHistory = listOf("user" to "Earlier question", "assistant" to "Earlier answer"),
            userMessage = "Current request"
        )
        assertEquals(listOf("system", "user", "assistant", "user"), messages.map { it.role })
        assertEquals("You are a local Ritav agent.", messages.first().content)
        assertEquals("Earlier question", messages[1].content)
        assertEquals("Earlier answer", messages[2].content)
        assertEquals("Current request", messages.last().content)
    }

    @Test
    fun localPromptBoundsHistoryAndMessageSizes() {
        val history = (1..20).map { "user" to "history-$it" }
        val messages = LocalGgufModelRuntime.buildLocalChatMessages(
            systemPrompt = "s".repeat(20_000),
            recentHistory = history,
            userMessage = "u".repeat(20_000)
        )
        assertEquals(14, messages.size)
        assertEquals(12_000, messages.first().content.length)
        assertEquals("history-9", messages[1].content)
        assertEquals("history-20", messages[12].content)
        assertEquals(16_000, messages.last().content.length)
        assertTrue(messages.all { it.content.length <= 16_000 })
    }

    @Test
    fun localPromptNormalizesNonAssistantHistoryRolesToUser() {
        val messages = LocalGgufModelRuntime.buildLocalChatMessages(
            systemPrompt = "system",
            recentHistory = listOf("tool" to "Tool output", "assistant" to "Agent response"),
            userMessage = "Continue"
        )
        assertEquals(listOf("system", "user", "assistant", "user"), messages.map { it.role })
    }
}
