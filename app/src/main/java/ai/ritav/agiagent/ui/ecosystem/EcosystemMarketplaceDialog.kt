package ai.ritav.agiagent.ui.ecosystem

import android.speech.tts.TextToSpeech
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.data.EcosystemMarketplaceEngine
import ai.ritav.agiagent.data.McpToolDefinition
import ai.ritav.agiagent.data.ProtocolTaskResult
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.EvaluationBenchmarkRecord
import ai.ritav.agiagent.domain.PluginPermissionScope
import ai.ritav.agiagent.domain.ProtocolInteropEndpoint
import ai.ritav.agiagent.domain.SignedPluginManifest
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun EcosystemMarketplaceDialog(
    projectId: String,
    projectName: String,
    activeAgents: List<AgentNode>,
    installedPlugins: List<SignedPluginManifest>,
    protocolEndpoints: List<ProtocolInteropEndpoint>,
    evaluationBenchmarks: List<EvaluationBenchmarkRecord>,
    onInstallOrUpgradePlugin: (
        plugin: SignedPluginManifest,
        approvedPermissions: List<PluginPermissionScope>,
        upgrade: Boolean
    ) -> Unit,
    onRollbackPlugin: (pluginId: String) -> Unit,
    onUninstallPlugin: (pluginId: String) -> Unit,
    onSpawnPluginNode: (pluginId: String) -> Unit,
    onInstallTemplate: (templateId: String) -> Unit,
    onRegisterAndProbeEndpoint: suspend (name: String, protocolType: String, url: String) -> Unit,
    onDiscoverMcpTools: suspend (endpointId: String) -> Result<List<McpToolDefinition>>,
    onCallMcpTool: suspend (endpointId: String, toolName: String, argumentsJson: String, approved: Boolean) -> Result<ProtocolTaskResult>,
    onSendA2aTask: suspend (endpointId: String, taskText: String, approved: Boolean) -> Result<ProtocolTaskResult>,
    onRunEvaluationBenchmark: () -> EvaluationBenchmarkRecord,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }

    val catalog = remember { EcosystemMarketplaceEngine.builtInMarketplaceCatalog() }
    val mergedPlugins = remember(catalog, installedPlugins) {
        val installedById = installedPlugins.associateBy { it.id }
        catalog.map { cat -> installedById[cat.id] ?: cat } +
            installedPlugins.filter { inst -> catalog.none { it.id == inst.id } }
    }
    val templates = remember { EcosystemMarketplaceEngine.builtInTemplateGallery() }

    // Per-plugin permission review selections
    val selectedPermsByPlugin = remember { mutableStateMapOf<String, Set<PluginPermissionScope>>() }

    // Protocol interop state
    var epName by remember { mutableStateOf("") }
    var epProtocol by remember { mutableStateOf("A2A_CARD") }
    var epUrl by remember { mutableStateOf("https://") }
    var isProbingEp by remember { mutableStateOf(false) }
    var protocolBusy by remember { mutableStateOf(false) }
    var discoveredMcpEndpointId by remember { mutableStateOf("") }
    var discoveredMcpTools by remember { mutableStateOf<List<McpToolDefinition>>(emptyList()) }
    var selectedMcpToolName by remember { mutableStateOf("") }
    var mcpArgumentsJson by remember { mutableStateOf("{}") }
    var a2aTaskDraft by remember { mutableStateOf("") }
    var protocolActionStatus by remember { mutableStateOf<String?>(null) }

    // SDK/OpenAPI/CI preview switcher
    var devSnippetTab by remember { mutableIntStateOf(0) } // 0=A2A Card, 1=OpenAPI 3.1, 2=GitHub CI, 3=CLI/SDK
    var copiedSnippet by remember { mutableStateOf(false) }

    val a2aCardJson = remember(projectName, activeAgents) {
        EcosystemMarketplaceEngine.generateLocalA2aAgentCardJson(projectName, activeAgents)
    }
    val openApiJson = remember(projectName) {
        EcosystemMarketplaceEngine.generateRitavOpenApiSpecJson(projectName)
    }
    val ciYaml = remember(projectName) {
        EcosystemMarketplaceEngine.generateGitHubActionsCiYaml(projectName)
    }
    val cliSnippet = remember(projectId) {
        EcosystemMarketplaceEngine.generateCliAndSdkSnippet(projectId)
    }

    // Native On-Device Android TextToSpeech for zero-cloud Voice Briefings
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    val ttsEngine = remember(context) {
        var engineRef: TextToSpeech? = null
        engineRef = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engineRef?.language = Locale.US
                ttsReady = true
            }
        }
        engineRef
    }
    DisposableEffect(ttsEngine) {
        onDispose {
            runCatching {
                ttsEngine.stop()
                ttsEngine.shutdown()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.91f)
                .testTag("ecosystem_marketplace_dialog"),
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
                            imageVector = Icons.Default.Extension,
                            contentDescription = "Marketplace and Ecosystem",
                            tint = glass.neonAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Marketplace & Developer Ecosystem",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$projectName • Signed Plugins, Templates, A2A/MCP, CI & Voice Analytics",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_marketplace_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Marketplace")
                    }
                }

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = glass.glassTop,
                    contentColor = glass.neonAmber
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Plugins", maxLines = 1) },
                        icon = { Icon(Icons.Default.Extension, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("eco_tab_plugins")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Templates", maxLines = 1) },
                        icon = { Icon(Icons.Default.DashboardCustomize, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("eco_tab_templates")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { Text("A2A/CI", maxLines = 1) },
                        icon = { Icon(Icons.Default.Hub, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("eco_tab_protocols")
                    )
                    Tab(
                        selected = activeTab == 3,
                        onClick = { activeTab = 3 },
                        text = { Text("Analytics", maxLines = 1) },
                        icon = { Icon(Icons.Default.Analytics, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("eco_tab_analytics")
                    )
                }

                when (activeTab) {
                    // TAB 0: SIGNED DECLARATIVE PLUGINS (INSTALL / PERMISSION REVIEW / UPGRADE / ROLLBACK / REMOVE)
                    0 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("eco_plugins_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                text = "Cryptographically signed declarative custom nodes (SHA-256 + HMAC verified). Review permissions before installing, upgrade safely, or rollback anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(mergedPlugins, key = { it.id }) { plg ->
                            val approvedSet = selectedPermsByPlugin[plg.id]
                                ?: (if (plg.installed) plg.grantedPermissions else plg.requestedPermissions).toSet()
                            val verified = EcosystemMarketplaceEngine.verifyPluginIntegrity(plg)
                            val accent = if (plg.installed) VerifiedMint else ElectricCyan

                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = plg.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                if (verified) {
                                                    Icon(
                                                        Icons.Default.Verified,
                                                        contentDescription = "Signature Verified",
                                                        tint = VerifiedMint,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "v${plg.currentVersion} • ${plg.author} • SHA ${plg.manifestSha256.take(10)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = if (plg.installed) "INSTALLED" else plg.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }

                                    Text(plg.description, style = MaterialTheme.typography.bodySmall)

                                    Text(
                                        text = "Permission Review (${approvedSet.size}/${plg.requestedPermissions.size} granted):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SolarAmber
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        plg.requestedPermissions.forEach { perm ->
                                            val granted = perm in approvedSet
                                            FilterChip(
                                                selected = granted,
                                                onClick = {
                                                    val next = if (granted) approvedSet - perm else approvedSet + perm
                                                    selectedPermsByPlugin[plg.id] = next
                                                },
                                                label = { Text(perm.label, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }

                                    if (!plg.installed) {
                                        Button(
                                            onClick = { onInstallOrUpgradePlugin(plg, approvedSet.toList(), false) },
                                            enabled = verified,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("install_plugin_${plg.id}")
                                        ) {
                                            Text("Verify Signature & Install v${plg.currentVersion}")
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = { onSpawnPluginNode(plg.id) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text("Add Node", maxLines = 1)
                                            }
                                            if (!plg.availableUpgradeVersion.isNullOrBlank()) {
                                                OutlinedButton(
                                                    onClick = { onInstallOrUpgradePlugin(plg, approvedSet.toList(), true) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("upgrade_plugin_${plg.id}")
                                                ) {
                                                    Icon(Icons.Default.Upgrade, null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("v${plg.availableUpgradeVersion}", maxLines = 1)
                                                }
                                            } else if (plg.versionHistory.isNotEmpty()) {
                                                OutlinedButton(
                                                    onClick = { onRollbackPlugin(plg.id) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("rollback_plugin_${plg.id}")
                                                ) {
                                                    Icon(Icons.Default.Restore, null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Rollback", maxLines = 1)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { onUninstallPlugin(plg.id) },
                                                modifier = Modifier
                                                    .weight(0.9f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("remove_plugin_${plg.id}")
                                            ) {
                                                Text("Remove", color = BiolumCoral, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 1: WORKFLOW TEMPLATE GALLERY
                    1 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("eco_templates_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(templates, key = { it.id }) { tpl ->
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tpl.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${tpl.nodeSpecs.size} nodes • ${tpl.wireSpecs.size} wires",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan
                                        )
                                    }
                                    Text(tpl.summary, style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        tpl.tags.forEach { tag ->
                                            Surface(
                                                color = ElectricCyan.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onInstallTemplate(tpl.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("install_template_${tpl.id}")
                                    ) {
                                        Icon(Icons.Default.DashboardCustomize, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Install Template onto Blueprint Graph")
                                    }
                                }
                            }
                        }
                    }

                    // TAB 2: A2A / MCP PROTOCOLS, OPENAPI 3.1, GITHUB ACTIONS CI & CLI/SDK
                    2 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("eco_protocols_list"),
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
                                    Text(
                                        text = "Register & Probe A2A / MCP Peer Endpoint",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("A2A_CARD" to "A2A Agent Card", "MCP_SERVER" to "MCP Tool Server").forEach { (k, lbl) ->
                                            FilterChip(
                                                selected = epProtocol == k,
                                                onClick = { epProtocol = k },
                                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = epName,
                                        onValueChange = { epName = it },
                                        label = { Text("Peer Name (e.g. Research A2A Peer)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("protocol_name_input")
                                    )
                                    OutlinedTextField(
                                        value = epUrl,
                                        onValueChange = { epUrl = it },
                                        label = { Text("Endpoint URL (HTTPS or Local LAN)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("protocol_url_input")
                                    )
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                isProbingEp = true
                                                try {
                                                    onRegisterAndProbeEndpoint(epName, epProtocol, epUrl)
                                                    epName = ""
                                                } finally {
                                                    isProbingEp = false
                                                }
                                            }
                                        },
                                        enabled = !isProbingEp && epName.isNotBlank() && epUrl.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("probe_protocol_btn")
                                    ) {
                                        if (isProbingEp) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Text("Register & Probe Live Endpoint")
                                        }
                                    }
                                }
                            }
                        }

                        if (protocolEndpoints.isNotEmpty()) {
                            items(protocolEndpoints, key = { it.id }) { ep ->
                                val col = if (ep.verifiedStatus == "VERIFIED") VerifiedMint else SolarAmber
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, col.copy(alpha = 0.45f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${ep.name} [${ep.protocolType}]", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            Text(ep.verifiedStatus, style = MaterialTheme.typography.labelSmall, color = col, fontWeight = FontWeight.Bold)
                                        }
                                        Text(ep.endpointUrl, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                        if (ep.rpcEndpointUrl.isNotBlank()) {
                                            Text("Verified A2A task URL: ${ep.rpcEndpointUrl}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                        }
                                        Text(ep.lastDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                        if (ep.verifiedStatus == "VERIFIED" && ep.protocolType == "MCP_SERVER") {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        protocolBusy = true
                                                        protocolActionStatus = "Discovering tools from ${ep.name}…"
                                                        val result = onDiscoverMcpTools(ep.id)
                                                        result.onSuccess { tools ->
                                                            discoveredMcpEndpointId = ep.id
                                                            discoveredMcpTools = tools
                                                            selectedMcpToolName = tools.firstOrNull()?.name.orEmpty()
                                                            protocolActionStatus = "Discovered ${tools.size} tool(s). Review the tool and arguments before execution."
                                                        }.onFailure { error ->
                                                            protocolActionStatus = error.message ?: "MCP discovery failed."
                                                        }
                                                        protocolBusy = false
                                                    }
                                                },
                                                enabled = !protocolBusy,
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("Discover MCP Tools") }

                                            if (discoveredMcpEndpointId == ep.id && discoveredMcpTools.isNotEmpty()) {
                                                Text("Available tools", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                                discoveredMcpTools.forEach { tool ->
                                                    FilterChip(
                                                        selected = selectedMcpToolName == tool.name,
                                                        onClick = { selectedMcpToolName = tool.name },
                                                        label = { Text(tool.name) }
                                                    )
                                                    if (selectedMcpToolName == tool.name) {
                                                        if (tool.description.isNotBlank()) {
                                                            Text(tool.description, style = MaterialTheme.typography.bodySmall)
                                                        }
                                                        Text("Input schema", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                        Text(tool.inputSchemaJson.take(1800), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = mcpArgumentsJson,
                                                    onValueChange = { mcpArgumentsJson = it.take(32_000) },
                                                    label = { Text("Tool arguments (JSON)") },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    minLines = 2
                                                )
                                                Text("Tapping the button below is your explicit approval to send these arguments to this MCP server.", style = MaterialTheme.typography.bodySmall, color = SolarAmber)
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            protocolBusy = true
                                                            val result = onCallMcpTool(ep.id, selectedMcpToolName, mcpArgumentsJson, true)
                                                            protocolActionStatus = result.fold(
                                                                onSuccess = { "Tool result (${it.status}): ${it.output.take(1800)}" },
                                                                onFailure = { it.message ?: "MCP tool call failed." }
                                                            )
                                                            protocolBusy = false
                                                        }
                                                    },
                                                    enabled = !protocolBusy && selectedMcpToolName.isNotBlank(),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) { Text("Approve & Run MCP Tool") }
                                            }
                                        }

                                        if (ep.verifiedStatus == "VERIFIED" && ep.protocolType == "A2A_CARD") {
                                            OutlinedTextField(
                                                value = a2aTaskDraft,
                                                onValueChange = { a2aTaskDraft = it.take(16_000) },
                                                label = { Text("Task for this A2A peer") },
                                                modifier = Modifier.fillMaxWidth(),
                                                minLines = 2
                                            )
                                            Text("The task is sent only after you tap Approve & Send.", style = MaterialTheme.typography.bodySmall, color = SolarAmber)
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        protocolBusy = true
                                                        val result = onSendA2aTask(ep.id, a2aTaskDraft, true)
                                                        protocolActionStatus = result.fold(
                                                            onSuccess = { "A2A task ${it.status}: ${it.output.take(1800)}" },
                                                            onFailure = { it.message ?: "A2A task failed." }
                                                        )
                                                        protocolBusy = false
                                                    }
                                                },
                                                enabled = !protocolBusy && a2aTaskDraft.isNotBlank(),
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("Approve & Send A2A Task") }
                                        }
                                        protocolActionStatus?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // Developer Ecosystem Specs (A2A Card / OpenAPI 3.1 / GitHub Actions CI / CLI & SDK)
                        item {
                            val currentCode = when (devSnippetTab) {
                                0 -> a2aCardJson
                                1 -> openApiJson
                                2 -> ciYaml
                                else -> cliSnippet
                            }
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Developer Specs (A2A / OpenAPI / CI / SDK)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(currentCode))
                                                copiedSnippet = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("copy_dev_spec_btn")
                                        ) {
                                            Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (copiedSnippet) "Copied!" else "Copy", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("A2A Card", "OpenAPI 3.1", "GitHub CI", "CLI / SDK").forEachIndexed { idx, lbl ->
                                            FilterChip(
                                                selected = devSnippetTab == idx,
                                                onClick = {
                                                    devSnippetTab = idx
                                                    copiedSnippet = false
                                                },
                                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0A101D), RoundedCornerShape(10.dp))
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = currentCode,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFFE2E8F0)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // TAB 3: ADVANCED ANALYTICS, EVALUATION BENCHMARK & ON-DEVICE VOICE BRIEF
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("eco_analytics_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Workspace Reliability, Grounding & Safety Evaluation",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Computes live metrics across durable workflow runs, RAG groundedness checks, policy blocks, latency, and token budgets.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { onRunEvaluationBenchmark() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("run_evaluation_suite_btn")
                                    ) {
                                        Icon(Icons.Default.Analytics, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Run Workspace Evaluation Benchmark")
                                    }
                                }
                            }
                        }

                        // Native On-Device Voice Briefing (Zero Cloud Audio Upload)
                        evaluationBenchmarks.firstOrNull()?.let { latest ->
                            item {
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Latest Grade: ${latest.gradeLabel}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = VerifiedMint
                                            )
                                            Text(
                                                text = "${latest.totalWorkflowRuns} run(s) • ${latest.totalTokensUsed} tokens",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan
                                            )
                                        }
                                        Text(
                                            text = "Workflow Success: ${latest.successRatePct}% • Avg RAG Grounding: ${latest.avgGroundednessPct}% • Avg Latency: ${latest.avgLatencyMs}ms • Safety Blocks: ${latest.policyBlockCount}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    val spoken = "Workspace evaluation for $projectName. Grade ${latest.gradeLabel}. Workflow success rate ${latest.successRatePct} percent. Average knowledge groundedness ${latest.avgGroundednessPct} percent. ${latest.policyBlockCount} safety events intercepted."
                                                    ttsEngine.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "ritav_eval_brief")
                                                    isSpeaking = true
                                                },
                                                enabled = ttsReady,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("speak_voice_brief_btn")
                                            ) {
                                                Icon(Icons.Default.RecordVoiceOver, null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("On-Device Voice Brief")
                                            }
                                            if (isSpeaking) {
                                                OutlinedButton(
                                                    onClick = {
                                                        ttsEngine.stop()
                                                        isSpeaking = false
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BiolumCoral),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.Stop, null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Stop")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (evaluationBenchmarks.size > 1) {
                            items(evaluationBenchmarks.drop(1).take(10), key = { it.id }) { rec ->
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, glass.dockBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Grade ${rec.gradeLabel} • Success ${rec.successRatePct}% • Grounded ${rec.avgGroundednessPct}%",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            text = "${rec.policyBlockCount} block(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SolarAmber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
