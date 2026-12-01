package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.NodeCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceAutomationPolicyTest {
    private fun agent(
        id: String, projectId: String = "p1", status: AgentStatus = AgentStatus.READY,
        sleepUntilMs: Long? = null, autoResumeEnabled: Boolean = true, hasPendingApproval: Boolean = false
    ) = AgentNode(
        id = id, projectId = projectId, name = id, role = "Test",
        species = AgentSpecies.AEGIS_CUB, category = NodeCategory.AGENT,
        personalInstructions = "", status = status, hasPendingApproval = hasPendingApproval,
        sleepUntilMs = sleepUntilMs, autoResumeEnabled = autoResumeEnabled, x = 0f, y = 0f
    )

    @Test
    fun sleepScopeDoesNotPauseWorkingOrApprovalBlockedAgents() {
        val agents = listOf(
            agent("ready"), agent("working", status = AgentStatus.WORKING),
            agent("approval", hasPendingApproval = true), agent("other-project", projectId = "p2")
        )
        assertEquals(listOf("ready"), DeviceAutomationPolicy.eligibleToSleep(agents, "PROJECT", "p1", null).map { it.id })
        assertEquals(listOf("ready"), DeviceAutomationPolicy.eligibleToSleep(agents, "AGENT", "p1", "ready").map { it.id })
        assertEquals(emptyList<String>(), DeviceAutomationPolicy.eligibleToSleep(agents, "AGENT", "p1", "other-project").map { it.id })
    }

    @Test
    fun automaticWakeIsScopedAndRequiresExpiredOptedInDeadline() {
        val agents = listOf(
            agent("due", status = AgentStatus.SLEEPING, sleepUntilMs = 900L),
            agent("future", status = AgentStatus.SLEEPING, sleepUntilMs = 1200L),
            agent("manual", status = AgentStatus.SLEEPING, sleepUntilMs = 800L, autoResumeEnabled = false),
            agent("approval", status = AgentStatus.SLEEPING, sleepUntilMs = 800L, hasPendingApproval = true),
            agent("other-project", projectId = "p2", status = AgentStatus.SLEEPING, sleepUntilMs = 800L)
        )
        assertEquals(listOf("due"), DeviceAutomationPolicy.sleepingTargets(agents, "PROJECT", "p1", null, 1000L, true).map { it.id })
        assertEquals(listOf("due", "future", "manual"), DeviceAutomationPolicy.sleepingTargets(agents, "PROJECT", "p1", null, 1000L, false).map { it.id })
        assertEquals(listOf("other-project"), DeviceAutomationPolicy.sleepingTargets(agents, "AGENT", "p2", "other-project", 1000L, false).map { it.id })
    }

    @Test
    fun countdownUsesEarliestPersistedWakeDeadline() {
        val agents = listOf(
            agent("manual", status = AgentStatus.SLEEPING, sleepUntilMs = 10500L, autoResumeEnabled = false),
            agent("later", status = AgentStatus.SLEEPING, sleepUntilMs = 20500L),
            agent("earlier", status = AgentStatus.SLEEPING, sleepUntilMs = 11001L)
        )
        assertEquals("Manual-only sleep is not an automatic wake deadline", 2, DeviceAutomationPolicy.secondsUntilNextWake(agents, 10000L))
        assertEquals(0, DeviceAutomationPolicy.secondsUntilNextWake(agents, 21000L))
    }
}
