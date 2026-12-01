package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.NodeCategory

/** Pure project-scope and eligibility policy for sleep / automatic wake. */
object DeviceAutomationPolicy {
    fun eligibleToSleep(agents: List<AgentNode>, scope: String, activeProjectId: String, targetAgentId: String?): List<AgentNode> =
        agents.filter { agent ->
            val inScope = when (scope.uppercase()) {
                "AGENT" -> agent.id == targetAgentId && agent.projectId == activeProjectId
                "PROJECT" -> agent.projectId == activeProjectId
                "WORKSPACE" -> true
                else -> false
            }
            inScope && agent.category == NodeCategory.AGENT &&
                agent.status in setOf(AgentStatus.READY, AgentStatus.PAUSED) &&
                !agent.hasPendingApproval
        }

    fun sleepingTargets(
        agents: List<AgentNode>,
        scope: String,
        activeProjectId: String,
        targetAgentId: String?,
        nowMs: Long,
        expiredOnly: Boolean
    ): List<AgentNode> = agents.filter { agent ->
        val inScope = when (scope.uppercase()) {
            "AGENT" -> agent.id == targetAgentId && agent.projectId == activeProjectId
            "PROJECT" -> agent.projectId == activeProjectId
            "WORKSPACE" -> true
            else -> false
        }
        val deadlinePassed = agent.sleepUntilMs?.let { it <= nowMs } == true
        inScope && agent.category == NodeCategory.AGENT &&
            agent.status == AgentStatus.SLEEPING && !agent.hasPendingApproval &&
            (!expiredOnly || (agent.autoResumeEnabled && deadlinePassed))
    }

    fun secondsUntilNextWake(agents: List<AgentNode>, nowMs: Long): Int {
        val next = agents.asSequence()
            .filter { it.status == AgentStatus.SLEEPING && it.autoResumeEnabled }
            .mapNotNull { it.sleepUntilMs }
            .filter { it > nowMs }
            .minOrNull() ?: return 0
        return (((next - nowMs) + 999L) / 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
