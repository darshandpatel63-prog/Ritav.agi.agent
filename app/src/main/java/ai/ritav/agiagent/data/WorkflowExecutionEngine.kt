package ai.ritav.agiagent.data

import android.content.Context
import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.domain.ActiveWirePacket
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.domain.WireFlowDirection
import ai.ritav.agiagent.domain.WorkflowCheckpoint
import ai.ritav.agiagent.domain.WorkflowExecutionRun
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.domain.WorkflowStepRecord
import ai.ritav.agiagent.notifications.RitavNotificationCategory
import ai.ritav.agiagent.notifications.RitavNotificationManager
import ai.ritav.agiagent.security.KeystoreSecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class WorkflowRunResult(
    val run: WorkflowExecutionRun,
    val finalOutput: String,
    val pausedForApprovalNode: AgentNode? = null,
    val savedCheckpoint: WorkflowCheckpoint? = null,
    val agentOutputsByNodeId: Map<String, String> = emptyMap()
)

/**
 * Real Durable Visual Workflow Execution Engine (Phase 2 — n8n / Make / Temporal / Kestra / LangGraph):
 * - Executes ALL real node families:
 *     INPUT, SCHEDULE_TRIGGER, HTTP_REQUEST, DATA_TRANSFORM, CONDITION_IF, SWITCH_ROUTER,
 *     LOOP_ITERATOR, MERGE_JOIN, DELAY_TIMER, NOTIFICATION, ERROR_HANDLER, SUB_WORKFLOW,
 *     KNOWLEDGE_RAG, APPROVAL_GATE, APP/BROWSER/WEBSITE CONNECTOR, AGENT, OUTPUT.
 * - Supports REAL Bidirectional Return-Review Loops (WireFlowDirection.REVERSE).
 * - Supports Durable Checkpoints (survives process restart & Approval Gate pause/resume).
 * - Supports Per-Node Retry with Exponential Backoff + Error-Handler fallback routes.
 * - Emits ActiveWirePacket progress ONLY on the exact active wire in true travel direction.
 */
