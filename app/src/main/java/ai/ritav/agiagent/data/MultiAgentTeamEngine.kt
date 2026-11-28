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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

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
        val teamAgents = agents
            .asSequence()
            .filter { it.projectId == project.id && it.category == NodeCategory.AGENT }
            .distinctBy { it.id }
            .toList()
        if (teamAgents.isEmpty()) {
            return MultiAgentRunTrace(
                id = "team_${UUID.randomUUID().toString().take(8)}",
                projectId = project.id,
                mode = mode,
                goal = goal,
                maxHandoffs = boundedMax,
                startedAtMs = startedAt,
                completedAtMs = System.currentTimeMillis(),
                finalSynthesis = "No eligible agent nodes are available in project '${project.name}'. Add an agent to this project first.",
                status = "NO_AGENTS"
            )
        }

        // Retrieve local RAG context once for verifiable grounding across the team
        val recallHits = if (injectedRagHits.isNotEmpty()) {
            // Never trust a caller-supplied retrieval bundle to preserve project scope.
            injectedRagHits.filter { it.entity.projectId == project.id && it.entity.agentId == null && !it.entity.isQuarantined }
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

        val specialists = teamAgents.filter { it.id != leadAgent.id }
        val steps = mutableListOf<MultiAgentHandoffStep>()
        var totalTokens = 0

        suspend fun safeAgentReply(target: AgentNode, prompt: String): AgentReplyResult = try {
            aiRepo.respondAsAgent(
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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AgentReplyResult(
                replyText = "## Agent Execution Error\n\n${error.message ?: error.javaClass.simpleName}",
                provenance = "Agent runtime exception • ${target.name}"
            )
        }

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
            val reply = safeAgentReply(target, prompt)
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

        suspend fun invokeParallelSteps(
            firstStepIndex: Int,
            fromName: String,
            targets: List<AgentNode>,
            roleLabel: (AgentNode) -> String,
            objective: (AgentNode) -> String,
            prompt: (AgentNode) -> String
        ): List<Pair<AgentNode, AgentReplyResult>> = coroutineScope {
            targets.forEachIndexed { index, target ->
                onProgressStep("Launching parallel step ${firstStepIndex + index}: $fromName → ${target.name}...")
            }
            val results = targets.mapIndexed { index, target ->
                async {
                    val taskPrompt = prompt(target)
                    val t0 = System.currentTimeMillis()
                    val reply = safeAgentReply(target, taskPrompt)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    val tokens = (reply.inputTokens + reply.outputTokens).takeIf { it > 0 }
                        ?: (AiModelRuntimeEngine.estimateTokens(taskPrompt) + AiModelRuntimeEngine.estimateTokens(reply.replyText))
                    val trace = MultiAgentHandoffStep(
                        stepIndex = firstStepIndex + index,
                        fromAgentName = fromName,
                        toAgentName = target.name,
                        roleLabel = roleLabel(target),
                        objective = objective(target),
                        outputPreview = reply.replyText.take(420),
                        provenance = reply.provenance,
                        citations = citationBadges,
                        latencyMs = elapsed,
                        tokensUsed = tokens,
                        blockedOrQuarantined = reply.blockedByFirewall
                    )
                    Triple(target, reply, trace)
                }
            }.awaitAll().sortedBy { it.third.stepIndex }
            steps.addAll(results.map { it.third })
            totalTokens += results.sumOf { it.third.tokensUsed }
            results.map { it.first to it.second }
        }

        val finalSynthesis: String = when (mode) {
            MultiAgentTeamMode.SUPERVISOR_DELEGATION -> {
                // maxHandoffs is a hard cap on agent execution steps, including
                // planning and final synthesis (not just specialist delegations). Each step may itself
                // perform multiple provider/tool operations inside the agent runtime.
                if (boundedMax == 1 || specialists.isEmpty()) {
                    invokeStep(
                        stepIndex = 1,
                        fromName = "User Mission",
                        target = leadAgent,
                        roleLabel = "Direct Mission Response",
                        objective = "Deliver the mission within the one-call execution budget",
                        prompt = "You are the Team Supervisor (${leadAgent.name}). There is no remaining delegation budget. Deliver the best complete, actionable answer directly for this mission: $goal"
                    ).replyText
                } else {
                    val planReply = invokeStep(
                        stepIndex = 1,
                        fromName = "User Mission",
                        target = leadAgent,
                        roleLabel = "Supervisor Plan",
                        objective = "Decompose the goal into bounded specialist subtasks",
                        prompt = "You are the Team Supervisor (${leadAgent.name}). Decompose this mission into concise, actionable specialist focus points and cite [1]..[${citations.size}] where relevant:\nMission: $goal"
                    )

                    val includeSynthesisCall = boundedMax >= 3
                    val delegateBudget = (boundedMax - 1 - if (includeSynthesisCall) 1 else 0).coerceAtLeast(1)
                    val delegates = specialists.take(delegateBudget)
                    val delegateReplies = invokeParallelSteps(
                        firstStepIndex = steps.size + 1,
                        fromName = leadAgent.name,
                        targets = delegates,
                        roleLabel = { target -> "Specialist (${target.role})" },
                        objective = { target -> "Execute delegated ${target.role} analysis" },
                        prompt = { target ->
                            "Delegated by Supervisor ${leadAgent.name} for mission: $goal\n" +
                                "Supervisor plan summary: ${planReply.replyText.take(360)}\n" +
                                "Deliver your focused ${target.role} contribution with explicit [1]..[${citations.size}] source citations."
                        }
                    )
                    val specialistOutputs = delegateReplies.map { (agent, reply) -> agent.name to reply.replyText }

                    if (includeSynthesisCall) {
                        invokeStep(
                            stepIndex = steps.size + 1,
                            fromName = "Specialist Crew",
                            target = leadAgent,
                            roleLabel = "Final Synthesis",
                            objective = "Merge specialist findings within the remaining execution budget",
                            prompt = buildString {
                                appendLine("Synthesize the final verified answer for mission: $goal")
                                specialistOutputs.forEach { (name, output) ->
                                    appendLine("- $name: ${output.take(280)}")
                                }
                                appendLine("Preserve verifiable [1]..[${citations.size}] references.")
                            }
                        ).replyText
                    } else {
                        buildString {
                            appendLine("**Supervisor plan (${leadAgent.name}):**")
                            appendLine(planReply.replyText)
                            specialistOutputs.forEach { (name, output) ->
                                appendLine()
                                appendLine("**Specialist contribution ($name):**")
                                appendLine(output)
                            }
                        }
                    }
                }
            }

            MultiAgentTeamMode.PARALLEL_CREW -> {
                if (boundedMax == 1 || specialists.isEmpty()) {
                    invokeStep(
                        stepIndex = 1,
                        fromName = "Crew Mission",
                        target = leadAgent,
                        roleLabel = "Direct Crew Response",
                        objective = "Deliver the mission within the one-call execution budget",
                        prompt = "As the project lead, deliver the best complete answer you can for this mission without delegating: $goal"
                    ).replyText
                } else {
                    // Reserve one invocation for the lead's merge; all other calls
                    // are independent specialist analyses running concurrently.
                    val crewMembers = specialists.take((boundedMax - 1).coerceAtLeast(1))
                    val memberReplies = invokeParallelSteps(
                        firstStepIndex = 1,
                        fromName = "Crew Broadcast",
                        targets = crewMembers,
                        roleLabel = { member -> "Crew Member (${member.role})" },
                        objective = { "Independent domain pass on shared RAG sources" },
                        prompt = { member ->
                            "Parallel Crew Mission: $goal\nAnalyze strictly from your ${member.role} perspective and cite [1]..[${citations.size}] where supported."
                        }
                    )
                    val memberOutputs = memberReplies.map { (agent, reply) -> agent.name to reply.replyText }

                    invokeStep(
                        stepIndex = steps.size + 1,
                        fromName = "${crewMembers.size} Specialist Agents",
                        target = leadAgent,
                        roleLabel = "Consensus Merge",
                        objective = "Reconcile parallel outputs into one cited deliverable",
                        prompt = buildString {
                            appendLine("Merge these parallel specialist analyses for mission: $goal")
                            memberOutputs.forEach { (name, output) ->
                                appendLine("- $name: ${output.take(260)}")
                            }
                        }
                    ).replyText
                }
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
                } ?: teamAgents.firstOrNull { it.id != builder.id }

                if (boundedMax == 1 || critic == null) {
                    invokeStep(
                        stepIndex = 1,
                        fromName = "User Mission",
                        target = builder,
                        roleLabel = "Direct Draft",
                        objective = "Deliver the best answer within the available review budget",
                        prompt = "Produce a complete, careful solution for: $goal. No separate critic agent is available within this execution budget."
                    ).replyText
                } else {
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
                        invokeStep(
                            stepIndex = 3,
                            fromName = critic.name,
                            target = builder,
                            roleLabel = "Revised Deliverable",
                            objective = "Incorporate critic feedback into final output",
                            prompt = "Revise your solution for '$goal' addressing critic ${critic.name}'s feedback:\nCritic Notes: ${critique.replyText.take(360)}"
                        ).replyText
                    } else {
                        buildString {
                            appendLine(draft.replyText)
                            appendLine()
                            appendLine("**Critic Verification (${critic.name}):** ${critique.replyText}")
                        }
                    }
                }
            }
        }

        check(steps.size <= boundedMax) { "Team execution exceeded its $boundedMax-step budget." }

        val completedAt = System.currentTimeMillis()
        val eval = KnowledgeRagEngine.evaluateRagGrounding(
            projectId = project.id,
            query = goal,
            answerText = finalSynthesis,
            hits = recallHits,
            latencyMs = (completedAt - startedAt).toFloat()
        )

        val successfulSteps = steps.count { step ->
            !step.blockedOrQuarantined &&
                step.outputPreview.isNotBlank() &&
                !step.outputPreview.startsWith("## API Connection / Model Error") &&
                !step.outputPreview.startsWith("## On-Device Model Error") &&
                !step.outputPreview.startsWith("## Agent Execution Error")
        }
        val failedSteps = (steps.size - successfulSteps).coerceAtLeast(0)
        val executionSuccessPct = if (steps.isEmpty()) 0 else (successfulSteps * 100 / steps.size)
        val evaluationSummary = "Operational evaluation: $successfulSteps/${steps.size} steps returned non-empty, non-blocked outputs. This measures execution only, not factual correctness."
        val finalStatus = when {
            steps.any { it.blockedOrQuarantined } -> "COMPLETED_WITH_GUARD"
            failedSteps > 0 -> "PARTIAL_FAILURE"
            else -> "COMPLETED"
        }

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
            status = finalStatus,
            successfulSteps = successfulSteps,
            failedSteps = failedSteps,
            executionSuccessPct = executionSuccessPct,
            evaluationSummary = evaluationSummary
        )
    }
}
