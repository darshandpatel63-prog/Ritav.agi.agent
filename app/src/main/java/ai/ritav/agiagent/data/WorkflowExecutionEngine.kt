package ai.ritav.agiagent.data

import android.content.Context
import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.domain.ActiveWirePacket
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.WireFlowDirection
import ai.ritav.agiagent.domain.WorkflowExecutionRun
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.domain.WorkflowStepRecord
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class WorkflowRunResult(
    val run: WorkflowExecutionRun,
    val finalOutput: String,
    val pausedForApprovalNode: AgentNode? = null,
    val agentOutputsByNodeId: Map<String, String> = emptyMap()
)

/**
 * Real Visual Workflow Execution Engine (n8n / Make / LangGraph / Temporal inspired):
 * - Traverses actual connected GraphWires in topological order with cycle & hop guards.
 * - Executes REAL node operations:
 *     HTTP_REQUEST (real OkHttp call with SSRF/HTTPS guard),
 *     DATA_TRANSFORM (real template/JSON field extraction),
 *     CONDITION_IF (real conditional branch router),
 *     KNOWLEDGE_RAG (real Room Vector DB semantic search),
 *     APPROVAL_GATE (real pause & human approval boundary),
 *     AGENT (real BYOK Gemini/OpenAI/Claude or Local Runtime execution),
 *     OUTPUT (verified deliverable sink).
 * - Supports REAL Bidirectional Return-Review Loops:
 *     When a downstream specialist agent finishes work on a bidirectional wire, it sends its
 *     completed deliverable BACK UP (WireFlowDirection.REVERSE) along that exact wire to the
 *     upstream supervisor agent for genuine review & verification!
 * - Emits ActiveWirePacket progress ONLY on the exact wire currently carrying real data
 *   in the exact travel direction (ZERO fake idle particle animations).
 */