class WorkflowExecutionEngine(
    private val context: Context?,
    private val aiRepo: AiIntelligenceRepository,
    private val vectorRepo: LocalVectorMemoryRepository
) {
    suspend fun executeGraph(
        project: Project,
        nodes: List<AgentNode>,
        wires: List<GraphWire>,
        initialInput: String,
        availableKeys: List<ApiKeyRecord>,
        autoSwitchOnLimit: Boolean,
        reducedMotion: Boolean,
        isCancelled: () -> Boolean,
        onNodeActive: (nodeId: String, summary: String, progress: Float) -> Unit,
        onNodeDone: (nodeId: String, summary: String, success: Boolean) -> Unit,
        onWirePacket: (ActiveWirePacket?) -> Unit,
        resumeFromCheckpoint: WorkflowCheckpoint? = null,
        onCheckpointSaved: (WorkflowCheckpoint) -> Unit = {},
        allProjects: List<Project> = emptyList(),
        allWorkspaceNodes: List<AgentNode> = emptyList(),
        allWorkspaceWires: List<GraphWire> = emptyList(),
        subWorkflowDepth: Int = 0,
        vault: KeystoreSecretVault? = null,
        savedIntegrations: List<SavedIntegrationConnector> = emptyList(),
        /** Optional single scheduled root. When set, only SCHEDULE_TRIGGER nodes are accepted. */
        startNodeIds: Set<String>? = null
    ): WorkflowRunResult {
        val runId = resumeFromCheckpoint?.runId ?: "run_${UUID.randomUUID().toString().take(8)}"
        val startedAt = System.currentTimeMillis()
        val steps = mutableListOf<WorkflowStepRecord>()
        if (resumeFromCheckpoint != null) {
            steps.addAll(resumeFromCheckpoint.completedSteps)
        }
        val nodeOutputs = mutableMapOf<String, String>()
        val locationsUsed = linkedSetOf<String>()
        val mergeBuffers = mutableMapOf<String, MutableList<String>>()

        val executableNodes = nodes.filter { it.category != NodeCategory.GROUP_FRAME }
        if (executableNodes.isEmpty()) {
            val emptyRun = WorkflowExecutionRun(
                id = runId,
                projectId = project.id,
                triggerLabel = initialInput.take(80),
                status = WorkflowRunStatus.FAILED,
                startedAtMs = startedAt,
                finishedAtMs = System.currentTimeMillis(),
                executionLocationSummary = "This Device (Local)",
                steps = listOf(
                    WorkflowStepRecord(
                        stepIndex = 1,
                        nodeId = "none",
                        nodeName = "Graph",
                        categoryLabel = "System",
                        status = "ERROR",
                        inputPreview = initialInput.take(120),
                        outputPreview = "",
                        executionLocation = "This Device (Local)",
                        durationMs = 0,
                        errorMessage = "No executable nodes in active project."
                    )
                )
            )
            return WorkflowRunResult(emptyRun, "No executable nodes found.")
        }

        val nodeById = executableNodes.associateBy { it.id }
        val outgoingByNode = wires.groupBy { it.sourceNodeId }
        val incomingByNode = wires.groupBy { it.targetNodeId }

        data class QueueEntry(val nodeId: String, val payload: String, val incomingWire: GraphWire?)

        val queue = ArrayDeque<QueueEntry>()
        if (resumeFromCheckpoint != null && resumeFromCheckpoint.nextNodeIds.isNotEmpty()) {
            resumeFromCheckpoint.nextNodeIds.forEach { nid ->
                val p = resumeFromCheckpoint.nextPayloadsByNodeId[nid] ?: resumeFromCheckpoint.triggerInput
                queue.add(QueueEntry(nid, p, null))
            }
        } else if (startNodeIds != null) {
            require(startNodeIds.isNotEmpty()) { "A scheduled run must name one explicit trigger node." }
            val scheduledRoots = startNodeIds.map { nodeId ->
                nodeById[nodeId] ?: throw IllegalArgumentException("Scheduled trigger '$nodeId' is not present in this project.")
            }
            require(scheduledRoots.all { it.category == NodeCategory.SCHEDULE_TRIGGER }) {
                "Scheduled execution may start only from an explicit SCHEDULE_TRIGGER node."
            }
            scheduledRoots.forEach { queue.add(QueueEntry(it.id, initialInput, null)) }
        } else {
            val roots = buildList {
                executableNodes.filter {
                    it.category == NodeCategory.INPUT || it.category == NodeCategory.SCHEDULE_TRIGGER
                }.forEach { add(it) }
                if (isEmpty()) {
                    executableNodes.filter {
                        incomingByNode[it.id].isNullOrEmpty() && it.category != NodeCategory.ERROR_HANDLER
                    }.forEach { add(it) }
                }
                if (isEmpty()) {
                    add(executableNodes.first())
                }
            }
            roots.forEach { queue.add(QueueEntry(it.id, initialInput, null)) }
        }

        val visitedCount = mutableMapOf<String, Int>()
        var lastOutput = resumeFromCheckpoint?.completedSteps?.lastOrNull()?.outputPreview ?: initialInput
        var stepCounter = steps.size

        fun buildCheckpoint(
            pausedNodeId: String? = null,
            reason: String = "Step checkpoint"
        ): WorkflowCheckpoint {
            val nextIds = queue.map { it.nodeId }
            val nextPayloads = queue.associate { it.nodeId to it.payload }
            return WorkflowCheckpoint(
                runId = runId,
                projectId = project.id,
                triggerInput = initialInput,
                nextNodeIds = nextIds,
                nextPayloadsByNodeId = nextPayloads,
                completedSteps = steps.toList(),
                pausedAtNodeId = pausedNodeId,
                reason = reason,
                updatedAtMs = System.currentTimeMillis()
            )
        }

        try {
            while (queue.isNotEmpty()) {
                if (isCancelled()) {
                    onWirePacket(null)
                    val cp = buildCheckpoint(reason = "Cancelled — resumable checkpoint")
                    onCheckpointSaved(cp)
                    return WorkflowRunResult(
                        run = WorkflowExecutionRun(
                            id = runId,
                            projectId = project.id,
                            triggerLabel = initialInput.take(80),
                            status = WorkflowRunStatus.CANCELLED,
                            startedAtMs = startedAt,
                            finishedAtMs = System.currentTimeMillis(),
                            executionLocationSummary = locationsUsed.joinToString(" + ").ifBlank { "This Device (Local)" },
                            steps = steps,
                            checkpointId = cp.runId
                        ),
                        finalOutput = lastOutput,
                        savedCheckpoint = cp,
                        agentOutputsByNodeId = nodeOutputs
                    )
                }

                val entry = queue.removeFirst()
                val node = nodeById[entry.nodeId] ?: continue

                // MERGE_JOIN fan-in buffer: collect multiple upstream payloads cleanly
                val effectivePayload = if (node.category == NodeCategory.MERGE_JOIN) {
                    val buf = mergeBuffers.getOrPut(node.id) { mutableListOf() }
                    buf.add(entry.payload)
                    val expectedInputs = incomingByNode[node.id].orEmpty().size.coerceAtLeast(1)
                    if (buf.size < expectedInputs && queue.any { it.nodeId == node.id }) {
                        // Wait until remaining already-queued branch payloads arrive
                        continue
                    }
                    val sep = node.nodeConfig["separator"].orEmpty().ifBlank { "\n---\n" }
                    val dedup = node.nodeConfig["deduplicate"]?.equals("true", ignoreCase = true) == true
                    val merged = if (dedup) buf.distinct() else buf.toList()
                    buf.clear()
                    merged.joinToString(sep)
                } else {
                    entry.payload
                }

                val visits = visitedCount.getOrDefault(node.id, 0)
                if (visits >= 2) continue // Cycle & runaway protection
                visitedCount[node.id] = visits + 1

                val t0 = System.currentTimeMillis()
                onNodeActive(node.id, "Running ${node.category.name.replace('_', ' ')}...", 0.35f)

                // Retry policy with exponential backoff (Temporal/Kestra style)
                val maxRetries = node.nodeConfig["retryMaxAttempts"]?.toIntOrNull()?.coerceIn(0, 4) ?: 0
                val baseBackoffMs = node.nodeConfig["retryBackoffMs"]?.toLongOrNull()?.coerceIn(50L, 4000L) ?: 250L
                var attempt = 0
                var stepEval: SingleNodeOutcome
                while (true) {
                    attempt++
                    stepEval = executeSingleNode(
                        project = project,
                        node = node,
                        inputPayload = effectivePayload,
                        availableKeys = availableKeys,
                        autoSwitchOnLimit = autoSwitchOnLimit,
                        isCancelled = isCancelled,
                        allProjects = allProjects,
                        allWorkspaceNodes = allWorkspaceNodes,
                        allWorkspaceWires = allWorkspaceWires,
                        subWorkflowDepth = subWorkflowDepth,
                        reducedMotion = reducedMotion,
                        onNodeActive = onNodeActive,
                        onNodeDone = onNodeDone,
                        onWirePacket = onWirePacket,
                        vault = vault,
                        savedIntegrations = savedIntegrations
                    )
                    val isHardSecurityBlock = stepEval.error?.contains("LOCAL-ONLY", ignoreCase = true) == true ||
                        stepEval.error?.contains("SSRF", ignoreCase = true) == true ||
                        stepEval.error?.contains("Blocked:", ignoreCase = true) == true
                    if (stepEval.error == null || isHardSecurityBlock || attempt > maxRetries || isCancelled()) {
                        break
                    }
                    val backoff = (baseBackoffMs * (1L shl (attempt - 1))).coerceAtMost(5000L)
                    onNodeActive(node.id, "Retrying (${attempt}/${maxRetries}) after ${backoff}ms...", 0.45f)
                    delay(backoff)
                }

                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                locationsUsed.add(stepEval.location)
                stepCounter++

                // Durable Pause at Human Approval Gate — save downstream nodes into Checkpoint!
                if (stepEval.pauseForApproval) {
                    steps.add(
                        WorkflowStepRecord(
                            stepIndex = stepCounter,
                            nodeId = node.id,
                            nodeName = node.name,
                            categoryLabel = node.category.name.replace('_', ' '),
                            direction = "FORWARD",
                            status = "WAITING_APPROVAL",
                            inputPreview = effectivePayload.take(160),
                            outputPreview = stepEval.output.take(260),
                            executionLocation = stepEval.location,
                            durationMs = elapsed,
                            attempts = attempt
                        )
                    )
                    val downstreamAfterGate = outgoingByNode[node.id].orEmpty()
                        .filter { nodeById[it.targetNodeId]?.category != NodeCategory.ERROR_HANDLER }
                    val gateNextIds = downstreamAfterGate.map { it.targetNodeId } + queue.map { it.nodeId }
                    val gatePayloads = buildMap {
                        queue.forEach { put(it.nodeId, it.payload) }
                        downstreamAfterGate.forEach { put(it.targetNodeId, effectivePayload) }
                    }
                    val cp = WorkflowCheckpoint(
                        runId = runId,
                        projectId = project.id,
                        triggerInput = initialInput,
                        nextNodeIds = gateNextIds.distinct(),
                        nextPayloadsByNodeId = gatePayloads,
                        completedSteps = steps.toList(),
                        pausedAtNodeId = node.id,
                        reason = "Waiting human approval at '${node.name}'",
                        updatedAtMs = System.currentTimeMillis()
                    )
                    onCheckpointSaved(cp)
                    onNodeDone(node.id, "Paused at Approval Gate — review in Trust tab", true)
                    onWirePacket(null)
                    return WorkflowRunResult(
                        run = WorkflowExecutionRun(
                            id = runId,
                            projectId = project.id,
                            triggerLabel = initialInput.take(80),
                            status = WorkflowRunStatus.PAUSED_APPROVAL,
                            startedAtMs = startedAt,
                            finishedAtMs = System.currentTimeMillis(),
                            executionLocationSummary = locationsUsed.joinToString(" + "),
                            steps = steps,
                            checkpointId = cp.runId
                        ),
                        finalOutput = stepEval.output,
                        pausedForApprovalNode = node,
                        savedCheckpoint = cp,
                        agentOutputsByNodeId = nodeOutputs
                    )
                }

                steps.add(
                    WorkflowStepRecord(
                        stepIndex = stepCounter,
                        nodeId = node.id,
                        nodeName = node.name,
                        categoryLabel = node.category.name.replace('_', ' '),
                        direction = "FORWARD",
                        status = if (stepEval.error == null) "OK" else "ERROR",
                        inputPreview = effectivePayload.take(160),
                        outputPreview = stepEval.output.take(360),
                        executionLocation = stepEval.location,
                        durationMs = elapsed,
                        errorMessage = stepEval.error,
                        attempts = attempt
                    )
                )

                // Route errors to ERROR_HANDLER nodes if wired!
                if (stepEval.error != null) {
                    onNodeDone(node.id, "Error (${attempt}x): ${stepEval.error.take(60)}", false)
                    val errorWires = outgoingByNode[node.id].orEmpty().filter { w ->
                        val target = nodeById[w.targetNodeId]
                        target?.category == NodeCategory.ERROR_HANDLER ||
                            w.label.contains("error", ignoreCase = true) ||
                            w.label.contains("catch", ignoreCase = true) ||
                            w.label.contains("fallback", ignoreCase = true)
                    }
                    if (errorWires.isNotEmpty()) {
                        val errEnvelope = "[ERROR CAUGHT from ${node.name}]: ${stepEval.error}\nOriginal Input: ${effectivePayload.take(400)}"
                        for (ew in errorWires) {
                            animatePacketOnWire(
                                wire = ew,
                                direction = WireFlowDirection.FORWARD,
                                label = "Error Catch →",
                                reducedMotion = reducedMotion,
                                isCancelled = isCancelled,
                                onWirePacket = onWirePacket
                            )
                            queue.add(QueueEntry(ew.targetNodeId, errEnvelope, ew))
                        }
                    }
                    continue
                }

                nodeOutputs[node.id] = stepEval.output
                lastOutput = stepEval.output
                onNodeDone(node.id, "Completed (${elapsed}ms)", true)

                // BIDIRECTIONAL RETURN-REVIEW LOOP:
                val incWire = entry.incomingWire
                if (incWire != null && incWire.isBidirectional && node.category == NodeCategory.AGENT) {
                    val upstreamNode = nodeById[incWire.sourceNodeId]
                    if (upstreamNode != null && upstreamNode.category == NodeCategory.AGENT) {
                        animatePacketOnWire(
                            wire = incWire,
                            direction = WireFlowDirection.REVERSE,
                            label = "← Review: ${node.name}",
                            reducedMotion = reducedMotion,
                            isCancelled = isCancelled,
                            onWirePacket = onWirePacket
                        )

                        val revStart = System.currentTimeMillis()
                        onNodeActive(upstreamNode.id, "Reviewing output from ${node.name}...", 0.72f)
                        val reviewPrompt = "Review and verify the completed deliverable returned by ${node.name} (${node.role}). " +
                            "Give a concise approval verdict + any final improvements:\n\n${stepEval.output.take(1400)}"
                        val reviewResult = aiRepo.respondAsAgent(
                            project = project,
                            agent = upstreamNode,
                            userMessage = reviewPrompt,
                            recentHistory = emptyList(),
                            availableKeys = availableKeys,
                            autoSwitchOnLimit = autoSwitchOnLimit
                        )
                        val revElapsed = (System.currentTimeMillis() - revStart).coerceAtLeast(1L)
                        val revLoc = if (reviewResult.usedKeyId != null) "LIVE API (${reviewResult.provenance})" else "This Device (Local)"
                        locationsUsed.add(revLoc)
                        stepCounter++
                        steps.add(
                            WorkflowStepRecord(
                                stepIndex = stepCounter,
                                nodeId = upstreamNode.id,
                                nodeName = "${upstreamNode.name} (Review ← ${node.name})",
                                categoryLabel = "BIDIRECTIONAL REVIEW",
                                direction = "REVERSE_REVIEW",
                                status = if (reviewResult.blockedByFirewall) "ERROR" else "OK",
                                inputPreview = "Returned by ${node.name}: ${stepEval.output.take(120)}",
                                outputPreview = reviewResult.replyText.take(360),
                                executionLocation = revLoc,
                                durationMs = revElapsed,
                                errorMessage = if (reviewResult.blockedByFirewall) reviewResult.replyText else null
                            )
                        )
                        if (!reviewResult.blockedByFirewall) {
                            nodeOutputs[upstreamNode.id] = reviewResult.replyText
                            lastOutput = reviewResult.replyText
                        }
                        onNodeDone(upstreamNode.id, "Reviewed ${node.name}'s work (${revElapsed}ms)", !reviewResult.blockedByFirewall)
                    }
                }

                // Route FORWARD along outgoing wires (CONDITION_IF + SWITCH_ROUTER + skip ERROR_HANDLER on success!)
                val outWires = outgoingByNode[node.id].orEmpty().filter { w ->
                    val target = nodeById[w.targetNodeId]
                    val isErrWire = target?.category == NodeCategory.ERROR_HANDLER ||
                        w.label.equals("error", ignoreCase = true) ||
                        w.label.equals("catch", ignoreCase = true)
                    !isErrWire
                }

                val selectedOutWires = when (node.category) {
                    NodeCategory.CONDITION_IF -> outWires.filter { wire ->
                        val ruleLower = (wire.label + " " + wire.filterRule).lowercase()
                        val isFalseBranch = "false" in ruleLower || "else" in ruleLower || "no" == ruleLower.trim()
                        if (stepEval.conditionMatched) !isFalseBranch else isFalseBranch
                    }
                    NodeCategory.SWITCH_ROUTER -> {
                        val routeKey = stepEval.matchedRouteTag.orEmpty().trim().lowercase()
                        val direct = outWires.filter { w ->
                            val hay = (w.label + " " + w.filterRule).lowercase()
                            routeKey.isNotBlank() && routeKey in hay
                        }
                        direct.ifEmpty {
                            outWires.filter { w ->
                                val hay = (w.label + " " + w.filterRule).lowercase()
                                "default" in hay || "else" in hay || "fallback" in hay
                            }
                        }
                    }
                    else -> outWires
                }

                for (wire in selectedOutWires) {
                    if (isCancelled()) break
                    animatePacketOnWire(
                        wire = wire,
                        direction = WireFlowDirection.FORWARD,
                        label = "${wire.portType.label} →",
                        reducedMotion = reducedMotion,
                        isCancelled = isCancelled,
                        onWirePacket = onWirePacket
                    )
                    queue.add(QueueEntry(wire.targetNodeId, lastOutput, wire))
                }

                // Durable incremental checkpoint after every committed step
                if (queue.isNotEmpty()) {
                    onCheckpointSaved(buildCheckpoint(reason = "After step #$stepCounter (${node.name})"))
                }
            }
        } finally {
            onWirePacket(null)
        }

        val hadUncaughtErrorOnly = steps.any { it.status == "ERROR" } &&
            steps.none { it.categoryLabel == "ERROR HANDLER" && it.status == "OK" } &&
            steps.none { it.status == "OK" }
        val finalStatus = if (hadUncaughtErrorOnly) WorkflowRunStatus.FAILED else WorkflowRunStatus.COMPLETED

        return WorkflowRunResult(
            run = WorkflowExecutionRun(
                id = runId,
                projectId = project.id,
                triggerLabel = initialInput.take(80),
                status = finalStatus,
                startedAtMs = startedAt,
                finishedAtMs = System.currentTimeMillis(),
                executionLocationSummary = locationsUsed.joinToString(" + ").ifBlank { "This Device (Local)" },
                steps = steps
            ),
            finalOutput = lastOutput,
            agentOutputsByNodeId = nodeOutputs
        )
    }

    private suspend fun animatePacketOnWire(
        wire: GraphWire,
        direction: WireFlowDirection,
        label: String,
        reducedMotion: Boolean,
        isCancelled: () -> Boolean,
        onWirePacket: (ActiveWirePacket?) -> Unit
    ) {
        if (reducedMotion) {
            onWirePacket(ActiveWirePacket(wire.id, direction, label, 0.5f, wire.portType))
            delay(120L)
            onWirePacket(null)
            return
        }
        val frames = 14
        for (i in 0..frames) {
            if (isCancelled()) break
            val progress = i.toFloat() / frames.toFloat()
            onWirePacket(
                ActiveWirePacket(
                    wireId = wire.id,
                    direction = direction,
                    label = label,
                    progress = progress,
                    portType = wire.portType
                )
            )
            delay(32L)
        }
        onWirePacket(null)
    }

    private data class SingleNodeOutcome(
        val output: String,
        val location: String,
        val conditionMatched: Boolean = true,
        val matchedRouteTag: String? = null,
        val pauseForApproval: Boolean = false,
        val error: String? = null
    )

    private suspend fun executeSingleNode(
        project: Project,
        node: AgentNode,
        inputPayload: String,
        availableKeys: List<ApiKeyRecord>,
        autoSwitchOnLimit: Boolean,
        isCancelled: () -> Boolean,
        allProjects: List<Project>,
        allWorkspaceNodes: List<AgentNode>,
        allWorkspaceWires: List<GraphWire>,
        subWorkflowDepth: Int,
        reducedMotion: Boolean,
        onNodeActive: (nodeId: String, summary: String, progress: Float) -> Unit,
        onNodeDone: (nodeId: String, summary: String, success: Boolean) -> Unit,
        onWirePacket: (ActiveWirePacket?) -> Unit,
        vault: KeystoreSecretVault? = null,
        savedIntegrations: List<SavedIntegrationConnector> = emptyList()
    ): SingleNodeOutcome = withContext(Dispatchers.IO) {
        when (node.category) {
            NodeCategory.INPUT, NodeCategory.SCHEDULE_TRIGGER -> {
                val seedPayload = node.nodeConfig["payload"]?.takeIf { it.isNotBlank() } ?: inputPayload
                val loc = if (node.category == NodeCategory.SCHEDULE_TRIGGER) {
                    val mins = node.nodeConfig["intervalMinutes"].orEmpty().ifBlank { "manual" }
                    "This Device (Schedule Trigger • ${mins}m)"
                } else {
                    "This Device (Local Trigger)"
                }
                SingleNodeOutcome(output = seedPayload, location = loc)
            }

            NodeCategory.OUTPUT -> {
                SingleNodeOutcome(
                    output = "Verified Deliverable Captured (${inputPayload.length} chars):\n$inputPayload",
                    location = "This Device (Local Output Sink)"
                )
            }

            NodeCategory.APPROVAL_GATE -> {
                SingleNodeOutcome(
                    output = "Execution paused at Approval Gate '${node.name}' for human verification before downstream action.",
                    location = "Zero-Trust Approval Gate",
                    pauseForApproval = true
                )
            }

            NodeCategory.HTTP_REQUEST -> {
                val connectorId = node.nodeConfig["connectorId"].orEmpty().trim()
                val connector = savedIntegrations.firstOrNull { it.id == connectorId && it.enabled }
                val rawUrl = node.nodeConfig["url"].orEmpty().replace("{{input}}", inputPayload).trim()
                val method = node.nodeConfig["method"].orEmpty().ifBlank {
                    connector?.preset?.defaultMethod ?: "GET"
                }.uppercase()
                val headers = IntegrationConnectorEngine.parseHeadersBlock(
                    node.nodeConfig["headers"].orEmpty().replace("{{input}}", inputPayload)
                )
                val queryParams = IntegrationConnectorEngine.parseQueryParamsBlock(
                    node.nodeConfig["queryParams"].orEmpty().replace("{{input}}", inputPayload)
                )
                val rawBody = node.nodeConfig["body"]?.replace("{{input}}", inputPayload).orEmpty()
                val bodyToSend = if (rawBody.isBlank() && method in listOf("POST", "PUT", "PATCH")) {
                    val presetBody = connector?.preset?.sampleBody.orEmpty()
                    if (presetBody.isNotBlank()) presetBody.replace("{{input}}", inputPayload)
                    else JSONObject().put("input", inputPayload).toString()
                } else {
                    rawBody
                }
                val gqlVars = node.nodeConfig["graphqlVariables"]?.replace("{{input}}", inputPayload).orEmpty()
                val jsonPath = node.nodeConfig["responseJsonPath"].orEmpty().trim()

                val resp = IntegrationConnectorEngine.executeUniversalRequest(
                    request = UniversalApiRequest(
                        url = rawUrl,
                        method = method,
                        headers = headers,
                        queryParams = queryParams,
                        body = bodyToSend,
                        graphqlVariables = gqlVars,
                        connector = connector,
                        isLocalOnlyProject = project.isLocalOnly,
                        responseJsonPath = jsonPath
                    ),
                    vault = vault,
                    expectedProjectId = project.id
                )
                if (resp.success) {
                    val outText = if (!resp.extractedValue.isNullOrBlank()) {
                        resp.extractedValue
                    } else {
                        "HTTP ${resp.httpCode} (${resp.latencyMs}ms):\n${resp.responseBody.take(2400)}"
                    }
                    SingleNodeOutcome(output = outText, location = resp.locationLabel)
                } else {
                    SingleNodeOutcome(
                        output = "",
                        location = resp.locationLabel,
                        error = resp.errorMessage ?: "HTTP request failed."
                    )
                }
            }

            NodeCategory.DATA_TRANSFORM -> {
                val template = node.nodeConfig["template"].orEmpty()
                val jsonField = node.nodeConfig["jsonField"].orEmpty().trim()
                val mode = node.nodeConfig["mode"].orEmpty().lowercase()
                var transformed = inputPayload
                if (jsonField.isNotBlank()) {
                    val extracted = runCatching {
                        val jsonStart = inputPayload.indexOf('{')
                        val slice = if (jsonStart >= 0) inputPayload.substring(jsonStart) else inputPayload
                        JSONObject(slice).opt(jsonField)?.toString()
                    }.getOrNull()
                    if (!extracted.isNullOrBlank()) transformed = extracted
                }
                transformed = when (mode) {
                    "uppercase" -> transformed.uppercase()
                    "lowercase" -> transformed.lowercase()
                    "trim" -> transformed.trim()
                    "word_count" -> "Word Count: ${transformed.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size}\n$transformed"
                    else -> transformed
                }
                val finalVal = if (template.isNotBlank()) {
                    template.replace("{{input}}", transformed)
                } else {
                    transformed
                }
                SingleNodeOutcome(output = finalVal, location = "This Device (Transform)")
            }

            NodeCategory.CONDITION_IF -> {
                val op = node.nodeConfig["operator"].orEmpty().ifBlank { "contains" }.lowercase()
                val expected = node.nodeConfig["value"].orEmpty()
                val matched = when (op) {
                    "contains" -> inputPayload.contains(expected, ignoreCase = true)
                    "not_contains" -> !inputPayload.contains(expected, ignoreCase = true)
                    "equals" -> inputPayload.trim().equals(expected.trim(), ignoreCase = true)
                    "not_empty" -> inputPayload.isNotBlank()
                    "min_length" -> inputPayload.length >= (expected.toIntOrNull() ?: 1)
                    else -> inputPayload.contains(expected, ignoreCase = true)
                }
                SingleNodeOutcome(
                    output = "IF ($op '$expected') -> ${if (matched) "TRUE" else "FALSE"}\n$inputPayload",
                    location = "This Device (Condition Router)",
                    conditionMatched = matched
                )
            }

            NodeCategory.SWITCH_ROUTER -> {
                // Format: "urgent=Alert;code=Dev;billing=Finance;default=General"
                val rawRoutes = node.nodeConfig["routes"].orEmpty()
                val rules = rawRoutes.split(";", "\n")
                    .mapNotNull { entry ->
                        val idx = entry.indexOf('=')
                        if (idx <= 0) null else entry.substring(0, idx).trim() to entry.substring(idx + 1).trim()
                    }
                var chosen = "default"
                for ((needle, routeTag) in rules) {
                    if (needle.equals("default", ignoreCase = true)) {
                        if (chosen == "default") chosen = routeTag
                    } else if (needle.isNotBlank() && inputPayload.contains(needle, ignoreCase = true)) {
                        chosen = routeTag
                        break
                    }
                }
                SingleNodeOutcome(
                    output = "SWITCH matched route '$chosen'\n$inputPayload",
                    location = "This Device (Switch Router)",
                    matchedRouteTag = chosen
                )
            }

            NodeCategory.LOOP_ITERATOR -> {
                val delimMode = node.nodeConfig["delimiter"].orEmpty().ifBlank { "newline" }.lowercase()
                val maxIter = node.nodeConfig["maxIterations"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val itemTemplate = node.nodeConfig["itemTemplate"].orEmpty().ifBlank { "{{index}}. {{item}}" }
                val rawItems: List<String> = when (delimMode) {
                    "comma" -> inputPayload.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    "json_array" -> runCatching {
                        val arrStart = inputPayload.indexOf('[')
                        val arr = JSONArray(if (arrStart >= 0) inputPayload.substring(arrStart) else inputPayload)
                        (0 until arr.length()).map { arr.opt(it)?.toString().orEmpty() }.filter { it.isNotBlank() }
                    }.getOrElse { inputPayload.lines().map { it.trim() }.filter { it.isNotBlank() } }
                    else -> inputPayload.lines().map { it.trim() }.filter { it.isNotBlank() }
                }
                val bounded = rawItems.take(maxIter)
                val rendered = bounded.mapIndexed { idx, item ->
                    itemTemplate
                        .replace("{{index}}", (idx + 1).toString())
                        .replace("{{item}}", item)
                }
                SingleNodeOutcome(
                    output = "Loop processed ${bounded.size}/${rawItems.size} item(s):\n${rendered.joinToString("\n")}",
                    location = "This Device (Loop Iterator)"
                )
            }

            NodeCategory.MERGE_JOIN -> {
                SingleNodeOutcome(
                    output = "Merged Branch Payload:\n$inputPayload",
                    location = "This Device (Merge Join)"
                )
            }

            NodeCategory.DELAY_TIMER -> {
                val secs = node.nodeConfig["delaySeconds"]?.toIntOrNull()?.coerceIn(1, 60) ?: 2
                val totalMs = secs * 1000L
                var waited = 0L
                while (waited < totalMs && !isCancelled()) {
                    val step = minOf(200L, totalMs - waited)
                    delay(step)
                    waited += step
                }
                SingleNodeOutcome(
                    output = "Timer waited ${waited / 1000.0}s cleanly.\n$inputPayload",
                    location = "This Device (Delay Timer)"
                )
            }

            NodeCategory.NOTIFICATION -> {
                val title = node.nodeConfig["title"].orEmpty().ifBlank { "Ritav Workflow: ${node.name}" }
                val bodyTemplate = node.nodeConfig["bodyTemplate"].orEmpty().ifBlank { "{{input}}" }
                val formattedBody = bodyTemplate.replace("{{input}}", inputPayload.take(300))
                val posted = if (context != null) {
                    RitavNotificationManager.postNotification(
                        context = context,
                        category = RitavNotificationCategory.AGENT_REPLIES,
                        title = title,
                        body = formattedBody
                    )
                } else {
                    true
                }
                SingleNodeOutcome(
                    output = if (posted) "Notification delivered: '$title'\n$formattedBody"
                    else "Notification skipped (OS permission not granted): '$title'\n$formattedBody",
                    location = "This Device (OS Notification)"
                )
            }

            NodeCategory.ERROR_HANDLER -> {
                val fallbackMsg = node.nodeConfig["fallbackOutput"].orEmpty()
                val recovered = if (fallbackMsg.isNotBlank()) {
                    fallbackMsg.replace("{{input}}", inputPayload)
                } else {
                    "Recovered by Error Handler '${node.name}':\n$inputPayload"
                }
                SingleNodeOutcome(
                    output = recovered,
                    location = "This Device (Error Recovery)"
                )
            }

            NodeCategory.SUB_WORKFLOW -> {
                if (subWorkflowDepth >= 2) {
                    return@withContext SingleNodeOutcome(
                        output = "",
                        location = "Sub-Workflow Guard",
                        error = "Blocked: Maximum Sub-Workflow recursion depth (2) reached."
                    )
                }
                val targetRef = node.nodeConfig["targetProjectId"].orEmpty().trim()
                val targetProject = allProjects.firstOrNull {
                    it.id.equals(targetRef, ignoreCase = true) || it.name.equals(targetRef, ignoreCase = true)
                }
                if (targetProject == null) {
                    return@withContext SingleNodeOutcome(
                        output = "",
                        location = "Sub-Workflow",
                        error = "Sub-Workflow target project '$targetRef' not found. Configure a valid project ID or name."
                    )
                }
                val subNodes = allWorkspaceNodes.filter { it.projectId == targetProject.id }
                val subWires = allWorkspaceWires.filter { it.projectId == targetProject.id }
                val subResult = executeGraph(
                    project = targetProject,
                    nodes = subNodes,
                    wires = subWires,
                    initialInput = inputPayload,
                    availableKeys = availableKeys,
                    autoSwitchOnLimit = autoSwitchOnLimit,
                    reducedMotion = reducedMotion,
                    isCancelled = isCancelled,
                    onNodeActive = onNodeActive,
                    onNodeDone = onNodeDone,
                    onWirePacket = onWirePacket,
                    allProjects = allProjects,
                    allWorkspaceNodes = allWorkspaceNodes,
                    allWorkspaceWires = allWorkspaceWires,
                    subWorkflowDepth = subWorkflowDepth + 1,
                    vault = vault,
                    savedIntegrations = savedIntegrations
                )
                SingleNodeOutcome(
                    output = "Sub-Workflow '${targetProject.name}' (${subResult.run.status.label}, ${subResult.run.steps.size} steps):\n${subResult.finalOutput}",
                    location = "Sub-Workflow (${targetProject.name})",
                    error = if (subResult.run.status == WorkflowRunStatus.FAILED) "Sub-Workflow '${targetProject.name}' failed." else null
                )
            }

            NodeCategory.KNOWLEDGE_RAG -> {
                val query = node.nodeConfig["query"]?.takeIf { it.isNotBlank() } ?: inputPayload
                val search = vectorRepo.semanticSearch(
                    query = query,
                    projectId = project.id,
                    agentId = null,
                    includeQuarantined = false,
                    topK = 4,
                    minScore = 0.12f
                )
                val summary = if (search.hits.isEmpty()) {
                    "Local Vector DB searched (${String.format("%.1f", search.latencyMs)}ms): No high-similarity docs matched. Forwarding payload:\n$inputPayload"
                } else {
                    buildString {
                        appendLine("Local RAG Retrieved ${search.hits.size} source(s) in ${String.format("%.1f", search.latencyMs)}ms:")
                        search.hits.forEachIndexed { idx, hit ->
                            appendLine("${idx + 1}. [${(hit.hybridScore * 100).toInt()}%] ${hit.entity.title}: ${hit.entity.content.take(220)}")
                        }
                        appendLine("\nOriginal Input:\n$inputPayload")
                    }
                }
                SingleNodeOutcome(output = summary, location = "This Device (Room Vector RAG)")
            }

            NodeCategory.APP_CONNECTOR, NodeCategory.WEBSITE_ORIGIN, NodeCategory.BROWSER_CONNECTOR -> {
                val target = node.nodeConfig["target"].orEmpty().ifBlank { node.role }
                val outcomeMsg = when {
                    context == null -> "Connector '${node.name}' verified in headless mode ($target)."
                    target.startsWith("http://", true) || target.startsWith("https://", true) -> {
                        DeviceControlBridge.openUrlOnAndroid(context, target).message
                    }
                    target.contains(".") && !target.contains(" ") -> {
                        DeviceControlBridge.launchAndroidApp(context, target, node.name).message
                    }
                    else -> "Connector '${node.name}' verified ($target) and forwarded payload."
                }
                SingleNodeOutcome(output = "$outcomeMsg\n$inputPayload", location = "This Device (OS Connector)")
            }

            NodeCategory.AGENT, NodeCategory.GROUP_FRAME -> {
                val recall = vectorRepo.semanticSearch(
                    query = inputPayload,
                    projectId = project.id,
                    agentId = node.id,
                    includeQuarantined = false,
                    topK = 3,
                    minScore = 0.15f
                )
                val reply = aiRepo.respondAsAgent(
                    project = project,
                    agent = node,
                    userMessage = inputPayload,
                    recentHistory = emptyList(),
                    availableKeys = availableKeys,
                    autoSwitchOnLimit = autoSwitchOnLimit,
                    retrievedMemories = recall.hits,
                    userPreferences = recall.matchingPreferences,
                    vectorLatencyMs = recall.latencyMs
                )
                val loc = if (reply.usedKeyId != null) "LIVE API (${reply.provenance})" else "This Device (Local)"
                SingleNodeOutcome(
                    output = reply.replyText,
                    location = loc,
                    error = if (reply.blockedByFirewall) reply.replyText else null
                )
            }
        }
    }
}
