package ai.ritav.agiagent.ui.coding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.domain.BrowserActionType
import ai.ritav.agiagent.domain.BrowserDomActionRecord
import ai.ritav.agiagent.domain.CodingDiffProposal
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.GitSandboxCommit
import ai.ritav.agiagent.domain.ProjectArtifactFile
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.SandboxCommandAuditLog
import ai.ritav.agiagent.domain.SandboxExecutionMode
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.launch

@Composable
fun ComputerUseAndCodingStudioDialog(
    projectName: String,
    isLocalOnlyProject: Boolean,
    artifacts: List<ProjectArtifactFile>,
    pairedHosts: List<RemoteDeviceBridgeConfig>,
    websiteConnectors: List<ConnectorEntry>,
    availableAgents: List<AgentNode>,
    browserLogs: List<BrowserDomActionRecord>,
    sandboxLogs: List<SandboxCommandAuditLog>,
    diffProposals: List<CodingDiffProposal>,
    gitCommits: List<GitSandboxCommit>,
    initialTab: Int = 0,
    onRunBrowserAction: suspend (
        url: String,
        actionType: BrowserActionType,
        selector: String,
        inputValue: String,
        approved: Boolean,
        hostId: String?,
        websiteConnectorId: String?,
        agentId: String?
    ) -> BrowserDomActionRecord,
    onRunSandboxCommand: suspend (
        command: String,
        mode: SandboxExecutionMode,
        approved: Boolean,
        hostId: String?
    ) -> SandboxCommandAuditLog,
    onProposeDiff: (relativePath: String, summary: String, proposedContent: String) -> CodingDiffProposal,
    onResolveDiffProposal: (proposalId: String, approve: Boolean) -> Unit,
    onCreateGitCommit: (branch: String, message: String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    // Tab 0: Browser DOM State
    var selectedWebsiteConnectorId by remember(websiteConnectors) {
        mutableStateOf(websiteConnectors.firstOrNull { it.status == ConnectorStatus.CONNECTED }?.id)
    }
    var selectedWebsiteAgentId by remember(selectedWebsiteConnectorId) { mutableStateOf<String?>(null) }
    var browserUrl by remember(websiteConnectors) {
        mutableStateOf(websiteConnectors.firstOrNull { it.status == ConnectorStatus.CONNECTED }?.originOrPackage ?: "https://example.com")
    }
    var selectedAction by remember { mutableStateOf(BrowserActionType.NAVIGATE_INSPECT) }
    var cssSelector by remember { mutableStateOf("") }
    var inputValue by remember { mutableStateOf("") }
    // Sensitive fill values live only in this dialog's memory until the matching approval is used.
    // They are never copied into persisted BrowserDomActionRecord previews.
    var pendingFillValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isRunningBrowser by remember { mutableStateOf(false) }
    var selectedHostId by remember(pairedHosts) {
        mutableStateOf(pairedHosts.firstOrNull { !it.revoked }?.id)
    }

    // Tab 1: Sandbox & Git State
    var sandboxMode by remember { mutableStateOf(SandboxExecutionMode.LOCAL_WORKSPACE_SANDBOX) }
    var commandText by remember { mutableStateOf("ls") }
    var isRunningCmd by remember { mutableStateOf(false) }
    var gitBranch by remember { mutableStateOf("main") }
    var gitCommitMessage by remember { mutableStateOf("") }

    // Tab 2: Diff & Gates State
    val firstArtifact = artifacts.firstOrNull()
    var diffPath by remember(firstArtifact?.id) {
        mutableStateOf(firstArtifact?.relativePath ?: "src/AppConfig.kt")
    }
    var diffSummary by remember { mutableStateOf("Refactor workspace logic & verify safety") }
    var diffProposedCode by remember(firstArtifact?.id) {
        mutableStateOf(
            firstArtifact?.content ?: """
                package workspace

                data class AppConfig(
                    val version: String = "1.0.0",
                    val sandboxEnabled: Boolean = true
                )
            """.trimIndent()
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("computer_use_coding_studio_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = glass.canvasDeep,
            border = BorderStroke(1.dp, glass.dockBorder),
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Browser and Coding Sandbox",
                            tint = glass.neonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Browser & Coding Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$projectName • ${if (isLocalOnlyProject) "LOCAL-ONLY Mode" else "Verified Guard Active"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLocalOnlyProject) VerifiedMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_coding_studio_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Studio")
                    }
                }

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = glass.glassTop,
                    contentColor = glass.neonCyan
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Browser DOM", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.Language, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("coding_tab_browser")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Sandbox & Git", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("coding_tab_sandbox")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = {
                            val pendingCount = diffProposals.count { it.status == "PENDING_REVIEW" }
                            Text(
                                if (pendingCount > 0) "Diff ($pendingCount)" else "Diff & Gates",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        icon = { Icon(Icons.Default.Difference, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("coding_tab_diff")
                    )
                }

                when (activeTab) {
                    0 -> BrowserDomTabContent(
                        isLocalOnlyProject = isLocalOnlyProject,
                        websiteConnectors = websiteConnectors.filter { it.status == ConnectorStatus.CONNECTED },
                        selectedWebsiteConnectorId = selectedWebsiteConnectorId,
                        onSelectWebsiteConnector = { id ->
                            selectedWebsiteConnectorId = id
                            selectedWebsiteAgentId = null
                            websiteConnectors.firstOrNull { it.id == id }?.let { browserUrl = it.originOrPackage }
                        },
                        availableAgents = availableAgents,
                        selectedWebsiteAgentId = selectedWebsiteAgentId,
                        onSelectWebsiteAgent = { selectedWebsiteAgentId = it },
                        browserUrl = browserUrl,
                        onUrlChange = { browserUrl = it },
                        selectedAction = selectedAction,
                        onSelectAction = { selectedAction = it },
                        cssSelector = cssSelector,
                        onSelectorChange = { cssSelector = it },
                        inputValue = inputValue,
                        onInputValueChange = { inputValue = it },
                        pairedHosts = pairedHosts.filterNot { it.revoked },
                        selectedHostId = selectedHostId,
                        onSelectHost = { selectedHostId = it },
                        isRunning = isRunningBrowser,
                        browserLogs = browserLogs,
                        onExecute = { approved, recOverride ->
                            scope.launch {
                                isRunningBrowser = true
                                try {
                                    if (recOverride != null) {
                                        val pendingValue = pendingFillValues[recOverride.id]
                                        if (recOverride.actionType == BrowserActionType.FILL_INPUT && pendingValue != inputValue) {
                                            // The value changed or was lost after process recreation. Re-issue
                                            // a fresh request instead of silently approving stale/empty data.
                                            pendingFillValues = pendingFillValues - recOverride.id
                                            val refreshed = onRunBrowserAction(
                                                recOverride.url,
                                                recOverride.actionType,
                                                recOverride.selector,
                                                inputValue,
                                                false,
                                                selectedHostId,
                                                recOverride.websiteConnectorId,
                                                recOverride.websiteAgentId
                                            )
                                            if (refreshed.status == "PENDING_APPROVAL") {
                                                pendingFillValues = pendingFillValues + (refreshed.id to inputValue)
                                            }
                                        } else {
                                            val dispatched = onRunBrowserAction(
                                                recOverride.url,
                                                recOverride.actionType,
                                                recOverride.selector,
                                                if (recOverride.actionType == BrowserActionType.FILL_INPUT) pendingValue.orEmpty() else "",
                                                true,
                                                selectedHostId,
                                                recOverride.websiteConnectorId,
                                                recOverride.websiteAgentId
                                            )
                                            pendingFillValues = pendingFillValues - recOverride.id - dispatched.id
                                        }
                                    } else {
                                        val requestedValue = if (selectedAction == BrowserActionType.FILL_INPUT) inputValue else ""
                                        val requested = onRunBrowserAction(
                                            browserUrl,
                                            selectedAction,
                                            cssSelector,
                                            requestedValue,
                                            approved,
                                            selectedHostId,
                                            selectedWebsiteConnectorId,
                                            selectedWebsiteAgentId
                                        )
                                        if (requested.status == "PENDING_APPROVAL" && selectedAction == BrowserActionType.FILL_INPUT) {
                                            pendingFillValues = pendingFillValues + (requested.id to requestedValue)
                                        }
                                    }
                                } finally {
                                    isRunningBrowser = false
                                }
                            }
                        }
                    )

                    1 -> SandboxAndGitTabContent(
                        mode = sandboxMode,
                        onModeChange = { sandboxMode = it },
                        commandText = commandText,
                        onCommandChange = { commandText = it },
                        pairedHosts = pairedHosts.filterNot { it.revoked },
                        selectedHostId = selectedHostId,
                        onSelectHost = { selectedHostId = it },
                        isRunning = isRunningCmd,
                        sandboxLogs = sandboxLogs,
                        gitBranch = gitBranch,
                        onGitBranchChange = { gitBranch = it },
                        gitCommitMessage = gitCommitMessage,
                        onGitCommitMessageChange = { gitCommitMessage = it },
                        gitCommits = gitCommits,
                        onRunCommand = { cmd, approved ->
                            scope.launch {
                                isRunningCmd = true
                                try {
                                    onRunSandboxCommand(cmd, sandboxMode, approved, selectedHostId)
                                } finally {
                                    isRunningCmd = false
                                }
                            }
                        },
                        onCommit = {
                            onCreateGitCommit(gitBranch, gitCommitMessage)
                            gitCommitMessage = ""
                        }
                    )

                    else -> DiffReviewAndGatesTabContent(
                        artifacts = artifacts,
                        diffPath = diffPath,
                        onPathChange = { diffPath = it },
                        diffSummary = diffSummary,
                        onSummaryChange = { diffSummary = it },
                        diffProposedCode = diffProposedCode,
                        onProposedCodeChange = { diffProposedCode = it },
                        diffProposals = diffProposals,
                        onSelectArtifact = { art ->
                            diffPath = art.relativePath
                            diffProposedCode = art.content
                            diffSummary = "Update ${art.relativePath}"
                        },
                        onGenerateProposal = {
                            onProposeDiff(diffPath, diffSummary, diffProposedCode)
                        },
                        onResolveProposal = onResolveDiffProposal
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserDomTabContent(
    isLocalOnlyProject: Boolean,
    websiteConnectors: List<ConnectorEntry>,
    selectedWebsiteConnectorId: String?,
    onSelectWebsiteConnector: (String) -> Unit,
    availableAgents: List<AgentNode>,
    selectedWebsiteAgentId: String?,
    onSelectWebsiteAgent: (String?) -> Unit,
    browserUrl: String,
    onUrlChange: (String) -> Unit,
    selectedAction: BrowserActionType,
    onSelectAction: (BrowserActionType) -> Unit,
    cssSelector: String,
    onSelectorChange: (String) -> Unit,
    inputValue: String,
    onInputValueChange: (String) -> Unit,
    pairedHosts: List<RemoteDeviceBridgeConfig>,
    selectedHostId: String?,
    onSelectHost: (String) -> Unit,
    isRunning: Boolean,
    browserLogs: List<BrowserDomActionRecord>,
    onExecute: (approved: Boolean, recOverride: BrowserDomActionRecord?) -> Unit
) {
    val glass = LocalRitavGlass.current

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("browser_dom_tab_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = glass.glassTop,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, glass.dockBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GppGood, null, tint = glass.neonCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Website HTML Inspection (Limited Browser Engine)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (isLocalOnlyProject) {
                            "LOCAL-ONLY privacy mode is ON — outbound web inspection is safely blocked until switched to hybrid project mode."
                        } else {
                            "Read-only actions inspect fetched HTTPS HTML; JavaScript-rendered pages are not fully supported. Click / Fill / Submit are policy-gated and require explicit approval; desktop browser execution is not available yet."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Connected website permission (exact origin)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (websiteConnectors.isEmpty()) {
                        Text(
                            text = "No connected website origins are available. Add and authorize a Website connector in the Connectors screen before browser inspection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SolarAmber
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            websiteConnectors.forEach { connector ->
                                FilterChip(
                                    selected = selectedWebsiteConnectorId == connector.id,
                                    onClick = { onSelectWebsiteConnector(connector.id) },
                                    label = { Text(connector.name, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("website_connector_${connector.id}")
                                )
                            }
                        }
                    }

                    val selectedConnector = websiteConnectors.firstOrNull { it.id == selectedWebsiteConnectorId }
                    val assignedAgents = availableAgents.filter { agent -> agent.id in (selectedConnector?.assignedAgentIds ?: emptyList()) }
                    Text("Execution identity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedWebsiteAgentId == null,
                            onClick = { onSelectWebsiteAgent(null) },
                            label = { Text("Owner / Manual", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("browser_agent_owner")
                        )
                        assignedAgents.forEach { agent ->
                            FilterChip(
                                selected = selectedWebsiteAgentId == agent.id,
                                onClick = { onSelectWebsiteAgent(agent.id) },
                                label = { Text(agent.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("browser_agent_${agent.id}")
                            )
                        }
                    }
                    if (selectedWebsiteAgentId != null && assignedAgents.none { it.id == selectedWebsiteAgentId }) {
                        Text("Selected agent is no longer assigned to this website. Choose Owner / Manual or an assigned agent.", color = SolarAmber, style = MaterialTheme.typography.bodySmall)
                    } else if (assignedAgents.isEmpty()) {
                        Text("No agents are assigned to this website. Actions run only under the owner/manual identity.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Agent actions are checked against both website grants and the agent's own capabilities.", style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedTextField(
                        value = browserUrl,
                        onValueChange = onUrlChange,
                        label = { Text("Target URL (must match selected HTTPS origin)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("browser_url_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BrowserActionType.entries.forEach { act ->
                            FilterChip(
                                selected = selectedAction == act,
                                onClick = { onSelectAction(act) },
                                label = {
                                    Text(
                                        if (act.isMutating) "${act.label} (Gate)" else act.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("browser_action_${act.name.lowercase()}")
                            )
                        }
                    }

                    if (selectedAction.isMutating) {
                        OutlinedTextField(
                            value = cssSelector,
                            onValueChange = onSelectorChange,
                            label = { Text("CSS / ARIA Selector (e.g. button#submit)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("browser_selector_input")
                        )
                        if (selectedAction == BrowserActionType.FILL_INPUT) {
                            OutlinedTextField(
                                value = inputValue,
                                onValueChange = onInputValueChange,
                                label = { Text("Input Value (Sensitive-Info Guard active)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("browser_value_input")
                            )
                        }
                        if (pairedHosts.isNotEmpty()) {
                            Text(
                                text = "Execution Host (Browser Control):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pairedHosts.forEach { host ->
                                    FilterChip(
                                        selected = selectedHostId == host.id,
                                        onClick = { onSelectHost(host.id) },
                                        label = { Text("${host.name} (${host.platform.label})", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "No paired desktop host yet — approved mutating actions will honestly report WAITING_OFFLINE until a host is paired.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarAmber
                            )
                        }
                    }

                    Button(
                        onClick = { onExecute(false, null) },
                        enabled = !isRunning && browserUrl.isNotBlank() && selectedWebsiteConnectorId != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("run_browser_action_btn")
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Inspecting DOM...")
                        } else {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (selectedAction.isMutating) "Request Approval for ${selectedAction.label}"
                                else "Run ${selectedAction.label}"
                            )
                        }
                    }
                }
            }
        }

        if (browserLogs.isEmpty()) {
            item {
                Text(
                    text = "No browser DOM actions recorded for this project yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(browserLogs, key = { it.id }) { rec ->
                val accent = when (rec.status) {
                    "EXECUTED" -> VerifiedMint
                    "PENDING_APPROVAL" -> SolarAmber
                    "WAITING_OFFLINE" -> ElectricCyan
                    else -> BiolumCoral
                }
                Surface(
                    color = glass.glassTop,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${rec.actionType.label} • ${rec.status}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = "${rec.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = rec.url + if (rec.selector.isNotBlank()) "  [${rec.selector}]" else "",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = rec.extractedDomSummary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (rec.extractedElements.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glass.canvasDeep.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                rec.extractedElements.take(8).forEach { elem ->
                                    Text(
                                        text = elem,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = ElectricCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (rec.status == "PENDING_APPROVAL") {
                            Button(
                                onClick = { onExecute(true, rec) },
                                colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = Color.Black),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("approve_browser_${rec.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Approve & Dispatch Action")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SandboxAndGitTabContent(
    mode: SandboxExecutionMode,
    onModeChange: (SandboxExecutionMode) -> Unit,
    commandText: String,
    onCommandChange: (String) -> Unit,
    pairedHosts: List<RemoteDeviceBridgeConfig>,
    selectedHostId: String?,
    onSelectHost: (String) -> Unit,
    isRunning: Boolean,
    sandboxLogs: List<SandboxCommandAuditLog>,
    gitBranch: String,
    onGitBranchChange: (String) -> Unit,
    gitCommitMessage: String,
    onGitCommitMessageChange: (String) -> Unit,
    gitCommits: List<GitSandboxCommit>,
    onRunCommand: (command: String, approved: Boolean) -> Unit,
    onCommit: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val presets = listOf("ls", "test", "git status", "git log", "help")

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("sandbox_git_tab_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = glass.glassTop,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, glass.dockBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SandboxExecutionMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { onModeChange(m) },
                                label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("sandbox_mode_${m.name.lowercase()}")
                            )
                        }
                    }

                    if (mode == SandboxExecutionMode.PAIRED_HOST_TERMINAL) {
                        if (pairedHosts.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pairedHosts.forEach { host ->
                                    FilterChip(
                                        selected = selectedHostId == host.id,
                                        onClick = { onSelectHost(host.id) },
                                        label = { Text("${host.name} (${host.platform.label})", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Pair a desktop host in Phase 6 to dispatch remote terminal commands; destructive shell commands are always blocked.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarAmber
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { preset ->
                            OutlinedButton(
                                onClick = {
                                    onCommandChange(preset)
                                    onRunCommand(preset, false)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("sandbox_preset_${preset.replace(' ', '_')}")
                            ) {
                                Text(preset, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = commandText,
                            onValueChange = onCommandChange,
                            label = { Text("Sandboxed Command") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("sandbox_command_input")
                        )
                        Button(
                            onClick = { onRunCommand(commandText, false) },
                            enabled = !isRunning && commandText.isNotBlank(),
                            modifier = Modifier.heightIn(min = 52.dp).testTag("run_sandbox_command_btn")
                        ) {
                            Text("Run")
                        }
                    }
                }
            }
        }

        // Latest Console Output
        sandboxLogs.firstOrNull()?.let { latest ->
            item {
                val badgeColor = when (latest.status) {
                    "EXECUTED" -> if (latest.exitCode == 0) VerifiedMint else SolarAmber
                    "PENDING_APPROVAL" -> SolarAmber
                    "WAITING_OFFLINE" -> ElectricCyan
                    else -> BiolumCoral
                }
                Surface(
                    color = Color(0xFF0A101D),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$ ${latest.command}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${latest.status} (exit ${latest.exitCode})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                        Text(
                            text = latest.stdoutPreview.ifBlank { "(no output)" },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE2E8F0)
                        )
                        if (latest.status == "PENDING_APPROVAL") {
                            Button(
                                onClick = { onRunCommand(latest.command, true) },
                                colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = Color.Black),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("approve_sandbox_cmd_btn")
                            ) {
                                Text("Approve & Execute on Paired Host")
                            }
                        }
                    }
                }
            }
        }

        // Local Git Repository Snapshot Box
        item {
            Surface(
                color = glass.glassTop,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Commit, null, tint = VerifiedMint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Local Git Snapshot Commits (${gitCommits.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = gitBranch,
                            onValueChange = onGitBranchChange,
                            label = { Text("Branch") },
                            singleLine = true,
                            modifier = Modifier.weight(0.36f).testTag("git_branch_input")
                        )
                        OutlinedTextField(
                            value = gitCommitMessage,
                            onValueChange = onGitCommitMessageChange,
                            label = { Text("Commit message") },
                            singleLine = true,
                            modifier = Modifier.weight(0.64f).testTag("git_message_input")
                        )
                    }
                    Button(
                        onClick = onCommit,
                        enabled = gitCommitMessage.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("git_commit_snapshot_btn")
                    ) {
                        Icon(Icons.Default.Commit, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Commit SHA-256 Workspace Snapshot")
                    }
                    if (gitCommits.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            gitCommits.take(5).forEach { c ->
                                Text(
                                    text = "${c.shortHash} (${c.branch}) • ${c.message} [${c.changedFiles.size} files]",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = VerifiedMint
                                )
                            }
                        }
                    }
                }
            }
        }

        // Command Audit Trail
        if (sandboxLogs.size > 1) {
            item {
                Text(
                    text = "Command Audit Trail (${sandboxLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(sandboxLogs.drop(1).take(12), key = { it.id }) { log ->
                Surface(
                    color = glass.glassTop,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, glass.dockBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$ ${log.command}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${log.mode.label} • ${log.stdoutPreview.lines().firstOrNull().orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = log.status,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (log.status == "EXECUTED") VerifiedMint else BiolumCoral
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffReviewAndGatesTabContent(
    artifacts: List<ProjectArtifactFile>,
    diffPath: String,
    onPathChange: (String) -> Unit,
    diffSummary: String,
    onSummaryChange: (String) -> Unit,
    diffProposedCode: String,
    onProposedCodeChange: (String) -> Unit,
    diffProposals: List<CodingDiffProposal>,
    onSelectArtifact: (ProjectArtifactFile) -> Unit,
    onGenerateProposal: () -> Unit,
    onResolveProposal: (proposalId: String, approve: Boolean) -> Unit
) {
    val glass = LocalRitavGlass.current

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("diff_gates_tab_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = glass.glassTop,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, glass.dockBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, null, tint = glass.neonCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Propose Sandboxed Code Change & Run Static Checks",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (artifacts.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            artifacts.take(8).forEach { art ->
                                FilterChip(
                                    selected = diffPath.equals(art.relativePath, ignoreCase = true),
                                    onClick = { onSelectArtifact(art) },
                                    label = { Text(art.relativePath, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = diffPath,
                        onValueChange = onPathChange,
                        label = { Text("Relative File Path (e.g. src/AppConfig.kt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("diff_path_input")
                    )

                    OutlinedTextField(
                        value = diffSummary,
                        onValueChange = onSummaryChange,
                        label = { Text("Change Summary") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("diff_summary_input")
                    )

                    OutlinedTextField(
                        value = diffProposedCode,
                        onValueChange = onProposedCodeChange,
                        label = { Text("Proposed File Content") },
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().testTag("diff_code_input")
                    )

                    Button(
                        onClick = onGenerateProposal,
                        enabled = diffPath.isNotBlank() && diffProposedCode.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("generate_diff_proposal_btn")
                    ) {
                        Icon(Icons.Default.Difference, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Unified Diff & Run Static Checks")
                    }
                }
            }
        }

        if (diffProposals.isEmpty()) {
            item {
                Text(
                    text = "No diff proposals yet. Edit a workspace artifact above to inspect unified diffs and approval gates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(diffProposals, key = { it.id }) { prop ->
                val riskColor = when (prop.riskLevel) {
                    "HIGH" -> BiolumCoral
                    "MEDIUM" -> SolarAmber
                    else -> VerifiedMint
                }
                Surface(
                    color = glass.glassTop,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, riskColor.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prop.relativePath,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${prop.summary} • +${prop.linesAdded} / -${prop.linesRemoved}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${prop.riskLevel} RISK",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = riskColor
                            )
                        }

                        // Static Check Status Row
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (prop.testsPassed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (prop.testsPassed) VerifiedMint else BiolumCoral,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = prop.testReportSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (prop.testsPassed) VerifiedMint else BiolumCoral
                            )
                        }

                        // Color-Coded Unified Diff Viewer
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A101D), RoundedCornerShape(10.dp))
                                .padding(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                prop.unifiedDiff.lines().take(28).forEach { line ->
                                    val lineColor = when {
                                        line.startsWith("+++") || line.startsWith("---") -> ElectricCyan
                                        line.startsWith("+") -> VerifiedMint
                                        line.startsWith("-") -> BiolumCoral
                                        else -> Color(0xFFCBD5E1)
                                    }
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = lineColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (prop.status == "PENDING_REVIEW") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onResolveProposal(prop.id, false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("reject_diff_${prop.id}")
                                ) {
                                    Text("Reject")
                                }
                                Button(
                                    onClick = { onResolveProposal(prop.id, true) },
                                    enabled = prop.testsPassed,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (prop.testsPassed) VerifiedMint else BiolumCoral,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .heightIn(min = 48.dp)
                                        .testTag("approve_diff_${prop.id}")
                                ) {
                                    Icon(
                                        imageVector = if (prop.testsPassed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (prop.testsPassed) "Approve & Apply" else "Fix Check Errors")
                                }
                            }
                        } else {
                            Text(
                                text = "Status: ${prop.status.replace('_', ' ')}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (prop.status == "APPROVED_APPLIED") VerifiedMint else BiolumCoral
                            )
                        }
                    }
                }
            }
        }
    }
}
