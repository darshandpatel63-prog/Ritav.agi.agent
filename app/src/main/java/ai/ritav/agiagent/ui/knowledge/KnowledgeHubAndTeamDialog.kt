package ai.ritav.agiagent.ui.knowledge

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.DocumentIngestOutcome
import ai.ritav.agiagent.data.RagCitation
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.KnowledgeDocumentRecord
import ai.ritav.agiagent.domain.KnowledgeScope
import ai.ritav.agiagent.domain.MultiAgentRunTrace
import ai.ritav.agiagent.domain.MultiAgentTeamMode
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.RagEvaluationResult
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.launch

/**
 * Phase 5 Knowledge Hub & SAF Document RAG + Multi-Agent Team Orchestration + Evaluations Studio.
 */
@Composable
fun KnowledgeHubAndTeamDialog(
    projectName: String,
    activeAgents: List<AgentNode>,
    documents: List<KnowledgeDocumentRecord>,
    traces: List<MultiAgentRunTrace>,
    evaluations: List<RagEvaluationResult>,
    onImportSafDocument: suspend (Uri, KnowledgeScope, String?) -> DocumentIngestOutcome,
    onIngestPastedDocument: suspend (title: String, fileName: String, content: String, scope: KnowledgeScope, agentId: String?) -> DocumentIngestOutcome,
    onDeleteDocument: (docId: String) -> Unit,
    onTestRagQuery: suspend (query: String) -> Pair<List<RagCitation>, RagEvaluationResult>,
    onRunMultiAgentMission: suspend (mode: MultiAgentTeamMode, goal: String, maxHandoffs: Int, onStep: (String) -> Unit) -> MultiAgentRunTrace,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val scope = rememberCoroutineScope()
    val specialists = remember(activeAgents) { activeAgents.filter { it.category == NodeCategory.AGENT } }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Docs & RAG, 1 = Multi-Agent Crew, 2 = Evals & Trace

    // Tab 0 state
    var selectedScope by remember { mutableStateOf(KnowledgeScope.PROJECT_SHARED) }
    var selectedAgentId by remember { mutableStateOf(specialists.firstOrNull()?.id) }
    var showPasteComposer by remember { mutableStateOf(false) }
    var pasteTitle by remember { mutableStateOf("") }
    var pasteContent by remember { mutableStateOf("") }
    var isIngesting by remember { mutableStateOf(false) }
    var ingestStatus by remember { mutableStateOf<String?>(null) }
    var ragQuery by remember { mutableStateOf("") }
    var ragCitations by remember { mutableStateOf<List<RagCitation>>(emptyList()) }
    var lastQuickEval by remember { mutableStateOf<RagEvaluationResult?>(null) }

    // Tab 1 state
    var selectedMode by remember { mutableStateOf(MultiAgentTeamMode.SUPERVISOR_DELEGATION) }
    var missionGoal by remember { mutableStateOf("") }
    var maxHandoffs by remember { mutableIntStateOf(3) }
    var isRunningTeam by remember { mutableStateOf(false) }
    var teamProgressLabel by remember { mutableStateOf("") }
    var activeTrace by remember(traces) { mutableStateOf(traces.firstOrNull()) }

    // Zero-permission Android Storage Access Framework document picker (Google Play compliant)
    val safDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isIngesting = true
            ingestStatus = "Parsing & chunking document locally..."
            scope.launch {
                val res = onImportSafDocument(uri, selectedScope, selectedAgentId)
                isIngesting = false
                ingestStatus = res.message
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.canvasDeep,
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoStories, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
                    Text("Knowledge Hub & Multi-Agent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "$projectName • ${documents.size} docs • ${traces.size} team traces • 100% local Room RAG",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabRow(selectedTabIndex = activeTab, containerColor = Color.Transparent) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Docs & RAG", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("knowledge_tab_docs")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Agent Crew", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("knowledge_tab_crew")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { Text("Evals (${evaluations.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("knowledge_tab_evals")
                    )
                }

                when (activeTab) {
                    0 -> KnowledgeDocsTab(
                        specialists = specialists,
                        documents = documents,
                        selectedScope = selectedScope,
                        onSelectScope = { selectedScope = it },
                        selectedAgentId = selectedAgentId,
                        onSelectAgentId = { selectedAgentId = it },
                        showPasteComposer = showPasteComposer,
                        onTogglePaste = { showPasteComposer = !showPasteComposer },
                        pasteTitle = pasteTitle,
                        onPasteTitleChange = { pasteTitle = it },
                        pasteContent = pasteContent,
                        onPasteContentChange = { pasteContent = it },
                        isIngesting = isIngesting,
                        ingestStatus = ingestStatus,
                        onPickSafFile = {
                            safDocPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/markdown",
                                    "text/csv",
                                    "application/json",
                                    "text/html",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onIngestPasted = {
                            if (pasteContent.isNotBlank()) {
                                isIngesting = true
                                scope.launch {
                                    val title = pasteTitle.trim().ifBlank { "Knowledge Note" }
                                    val fileName = "${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}.md"
                                    val res = onIngestPastedDocument(title, fileName, pasteContent, selectedScope, selectedAgentId)
                                    isIngesting = false
                                    ingestStatus = res.message
                                    if (res.success) {
                                        pasteTitle = ""
                                        pasteContent = ""
                                        showPasteComposer = false
                                    }
                                }
                            }
                        },
                        onDeleteDocument = onDeleteDocument,
                        ragQuery = ragQuery,
                        onRagQueryChange = { ragQuery = it },
                        ragCitations = ragCitations,
                        lastQuickEval = lastQuickEval,
                        onRunRagTest = {
                            if (ragQuery.isNotBlank()) {
                                scope.launch {
                                    val (cites, eval) = onTestRagQuery(ragQuery)
                                    ragCitations = cites
                                    lastQuickEval = eval
                                }
                            }
                        }
                    )

                    1 -> MultiAgentCrewTab(
                        specialists = specialists,
                        selectedMode = selectedMode,
                        onSelectMode = { selectedMode = it },
                        missionGoal = missionGoal,
                        onGoalChange = { missionGoal = it },
                        maxHandoffs = maxHandoffs,
                        onMaxHandoffsChange = { maxHandoffs = it },
                        isRunning = isRunningTeam,
                        progressLabel = teamProgressLabel,
                        activeTrace = activeTrace,
                        onLaunchMission = {
                            if (missionGoal.isNotBlank() && !isRunningTeam) {
                                isRunningTeam = true
                                teamProgressLabel = "Initializing bounded ${selectedMode.displayName}..."
                                scope.launch {
                                    val trace = onRunMultiAgentMission(selectedMode, missionGoal.trim(), maxHandoffs) { label ->
                                        teamProgressLabel = label
                                    }
                                    activeTrace = trace
                                    isRunningTeam = false
                                    teamProgressLabel = ""
                                }
                            }
                        }
                    )

                    2 -> EvalsAndTracesTab(
                        evaluations = evaluations,
                        traces = traces
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("knowledge_dialog_close")) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun KnowledgeDocsTab(
    specialists: List<AgentNode>,
    documents: List<KnowledgeDocumentRecord>,
    selectedScope: KnowledgeScope,
    onSelectScope: (KnowledgeScope) -> Unit,
    selectedAgentId: String?,
    onSelectAgentId: (String) -> Unit,
    showPasteComposer: Boolean,
    onTogglePaste: () -> Unit,
    pasteTitle: String,
    onPasteTitleChange: (String) -> Unit,
    pasteContent: String,
    onPasteContentChange: (String) -> Unit,
    isIngesting: Boolean,
    ingestStatus: String?,
    onPickSafFile: () -> Unit,
    onIngestPasted: () -> Unit,
    onDeleteDocument: (String) -> Unit,
    ragQuery: String,
    onRagQueryChange: (String) -> Unit,
    ragCitations: List<RagCitation>,
    lastQuickEval: RagEvaluationResult?,
    onRunRagTest: () -> Unit
) {
    val glass = LocalRitavGlass.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KnowledgeScope.entries.forEach { sc ->
                    FilterChip(
                        selected = selectedScope == sc,
                        onClick = { onSelectScope(sc) },
                        label = { Text(sc.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (selectedScope == KnowledgeScope.AGENT_PRIVATE && specialists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    specialists.forEach { ag ->
                        FilterChip(
                            selected = selectedAgentId == ag.id,
                            onClick = { onSelectAgentId(ag.id) },
                            label = { Text(ag.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPickSafFile,
                    enabled = !isIngesting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("knowledge_pick_saf_file"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF06101B))
                ) {
                    if (isIngesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF06101B))
                    } else {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Import PDF/MD/TXT", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onTogglePaste,
                    modifier = Modifier.testTag("knowledge_toggle_paste")
                ) {
                    Text(if (showPasteComposer) "Hide Note" else "+ Paste Doc")
                }
            }
        }

        if (!ingestStatus.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VerifiedMint.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ingestStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedMint,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }

        if (showPasteComposer) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = pasteTitle,
                            onValueChange = onPasteTitleChange,
                            label = { Text("Document Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pasteContent,
                            onValueChange = onPasteContentChange,
                            label = { Text("Paste Markdown, CSV, JSON, HTML or Reference Notes") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = onIngestPasted,
                            enabled = pasteContent.isNotBlank() && !isIngesting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("knowledge_save_pasted_doc")
                        ) {
                            Text("Chunk & Index Locally into Room Vector DB")
                        }
                    }
                }
            }
        }

        // Live RAG Citation Search & Evaluation Test Bar
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glass.glassTop,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Verifiable RAG Citation Search & Eval", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricCyan)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = ragQuery,
                            onValueChange = onRagQueryChange,
                            placeholder = { Text("Ask against indexed project docs...") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("knowledge_rag_query_input")
                        )
                        Button(
                            onClick = onRunRagTest,
                            enabled = ragQuery.isNotBlank(),
                            modifier = Modifier.testTag("knowledge_rag_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search RAG", modifier = Modifier.size(16.dp))
                        }
                    }
                    lastQuickEval?.let { ev ->
                        Text(
                            text = "Eval: Grounded ${ev.groundednessPct}% • Top ${ev.topScorePct}% • ${ev.retrievedChunks} chunk(s) • ${String.format("%.1f", ev.latencyMs)}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ev.groundednessPct >= 60) VerifiedMint else SolarAmber
                        )
                    }
                    ragCitations.forEach { cite ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.canvasDeep.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, glass.dockBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "[${cite.index}] ${cite.sourceTitle} • ${cite.scorePct}% • ${cite.trustZone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = VerifiedMint
                                )
                                Text(
                                    text = cite.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (documents.isEmpty()) {
            item {
                Text(
                    text = "No documents indexed yet. Use 'Import PDF/MD/TXT' (zero-permission Android SAF picker) or '+ Paste Doc' to build your project Knowledge Base.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(documents, key = { it.id }) { doc ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${doc.fileName} • ${doc.chunkCount} chunks • ${doc.scope.label} • #${doc.sha256Short}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (doc.quarantinedChunkCount > 0) {
                                Text(
                                    text = "${doc.quarantinedChunkCount} chunk(s) quarantined by injection defense",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarAmber
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteDocument(doc.id) },
                            modifier = Modifier.testTag("delete_doc_${doc.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Document", tint = BiolumCoral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiAgentCrewTab(
    specialists: List<AgentNode>,
    selectedMode: MultiAgentTeamMode,
    onSelectMode: (MultiAgentTeamMode) -> Unit,
    missionGoal: String,
    onGoalChange: (String) -> Unit,
    maxHandoffs: Int,
    onMaxHandoffsChange: (Int) -> Unit,
    isRunning: Boolean,
    progressLabel: String,
    activeTrace: MultiAgentRunTrace?,
    onLaunchMission: () -> Unit
) {
    val glass = LocalRitavGlass.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Bounded Team Coordination (${specialists.size} project specialist agents)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = ElectricCyan
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MultiAgentTeamMode.entries.forEach { m ->
                FilterChip(
                    selected = selectedMode == m,
                    onClick = { onSelectMode(m) },
                    label = { Text(m.displayName, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("team_mode_${m.name.lowercase()}")
                )
            }
        }

        Text(
            text = selectedMode.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Max Bounded Handoffs:", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 3, 4, 5).forEach { n ->
                    FilterChip(
                        selected = maxHandoffs == n,
                        onClick = { onMaxHandoffsChange(n) },
                        label = { Text("$n") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = missionGoal,
            onValueChange = onGoalChange,
            label = { Text("Team Mission Objective") },
            placeholder = { Text("e.g., Audit architecture docs and propose a release checklist with citations") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("multi_agent_goal_input")
        )

        Button(
            onClick = onLaunchMission,
            enabled = missionGoal.isNotBlank() && specialists.isNotEmpty() && !isRunning,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("run_multi_agent_mission_button"),
            colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color(0xFF06101B))
        ) {
            if (isRunning) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF06101B))
            } else {
                Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(if (isRunning) "Running Team..." else "Launch Bounded Team Run")
        }

        if (isRunning && progressLabel.isNotBlank()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ElectricCyan)
            Text(progressLabel, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
        }

        if (activeTrace != null) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Latest Trace: ${activeTrace.mode.displayName}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = VerifiedMint
                )
                Text(
                    text = "${activeTrace.steps.size} steps • Execution ${activeTrace.executionSuccessPct}% • Grounded ${activeTrace.groundednessScorePct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            activeTrace.steps.forEach { step ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, if (step.blockedOrQuarantined) BiolumCoral.copy(alpha = 0.5f) else glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Step ${step.stepIndex}: ${step.fromAgentName} → ${step.toAgentName} (${step.roleLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan
                        )
                        Text(
                            text = "${step.provenance} • ${step.latencyMs}ms • ~${step.tokensUsed} tok",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = step.outputPreview,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (activeTrace.citations.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VerifiedMint.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Verifiable Citations Used:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = VerifiedMint)
                        activeTrace.citations.forEach { c ->
                            Text("• $c", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvalsAndTracesTab(
    evaluations: List<RagEvaluationResult>,
    traces: List<MultiAgentRunTrace>
) {
    val glass = LocalRitavGlass.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        item {
            val avgGrounded = if (evaluations.isEmpty()) 0 else evaluations.map { it.groundednessPct }.average().toInt()
            val safePassPct = if (evaluations.isEmpty()) 100 else (evaluations.count { it.firewallPassed && it.injectionSafe } * 100 / evaluations.size)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glass.glassTop,
                border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Analytics, contentDescription = null, tint = VerifiedMint, modifier = Modifier.size(18.dp))
                            Text("RAG & Crew Quality Telemetry", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "${evaluations.size} RAG evals • ${traces.size} multi-agent traces",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Grounded: $avgGrounded%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricCyan)
                        Text("Safety Pass: $safePassPct%", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                    }
                }
            }
        }

        if (evaluations.isEmpty() && traces.isEmpty()) {
            item {
                Text(
                    text = "Run a RAG search on the 'Docs & RAG' tab or launch a bounded team mission on 'Agent Crew' to record live evaluations and handoff traces.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        items(evaluations, key = { it.id }) { ev ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = glass.glassTop,
                border = BorderStroke(1.dp, glass.dockBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ev.query, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = if (ev.firewallPassed && ev.injectionSafe) Icons.Default.Verified else Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (ev.firewallPassed && ev.injectionSafe) VerifiedMint else SolarAmber,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "Grounded ${ev.groundednessPct}% • Top ${ev.topScorePct}% • ${ev.citationCount} cites • ${String.format("%.1f", ev.latencyMs)}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(ev.summaryNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (traces.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Multi-Agent Trace History", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SolarAmber)
            }
            items(traces, key = { it.id }) { tr ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${tr.mode.displayName} • ${tr.steps.size} handoffs • ${tr.status}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = VerifiedMint
                        )
                        Text(tr.goal, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (tr.evaluationSummary.isNotBlank()) {
                            Text(tr.evaluationSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "Execution ${tr.executionSuccessPct}% (${tr.successfulSteps}/${tr.steps.size}) • Grounded ${tr.groundednessScorePct}% • ~${tr.totalTokens} tokens • ${tr.citations.size} citations",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
