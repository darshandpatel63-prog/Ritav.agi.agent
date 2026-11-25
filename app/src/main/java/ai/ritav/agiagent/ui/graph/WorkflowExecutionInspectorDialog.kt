package ai.ritav.agiagent.ui.graph

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Switch
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.domain.WorkflowCheckpoint
import ai.ritav.agiagent.domain.WorkflowExecutionRun
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.domain.WorkflowStepRecord
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

/**
 * Dialog to trigger a REAL end-to-end execution of the active Blueprint Graph.
 */
@Composable
fun WorkflowRunTriggerDialog(
    projectName: String,
    nodeCount: Int,
    wireCount: Int,
    isLocalOnly: Boolean,
    onRunWorkflow: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var triggerInput by remember {
        mutableStateOf("Analyze current project architecture, generate deliverables, and run supervisor review")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PlayArrow, null, tint = VerifiedMint)
                Text("Run Blueprint Graph")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Executes $nodeCount nodes across $wireCount real wired connections in '$projectName'. " +
                        "Data packets animate ONLY on the exact active wire in their true direction (→ Forward / ← Reverse Review).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = (if (isLocalOnly) VerifiedMint else ElectricCyan).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, (if (isLocalOnly) VerifiedMint else ElectricCyan).copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (isLocalOnly) {
                            "Run Boundary: LOCAL-ONLY (HTTP & Cloud APIs blocked)"
                        } else {
                            "Run Boundary: Local Device + Configured BYOK APIs (SSRF Guard ON)"
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLocalOnly) VerifiedMint else ElectricCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedTextField(
                    value = triggerInput,
                    onValueChange = { triggerInput = it },
                    label = { Text("Workflow Trigger Prompt / Input Payload *") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_trigger_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (triggerInput.isNotBlank()) {
                        onRunWorkflow(triggerInput.trim())
                        onDismiss()
                    }
                },
                enabled = triggerInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                modifier = Modifier.testTag("confirm_run_workflow_btn")
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Start Real Run", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Execution Trace Inspector for all persisted WorkflowExecutionRuns (n8n / Temporal / LangGraph style).
 */
@Composable
fun WorkflowExecutionInspectorDialog(
    runs: List<WorkflowExecutionRun>,
    checkpoints: List<WorkflowCheckpoint>,
    isRunning: Boolean,
    onStopRun: () -> Unit,
    onResumeCheckpoint: (WorkflowCheckpoint) -> Unit,
    onStartNewRun: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var selectedRunId by remember(runs) { mutableStateOf(runs.firstOrNull()?.id) }
    val selectedRun = runs.firstOrNull { it.id == selectedRunId } ?: runs.firstOrNull()
    val matchingCheckpoint = checkpoints.firstOrNull { it.runId == selectedRun?.id } ?: checkpoints.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Timeline, null, tint = ElectricCyan)
                    Text("Execution Traces (${runs.size})")
                }
                if (isRunning) {
                    OutlinedButton(
                        onClick = onStopRun,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BiolumCoral)
                    ) {
                        Icon(Icons.Default.Stop, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Stop", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        text = {
            if (runs.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No workflow runs recorded yet for this project.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Tap 'Run Graph' to execute connected agents, HTTP/Transform/IF/RAG nodes, and bidirectional supervisor reviews.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Run selector pills
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(runs.take(8), key = { it.id }) { run ->
                            val isSel = run.id == selectedRun?.id
                            val stColor = runStatusColor(run.status)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) stColor.copy(alpha = 0.16f) else glass.glassTop,
                                border = BorderStroke(1.dp, if (isSel) stColor else glass.dockBorder),
                                onClick = { selectedRunId = run.id },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = run.triggerLabel.ifBlank { run.id },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${run.steps.size} steps • ${run.executionLocationSummary}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = run.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = stColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    selectedRun?.let { run ->
                        val totalMs = ((run.finishedAtMs ?: System.currentTimeMillis()) - run.startedAtMs).coerceAtLeast(1L)
                        Text(
                            text = "Run ${run.id} • ${run.status.label} • ${totalMs}ms",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        if (matchingCheckpoint != null && matchingCheckpoint.nextNodeIds.isNotEmpty() && !isRunning) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SolarAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Durable Checkpoint Ready",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SolarAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${matchingCheckpoint.reason} • ${matchingCheckpoint.nextNodeIds.size} queued node(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Button(
                                        onClick = {
                                            onResumeCheckpoint(matchingCheckpoint)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = Color.Black),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("resume_checkpoint_btn")
                                    ) {
                                        Text("Resume", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(run.steps, key = { "${run.id}_${it.stepIndex}_${it.nodeId}" }) { step ->
                                WorkflowStepTraceCard(step = step)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isRunning) {
                Button(onClick = {
                    onDismiss()
                    onStartNewRun()
                }) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Run Graph")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun WorkflowStepTraceCard(step: WorkflowStepRecord) {
    val isReverse = step.direction == "REVERSE_REVIEW"
    val tint = when {
        step.status == "ERROR" -> BiolumCoral
        step.status == "WAITING_APPROVAL" -> SolarAmber
        isReverse -> SolarAmber
        else -> VerifiedMint
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            step.status == "ERROR" -> Icons.Default.Error
                            step.status == "WAITING_APPROVAL" -> Icons.Default.PauseCircle
                            isReverse -> Icons.AutoMirrored.Filled.ArrowBack
                            else -> Icons.Default.CheckCircle
                        },
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "#${step.stepIndex} ${step.nodeName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (step.attempts > 1) "${step.attempts}x • ${step.durationMs}ms" else "${step.durationMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontFamily = FontFamily.Monospace
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(tint.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(
                            imageVector = if (isReverse) Icons.AutoMirrored.Filled.ArrowBack else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = if (isReverse) "RETURN REVIEW" else step.categoryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = step.executionLocation,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (step.errorMessage != null) {
                Text(
                    text = "Error: ${step.errorMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BiolumCoral
                )
            } else if (step.outputPreview.isNotBlank()) {
                Text(
                    text = step.outputPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun runStatusColor(status: WorkflowRunStatus): Color = when (status) {
    WorkflowRunStatus.RUNNING -> ElectricCyan
    WorkflowRunStatus.COMPLETED -> VerifiedMint
    WorkflowRunStatus.PAUSED_APPROVAL -> SolarAmber
    WorkflowRunStatus.FAILED -> BiolumCoral
    WorkflowRunStatus.CANCELLED -> Color(0xFF94A3B8)
}

/**
 * Real Configuration Dialog for HTTP_REQUEST, DATA_TRANSFORM, CONDITION_IF, KNOWLEDGE_RAG,
 * INPUT, SCHEDULE_TRIGGER, and APP/WEBSITE/BROWSER connectors.
 */
@Composable
fun NodeConfigEditorDialog(
    node: AgentNode,
    savedIntegrations: List<SavedIntegrationConnector> = emptyList(),
    onSaveConfig: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember(node.id) { mutableStateOf(node.nodeConfig["url"].orEmpty()) }
    var method by remember(node.id) { mutableStateOf(node.nodeConfig["method"].orEmpty().ifBlank { "GET" }) }
    var body by remember(node.id) { mutableStateOf(node.nodeConfig["body"].orEmpty()) }
    var connectorId by remember(node.id) { mutableStateOf(node.nodeConfig["connectorId"].orEmpty()) }
    var headersBlock by remember(node.id) { mutableStateOf(node.nodeConfig["headers"].orEmpty()) }
    var queryParamsBlock by remember(node.id) { mutableStateOf(node.nodeConfig["queryParams"].orEmpty()) }
    var graphqlVars by remember(node.id) { mutableStateOf(node.nodeConfig["graphqlVariables"].orEmpty()) }
    var responseJsonPath by remember(node.id) { mutableStateOf(node.nodeConfig["responseJsonPath"].orEmpty()) }

    var template by remember(node.id) { mutableStateOf(node.nodeConfig["template"].orEmpty()) }
    var jsonField by remember(node.id) { mutableStateOf(node.nodeConfig["jsonField"].orEmpty()) }
    var transformMode by remember(node.id) { mutableStateOf(node.nodeConfig["mode"].orEmpty().ifBlank { "none" }) }

    var condOperator by remember(node.id) { mutableStateOf(node.nodeConfig["operator"].orEmpty().ifBlank { "contains" }) }
    var condValue by remember(node.id) { mutableStateOf(node.nodeConfig["value"].orEmpty()) }

    var switchRoutes by remember(node.id) { mutableStateOf(node.nodeConfig["routes"].orEmpty().ifBlank { "urgent=Alert;code=Dev;default=General" }) }
    var loopDelimiter by remember(node.id) { mutableStateOf(node.nodeConfig["delimiter"].orEmpty().ifBlank { "newline" }) }
    var loopMaxIter by remember(node.id) { mutableStateOf(node.nodeConfig["maxIterations"].orEmpty().ifBlank { "20" }) }
    var loopItemTemplate by remember(node.id) { mutableStateOf(node.nodeConfig["itemTemplate"].orEmpty().ifBlank { "{{index}}. {{item}}" }) }

    var mergeSep by remember(node.id) { mutableStateOf(node.nodeConfig["separator"].orEmpty().ifBlank { "\n---\n" }) }
    var mergeDedup by remember(node.id) { mutableStateOf(node.nodeConfig["deduplicate"] != "false") }

    var delaySeconds by remember(node.id) { mutableStateOf(node.nodeConfig["delaySeconds"].orEmpty().ifBlank { "3" }) }
    var notifyTitle by remember(node.id) { mutableStateOf(node.nodeConfig["title"].orEmpty().ifBlank { node.name }) }
    var notifyBody by remember(node.id) { mutableStateOf(node.nodeConfig["bodyTemplate"].orEmpty().ifBlank { "{{input}}" }) }
    var errorFallback by remember(node.id) { mutableStateOf(node.nodeConfig["fallbackOutput"].orEmpty()) }
    var subTargetProject by remember(node.id) { mutableStateOf(node.nodeConfig["targetProjectId"].orEmpty()) }

    var scheduleMinutes by remember(node.id) { mutableStateOf(node.nodeConfig["intervalMinutes"].orEmpty().ifBlank { "60" }) }
    var scheduleEnabled by remember(node.id) { mutableStateOf(node.nodeConfig["enabled"] == "true") }

    var ragQuery by remember(node.id) { mutableStateOf(node.nodeConfig["query"].orEmpty()) }
    var target by remember(node.id) { mutableStateOf(node.nodeConfig["target"].orEmpty().ifBlank { node.role }) }
    var payload by remember(node.id) { mutableStateOf(node.nodeConfig["payload"].orEmpty()) }
    var retryMax by remember(node.id) { mutableStateOf(node.nodeConfig["retryMaxAttempts"].orEmpty().ifBlank { "0" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure ${node.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Node Type: ${node.category.name.replace('_', ' ')}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                when (node.category) {
                    NodeCategory.HTTP_REQUEST -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("GET", "POST", "PUT", "PATCH", "DELETE", "GRAPHQL").forEach { m ->
                                FilterChip(
                                    selected = method == m,
                                    onClick = { method = m },
                                    label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (savedIntegrations.isNotEmpty()) {
                            Text(
                                text = "Bind Saved Connector (Keystore Auth)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = connectorId.isBlank(),
                                    onClick = { connectorId = "" },
                                    label = { Text("None", style = MaterialTheme.typography.labelSmall) }
                                )
                                savedIntegrations.forEach { conn ->
                                    FilterChip(
                                        selected = connectorId == conn.id,
                                        onClick = {
                                            connectorId = conn.id
                                            if (url.isBlank()) url = conn.preset.testPath
                                        },
                                        label = { Text(conn.name, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text(if (connectorId.isNotBlank()) "Relative Path or Full HTTPS URL" else "HTTPS Endpoint URL *") },
                            placeholder = { Text(if (connectorId.isNotBlank()) "/repos/owner/repo" else "https://api.github.com/zen") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = headersBlock,
                            onValueChange = { headersBlock = it },
                            label = { Text("Custom Headers (Key: Value per line)") },
                            placeholder = { Text("Accept: application/json") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = queryParamsBlock,
                            onValueChange = { queryParamsBlock = it },
                            label = { Text("Query Params (key=value per line)") },
                            placeholder = { Text("per_page=10") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (method != "GET") {
                            OutlinedTextField(
                                value = body,
                                onValueChange = { body = it },
                                label = { Text(if (method == "GRAPHQL") "GraphQL Query (use {{input}})" else "JSON / Request Body (use {{input}})") },
                                placeholder = {
                                    Text(if (method == "GRAPHQL") "query { viewer { login } }" else "{\"prompt\": \"{{input}}\"}")
                                },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (method == "GRAPHQL") {
                            OutlinedTextField(
                                value = graphqlVars,
                                onValueChange = { graphqlVars = it },
                                label = { Text("GraphQL Variables JSON (optional)") },
                                placeholder = { Text("{\"limit\": 5}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = responseJsonPath,
                            onValueChange = { responseJsonPath = it },
                            label = { Text("Extract JSON Dot-Path (optional)") },
                            placeholder = { Text("e.g. data.items.0.title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.DATA_TRANSFORM -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("none" to "Raw", "trim" to "Trim", "uppercase" to "UPPER", "word_count" to "Count").forEach { (k, lbl) ->
                                FilterChip(selected = transformMode == k, onClick = { transformMode = k }, label = { Text(lbl) })
                            }
                        }
                        OutlinedTextField(
                            value = jsonField,
                            onValueChange = { jsonField = it },
                            label = { Text("Extract JSON Field (optional)") },
                            placeholder = { Text("e.g. summary or data") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = template,
                            onValueChange = { template = it },
                            label = { Text("Output Template (use {{input}})") },
                            placeholder = { Text("Structured Report:\n{{input}}") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.CONDITION_IF -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("contains", "not_contains", "equals", "not_empty", "min_length").forEach { op ->
                                FilterChip(
                                    selected = condOperator == op,
                                    onClick = { condOperator = op },
                                    label = { Text(op, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = condValue,
                            onValueChange = { condValue = it },
                            label = { Text("Expected Match Value") },
                            placeholder = { Text("e.g. approved or 50") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Tip: Name an outgoing wire 'False' or 'Else' to route unmatched payloads separately.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    NodeCategory.SWITCH_ROUTER -> {
                        OutlinedTextField(
                            value = switchRoutes,
                            onValueChange = { switchRoutes = it },
                            label = { Text("Switch Rules (keyword=WireLabel;...)") },
                            placeholder = { Text("urgent=Alert;code=Dev;default=General") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Matches incoming text against each keyword and routes ONLY along outgoing wires whose label matches the chosen route tag.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    NodeCategory.LOOP_ITERATOR -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("newline", "comma", "json_array").forEach { d ->
                                FilterChip(selected = loopDelimiter == d, onClick = { loopDelimiter = d }, label = { Text(d) })
                            }
                        }
                        OutlinedTextField(
                            value = loopMaxIter,
                            onValueChange = { loopMaxIter = it.filter(Char::isDigit) },
                            label = { Text("Max Items (1-50)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = loopItemTemplate,
                            onValueChange = { loopItemTemplate = it },
                            label = { Text("Item Template ({{index}}, {{item}})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.MERGE_JOIN -> {
                        OutlinedTextField(
                            value = mergeSep,
                            onValueChange = { mergeSep = it },
                            label = { Text("Join Separator") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Deduplicate identical branch outputs", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = mergeDedup, onCheckedChange = { mergeDedup = it })
                        }
                    }

                    NodeCategory.DELAY_TIMER -> {
                        OutlinedTextField(
                            value = delaySeconds,
                            onValueChange = { delaySeconds = it.filter(Char::isDigit) },
                            label = { Text("Wait Seconds (1-60s, cancellable)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.NOTIFICATION -> {
                        OutlinedTextField(
                            value = notifyTitle,
                            onValueChange = { notifyTitle = it },
                            label = { Text("Android Notification Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = notifyBody,
                            onValueChange = { notifyBody = it },
                            label = { Text("Body Template (use {{input}})") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.ERROR_HANDLER -> {
                        OutlinedTextField(
                            value = errorFallback,
                            onValueChange = { errorFallback = it },
                            label = { Text("Fallback Recovery Template ({{input}})") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Wire any node to this Error Handler to catch failures cleanly instead of halting the workflow.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    NodeCategory.SUB_WORKFLOW -> {
                        OutlinedTextField(
                            value = subTargetProject,
                            onValueChange = { subTargetProject = it },
                            label = { Text("Target Project Name or ID") },
                            placeholder = { Text("e.g. Ritav Launchpad") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.SCHEDULE_TRIGGER -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable WorkManager Schedule", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Survives app restarts (min 15 min per Android OS)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = scheduleEnabled, onCheckedChange = { scheduleEnabled = it })
                        }
                        OutlinedTextField(
                            value = scheduleMinutes,
                            onValueChange = { scheduleMinutes = it.filter(Char::isDigit) },
                            label = { Text("Interval Minutes (min 15)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = payload,
                            onValueChange = { payload = it },
                            label = { Text("Scheduled Trigger Payload") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.KNOWLEDGE_RAG -> {
                        OutlinedTextField(
                            value = ragQuery,
                            onValueChange = { ragQuery = it },
                            label = { Text("Custom Vector Search Query (blank = use incoming input)") },
                            placeholder = { Text("e.g. security architecture rules") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    NodeCategory.INPUT -> {
                        OutlinedTextField(
                            value = payload,
                            onValueChange = { payload = it },
                            label = { Text("Default Trigger Payload (optional)") },
                            placeholder = { Text("Leave blank to use runtime prompt") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        OutlinedTextField(
                            value = target,
                            onValueChange = { target = it },
                            label = { Text("Target Package Name or HTTPS URL") },
                            placeholder = { Text("e.g. com.whatsapp or https://github.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                HorizontalDivider()
                Text("Retry Policy (Exponential Backoff)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("0", "1", "2", "3").forEach { r ->
                        FilterChip(
                            selected = retryMax == r,
                            onClick = { retryMax = r },
                            label = { Text(if (r == "0") "No Retry" else "${r}x Retry", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val base = when (node.category) {
                    NodeCategory.HTTP_REQUEST -> mapOf(
                        "url" to url.trim(),
                        "method" to method,
                        "body" to body,
                        "connectorId" to connectorId,
                        "headers" to headersBlock.trim(),
                        "queryParams" to queryParamsBlock.trim(),
                        "graphqlVariables" to graphqlVars.trim(),
                        "responseJsonPath" to responseJsonPath.trim()
                    )
                    NodeCategory.DATA_TRANSFORM -> mapOf("template" to template, "jsonField" to jsonField.trim(), "mode" to transformMode)
                    NodeCategory.CONDITION_IF -> mapOf("operator" to condOperator, "value" to condValue)
                    NodeCategory.SWITCH_ROUTER -> mapOf("routes" to switchRoutes)
                    NodeCategory.LOOP_ITERATOR -> mapOf(
                        "delimiter" to loopDelimiter,
                        "maxIterations" to (loopMaxIter.toIntOrNull()?.coerceIn(1, 50) ?: 20).toString(),
                        "itemTemplate" to loopItemTemplate
                    )
                    NodeCategory.MERGE_JOIN -> mapOf("separator" to mergeSep, "deduplicate" to mergeDedup.toString())
                    NodeCategory.DELAY_TIMER -> mapOf("delaySeconds" to (delaySeconds.toIntOrNull()?.coerceIn(1, 60) ?: 3).toString())
                    NodeCategory.NOTIFICATION -> mapOf("title" to notifyTitle.trim(), "bodyTemplate" to notifyBody)
                    NodeCategory.ERROR_HANDLER -> mapOf("fallbackOutput" to errorFallback)
                    NodeCategory.SUB_WORKFLOW -> mapOf("targetProjectId" to subTargetProject.trim())
                    NodeCategory.SCHEDULE_TRIGGER -> mapOf(
                        "intervalMinutes" to (scheduleMinutes.toLongOrNull()?.coerceAtLeast(15L) ?: 60L).toString(),
                        "enabled" to scheduleEnabled.toString(),
                        "payload" to payload
                    )
                    NodeCategory.KNOWLEDGE_RAG -> mapOf("query" to ragQuery.trim())
                    NodeCategory.INPUT -> mapOf("payload" to payload)
                    else -> mapOf("target" to target.trim())
                }
                val updated = base + mapOf("retryMaxAttempts" to retryMax)
                onSaveConfig(updated)
                onDismiss()
            }) {
                Text("Save Config")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