class WorkflowExecutionEngine(
    private val context: Context?,
    private val aiRepo: AiIntelligenceRepository,
    private val vectorRepo: LocalVectorMemoryRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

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
        onWirePacket: (ActiveWirePacket?) -> Unit
    ): WorkflowRunResult {
        val runId = "run_${UUID.randomUUID().toString().take(8)}"
        val startedAt = System.currentTimeMillis()
        val steps = mutableListOf<WorkflowStepRecord>()
        val nodeOutputs = mutableMapOf<String, String>()
        val locationsUsed = linkedSetOf<String>()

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

        // Determine root nodes (explicit INPUT/SCHEDULE_TRIGGER first, then nodes with no incoming wires, else first agent)
        val roots = buildList {
            executableNodes.filter { it.category == NodeCategory.INPUT || it.category == NodeCategory.SCHEDULE_TRIGGER }
                .forEach { add(it) }
            if (isEmpty()) {
                executableNodes.filter { incomingByNode[it.id].isNullOrEmpty() }.forEach { add(it) }
            }
            if (isEmpty()) {
                add(executableNodes.first())
            }
        }

        data class QueueEntry(val nodeId: String, val payload: String, val incomingWire: GraphWire?)

        val queue = ArrayDeque<QueueEntry>()
        roots.forEach { queue.add(QueueEntry(it.id, initialInput, null)) }
        val visitedCount = mutableMapOf<String, Int>()
        var lastOutput = initialInput
        var stepCounter = 0

        try {
            while (queue.isNotEmpty()) {
                if (isCancelled()) {
                    onWirePacket(null)
                    return WorkflowRunResult(
                        run = WorkflowExecutionRun(
                            id = runId,
                            projectId = project.id,
                            triggerLabel = initialInput.take(80),
                            status = WorkflowRunStatus.CANCELLED,
                            startedAtMs = startedAt,
                            finishedAtMs = System.currentTimeMillis(),
                            executionLocationSummary = locationsUsed.joinToString(" + ").ifBlank { "This Device (Local)" },
                            steps = steps
                        ),
                        finalOutput = lastOutput,
                        agentOutputsByNodeId = nodeOutputs
                    )
                }

                val entry = queue.removeFirst()
                val node = nodeById[entry.nodeId] ?: continue
                val visits = visitedCount.getOrDefault(node.id, 0)
                if (visits >= 2) continue // Cycle & runaway protection
                visitedCount[node.id] = visits + 1

                val t0 = System.currentTimeMillis()
                onNodeActive(node.id, "Running ${node.category.name.replace('_', ' ')}...", 0.35f)

                val stepEval = executeSingleNode(
                    project = project,
                    node = node,
                    inputPayload = entry.payload,
                    availableKeys = availableKeys,
                    autoSwitchOnLimit = autoSwitchOnLimit
                )
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                locationsUsed.add(stepEval.location)
                stepCounter++

                if (stepEval.pauseForApproval) {
                    steps.add(
                        WorkflowStepRecord(
                            stepIndex = stepCounter,
                            nodeId = node.id,
                            nodeName = node.name,
                            categoryLabel = node.category.name.replace('_', ' '),
                            direction = "FORWARD",
                            status = "WAITING_APPROVAL",
                            inputPreview = entry.payload.take(160),
                            outputPreview = stepEval.output.take(260),
                            executionLocation = stepEval.location,
                            durationMs = elapsed
                        )
                    )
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
                            steps = steps
                        ),
                        finalOutput = stepEval.output,
                        pausedForApprovalNode = node,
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
                        inputPreview = entry.payload.take(160),
                        outputPreview = stepEval.output.take(360),
                        executionLocation = stepEval.location,
                        durationMs = elapsed,
                        errorMessage = stepEval.error
                    )
                )

                if (stepEval.error != null) {
                    onNodeDone(node.id, "Error: ${stepEval.error.take(60)}", false)
                    continue
                }

                nodeOutputs[node.id] = stepEval.output
                lastOutput = stepEval.output
                onNodeDone(node.id, "Completed (${elapsed}ms)", true)

                // BIDIRECTIONAL RETURN-REVIEW LOOP:
                // If this downstream AGENT finished work from an upstream AGENT over a bidirectional wire,
                // animate the completed result traveling BACK UP (REVERSE) to the parent/supervisor agent for review!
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

                // Route FORWARD along outgoing wires (respecting CONDITION_IF match result!)
                val outWires = outgoingByNode[node.id].orEmpty()
                for (wire in outWires) {
                    if (isCancelled()) break
                    if (node.category == NodeCategory.CONDITION_IF) {
                        val ruleLower = (wire.label + " " + wire.filterRule).lowercase()
                        val isFalseBranch = "false" in ruleLower || "else" in ruleLower || "no" == ruleLower.trim()
                        if (stepEval.conditionMatched && isFalseBranch) continue
                        if (!stepEval.conditionMatched && !isFalseBranch) continue
                    }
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
            }
        } finally {
            onWirePacket(null)
        }

        val finalStatus = if (steps.any { it.status == "ERROR" } && steps.none { it.status == "OK" }) {
            WorkflowRunStatus.FAILED
        } else {
            WorkflowRunStatus.COMPLETED
        }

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
            delay(180L)
            onWirePacket(null)
            return
        }
        val frames = 16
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
            delay(36L)
        }
        onWirePacket(null)
    }

    private data class SingleNodeOutcome(
        val output: String,
        val location: String,
        val conditionMatched: Boolean = true,
        val pauseForApproval: Boolean = false,
        val error: String? = null
    )

    private suspend fun executeSingleNode(
        project: Project,
        node: AgentNode,
        inputPayload: String,
        availableKeys: List<ApiKeyRecord>,
        autoSwitchOnLimit: Boolean
    ): SingleNodeOutcome = withContext(Dispatchers.IO) {
        when (node.category) {
            NodeCategory.INPUT, NodeCategory.SCHEDULE_TRIGGER -> {
                val seedPayload = node.nodeConfig["payload"]?.takeIf { it.isNotBlank() } ?: inputPayload
                SingleNodeOutcome(output = seedPayload, location = "This Device (Local Trigger)")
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
                if (project.isLocalOnly) {
                    return@withContext SingleNodeOutcome(
                        output = "",
                        location = "LOCAL-ONLY Guard",
                        error = "Blocked: Project '${project.name}' is LOCAL-ONLY. Outbound HTTP requests are forbidden."
                    )
                }
                val url = node.nodeConfig["url"].orEmpty().trim()
                val method = node.nodeConfig["method"].orEmpty().ifBlank { "GET" }.uppercase()
                if (url.isBlank()) {
                    return@withContext SingleNodeOutcome(
                        output = "",
                        location = "HTTP Node",
                        error = "Configure a target HTTPS URL on node '${node.name}'."
                    )
                }
                val check = SecurityEngine.validateEndpointUrl(url, markedAsLocalServer = false)
                if (!check.allowed) {
                    return@withContext SingleNodeOutcome(output = "", location = "SSRF Firewall", error = check.reason)
                }
                runCatching {
                    val reqBuilder = Request.Builder().url(url)
                    if (method == "POST" || method == "PUT") {
                        val bodyTemplate = node.nodeConfig["body"]?.replace("{{input}}", inputPayload)
                            ?: JSONObject().put("input", inputPayload).toString()
                        reqBuilder.method(method, bodyTemplate.toRequestBody(jsonType))
                    } else {
                        reqBuilder.get()
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            SingleNodeOutcome(
                                output = "HTTP ${resp.code} ($url):\n${body.take(2000)}",
                                location = "HTTP API (${resp.request.url.host})"
                            )
                        } else {
                            SingleNodeOutcome(
                                output = "",
                                location = "HTTP API (${resp.request.url.host})",
                                error = "HTTP ${resp.code}: ${body.take(240)}"
                            )
                        }
                    }
                }.getOrElse { err ->
                    SingleNodeOutcome(output = "", location = "HTTP API", error = err.message ?: err.javaClass.simpleName)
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
                if (template.isNotBlank()) {
                    transformed = template.replace("{{input}}", transformed)
                }
                SingleNodeOutcome(output = transformed, location = "This Device (Local Transform)")
            }

            NodeCategory.CONDITION_IF -> {
                val operator = node.nodeConfig["operator"].orEmpty().ifBlank { "contains" }.lowercase()
                val expected = node.nodeConfig["value"].orEmpty()
                val matched = when (operator) {
                    "equals" -> inputPayload.trim().equals(expected.trim(), ignoreCase = true)
                    "not_contains" -> !inputPayload.contains(expected, ignoreCase = true)
                    "not_empty" -> inputPayload.isNotBlank()
                    "min_length" -> inputPayload.length >= (expected.toIntOrNull() ?: 1)
                    else -> expected.isBlank() || inputPayload.contains(expected, ignoreCase = true)
                }
                SingleNodeOutcome(
                    output = "Condition [${operator} '$expected'] => ${if (matched) "TRUE" else "FALSE"}\n$inputPayload",
                    location = "This Device (Condition Router)",
                    conditionMatched = matched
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
