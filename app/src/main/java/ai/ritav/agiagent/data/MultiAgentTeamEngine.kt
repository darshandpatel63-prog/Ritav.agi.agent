package ai.ritav.agiagent.data

import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.data.vector.VectorSearchHit
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.MultiAgentHandoffStep
import ai.ritav.agiagent.domain.MultiAgentRunTrace
import ai.ritav.agiagent.domain.MultiAgentTeamMode
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.Project
import java.util.UUID

/**
 * Phase 5 Bounded Multi-Agent Team Orchestration Engine.
 * Supports three verifiable, traceable coordination patterns:
 * - SUPERVISOR_DELEGATION: Supervisor plans & delegates bounded subtasks to specialists, then synthesizes.
 * - PARALLEL_CREW: Specialists analyze independently with shared RAG citations, then Lead merges.
 * - CRITIC_REVIEW_LOOP: Builder drafts -> Critic audits citations & risks -> Builder finalizes.
 */
object MultiAgentTeamEngine {

    suspend fun runTeamMission(
        project: Project,
        agents: List<AgentNode>,
        mode: MultiAgentTeamMode,
        goal: String,
        maxHandoffs: Int,
        availableKeys: List<ApiKeyRecord>,
        autoSwitchOnLimit: Boolean,
        aiRepo: AiIntelligenceRepository,
        vectorRepo: LocalVectorMemoryRepository?,
        injectedRagHits: List<VectorSearchHit> = emptyList(),
        onProgressStep: (String) -> Unit = {}
    ): MultiAgentRunTrace {
        val startedAt = System.currentTimeMillis()
        val boundedMax = maxHandoffs.coerceIn(1, 5)
        val teamAgents = agents.filter { it.category == NodeCategory.AGENT }
        if (teamAgents.isEmpty()) {
            return MultiAgentRunTrace(
                id = "team_${UUID.randomUUID().toString().take(8)}",
                projectId = project.id,
                mode = mode,
                goal = goal,
                maxHandoffs = boundedMax,
                startedAtMs = startedAt,
                completedAtMs = System.currentTimeMillis(),
                finalSynthesis = "No specialist agents available in project '${project.name}'. Add at least 1 agent node first.",
                status = "NO_AGENTS"
            )
        }

        // Retrieve local RAG context once for verifiable grounding across the team
        val recallHits = if (injectedRagHits.isNotEmpty()) {
            injectedRagHits
        } else if (vectorRepo != null) {
            vectorRepo.semanticSearch(
                query = goal,
                projectId = project.id,
                agentId = null,
                includeQuarantined = false,
                topK = 5,
                minScore = 0.14f
            ).hits
        } else {
            emptyList()
        }
        val citations = KnowledgeRagEngine.buildVerifiableCitations(recallHits, maxCitations = 4)
        val citationPromptBlock = KnowledgeRagEngine.formatCitationsForPrompt(citations)
        val citationBadges = KnowledgeRagEngine.formatCitationBadges(citations)

        val leadAgent = teamAgents.firstOrNull {
            it.role.contains("Lead", ignoreCase = true) ||
                it.role.contains("CEO", ignoreCase = true) ||
                it.role.contains("Architect", ignoreCase = true) ||
                it.role.contains("Supervisor", ignoreCase = true)
        } ?: teamAgents.first()

        val specialists = teamAgents.filter { it.id != leadAgent.id }.ifEmpty { listOf(leadAgent) }
        val steps = mutableListOf<MultiAgentHandoffStep>()
        var totalTokens = 0

        suspend fun invokeStep(
            stepIndex: Int,
            fromName: String,
            target: AgentNode,
            roleLabel: String,
            objective: String,
            prompt: String
        ): AgentReplyResult {
            onProgressStep("Step $stepIndex: $fromName → ${target.name} ($roleLabel)...")
            val t0 = System.currentTimeMillis()
            val reply = aiRepo.respondAsAgent(
                project = project,
                agent = target,
                userMessage = buildString {
                    appendLine(prompt)
                    if (citationPromptBlock.isNotBlank()) {
                        appendLine()
                        append(citationPromptBlock)
                    }
                },
                recentHistory = emptyList(),
                availableKeys = availableKeys,
                autoSwitchOnLimit = autoSwitchOnLimit,
                preferredKeyId = target.assignedKeyId,
                retrievedMemories = recallHits,
                userPreferences = emptyList(),
                vectorLatencyMs = 0.5f
            )
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            val stepTokens = (reply.inputTokens + reply.outputTokens)
                .takeIf { it > 0 }
                ?: (AiModelRuntimeEngine.estimateTokens(prompt) + AiModelRuntimeEngine.estimateTokens(reply.replyText))
            totalTokens += stepTokens

            steps.add(
                MultiAgentHandoffStep(
                    stepIndex = stepIndex,
                    fromAgentName = fromName,
                    toAgentName = target.name,
                    roleLabel = roleLabel,
                    objective = objective,
                    outputPreview = reply.replyText.take(420),
                    provenance = reply.provenance,
                    citations = citationBadges,
                    latencyMs = dt,
                    tokensUsed = stepTokens,
                    blockedOrQuarantined = reply.blockedByFirewall
                )
            )
            return reply
        }

        val finalSynthesis: String = when (mode) {
            MultiAgentTeamMode.SUPERVISOR_DELEGATION -> {
                val planReply = invokeStep(
                    stepIndex = 1,
                    fromName = "User Mission",
                    target = leadAgent,
                    roleLabel = "Supervisor Plan",
                    objective = "Decompose goal & assign specialist subtasks",
                    prompt = "You are the Team Supervisor (${leadAgent.name}). Decompose this mission into concise, actionable specialist focus points and cite [1]..[${citations.size}] where relevant:\nMission: $goal"
                )

                val specialistOutputs = mutableListOf<Pair<String, String>>()
                val delegates = specialists.take((boundedMax - 1).coerceAtLeast(1))
                delegates.forEachIndexed { idx, spec ->
                    val specReply = invokeStep(
                        stepIndex = steps.size + 1,
                        fromName = leadAgent.name,
                        target = spec,
                        roleLabel = "Specialist #${idx + 1}",
                        objective = "Execute delegated ${spec.role} analysis",
                        prompt = "Delegated by Supervisor ${leadAgent.name} for mission: $goal\nSupervisor plan summary: ${planReply.replyText.take(360)}\nDeliver your focused ${spec.role} contribution with explicit [1]..[${citations.size}] source citations."
                    )
                    specialistOutputs.add(spec.name to specReply.replyText)
                }

                if (steps.size < boundedMax + 1) {
                    val synthReply = invokeStep(
                        stepIndex = steps.size + 1,
                        fromName = "Specialist Crew",
                        target = leadAgent,
                        roleLabel = "Final Synthesis",
                        objective = "Merge specialist findings with verifiable citations",
                        prompt = buildString {
                            appendLine("Synthesize the final verified answer for mission: $goal")
                            specialistOutputs.forEach { (name, out) ->
                                appendLine("- $name: ${out.take(280)}")
                            }
                            appendLine("Preserve verifiable [1]..[${citations.size}] references.")
                        }
                    )
                    synthReply.replyText
                } else {
                    specialistOutputs.joinToString("\n\n") { (n, o) -> "**$n:** $o" }
                }
            }

            MultiAgentTeamMode.PARALLEL_CREW -> {
                val crewMembers = teamAgents.take(boundedMax.coerceAtLeast(1))
                val memberOutputs = mutableListOf<Pair<String, String>>()
                crewMembers.forEachIndexed { idx, member ->
                    val out = invokeStep(
                        stepIndex = idx + 1,
                        fromName = "Crew Broadcast",
                        target = member,
                        roleLabel = "Crew Member (${member.role})",
                        objective = "Independent domain pass on shared RAG sources",
                        prompt = "Parallel Crew Mission: $goal\nAnalyze strictly from your ${member.role} perspective and cite [1]..[${citations.size}] where supported."
                    )
                    memberOutputs.add(member.name to out.replyText)
                }

                val mergeReply = invokeStep(
                    stepIndex = steps.size + 1,
                    fromName = "${crewMembers.size} Crew Agents",
                    target = leadAgent,
                    roleLabel = "Consensus Merge",
                    objective = "Reconcile parallel outputs into one cited deliverable",
                    prompt = buildString {
                        appendLine("Merge these parallel specialist analyses for mission: $goal")
                        memberOutputs.forEach { (name, out) ->
                            appendLine("- $name: ${out.take(260)}")
                        }
                    }
                )
                mergeReply.replyText
            }

            MultiAgentTeamMode.CRITIC_REVIEW_LOOP -> {
                val builder = specialists.firstOrNull() ?: leadAgent
                val critic = teamAgents.firstOrNull {
                    it.id != builder.id && (
                        it.role.contains("Security", ignoreCase = true) ||
                            it.role.contains("Audit", ignoreCase = true) ||
                            it.role.contains("QA", ignoreCase = true) ||
                            it.role.contains("Review", ignoreCase = true)
                        )
                } ?: leadAgent

                val draft = invokeStep(
                    stepIndex = 1,
                    fromName = "User Mission",
                    target = builder,
                    roleLabel = "Draft Solution",
                    objective = "Produce initial grounded draft",
                    prompt = "Draft a thorough, citation-backed solution for: $goal"
                )

                val critique = invokeStep(
                    stepIndex = 2,
                    fromName = builder.name,
                    target = critic,
                    roleLabel = "Critic Verification",
                    objective = "Audit factual grounding, safety & missing edge cases",
                    prompt = "Review ${builder.name}'s draft for mission '$goal'. Verify citation grounding, flag any gaps or safety risks:\nDraft: ${draft.replyText.take(500)}"
                )

                if (boundedMax >= 3) {
                    val revised = invokeStep(
                        stepIndex = 3,
                        fromName = critic.name,
                        target = builder,
                        roleLabel = "Revised Deliverable",
                        objective = "Incorporate critic feedback into final output",
                        prompt = "Revise your solution for '$goal' addressing critic ${critic.name}'s feedback:\nCritic Notes: ${critique.replyText.take(360)}"
                    )
                    revised.replyText
                } else {
                    buildString {
                        appendLine(draft.replyText)
                        appendLine()
                        appendLine("**Critic Verification (${critic.name}):** ${critique.replyText}")
                    }
                }
            }
        }

        val completedAt = System.currentTimeMillis()
        val eval = KnowledgeRagEngine.evaluateRagGrounding(
            projectId = project.id,
            query = goal,
            answerText = finalSynthesis,
            hits = recallHits,
            latencyMs = (completedAt - startedAt).toFloat()
        )

        return MultiAgentRunTrace(
            id = "team_${UUID.randomUUID().toString().take(8)}",
            projectId = project.id,
            mode = mode,
            goal = goal,
            maxHandoffs = boundedMax,
            startedAtMs = startedAt,
            completedAtMs = completedAt,
            steps = steps,
            finalSynthesis = finalSynthesis,
            citations = citationBadges,
            groundednessScorePct = eval.groundednessPct,
            totalTokens = totalTokens,
            status = if (steps.any { it.blockedOrQuarantined }) "COMPLETED_WITH_GUARD" else "COMPLETED"
        )
    }
}
