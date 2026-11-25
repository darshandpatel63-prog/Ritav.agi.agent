package ai.ritav.agiagent.ui.models

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.AiModelRuntimeEngine
import ai.ritav.agiagent.data.LocalGgufModelRuntime
import ai.ritav.agiagent.data.ToolCallTraceEntry
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AiBudgetAndPrivacyPolicy
import ai.ritav.agiagent.domain.LocalLlmBackend
import ai.ritav.agiagent.domain.ModelRegistryEntry
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Phase 4 AI Model Registry, Local Ollama / LM Studio / llama.cpp Adapter,
 * Token/Cost Budgets, Data Minimization & Live Tool-Call Sandbox Dialog.
 */
@Composable
fun ModelRegistryAndBudgetsDialog(
    projectName: String,
    activeAgents: List<AgentNode>,
    modelRegistry: List<ModelRegistryEntry>,
    budgetPolicy: AiBudgetAndPrivacyPolicy,
    onDiscoverLocalModels: suspend (LocalLlmBackend, String) -> Result<List<ModelRegistryEntry>>,
    onAssignModelToAgent: (agentId: String, entry: ModelRegistryEntry) -> Unit,
    onUpdateBudgetPolicy: (AiBudgetAndPrivacyPolicy) -> Unit,
    onResetBudgetUsage: () -> Unit,
    onRunToolSandbox: suspend (toolName: String, args: Map<String, String>) -> ToolCallTraceEntry,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    var ggufModels by remember { mutableStateOf<List<LocalGgufModelRuntime.LocalGgufModelInfo>>(emptyList()) }
    var ggufImporting by remember { mutableStateOf(false) }
    var ggufWorkingModelId by remember { mutableStateOf<String?>(null) }
    var ggufStatus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        ggufModels = runCatching { LocalGgufModelRuntime.listModels(appContext) }.getOrDefault(emptyList())
    }
    val ggufPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            ggufImporting = true
            ggufStatus = "Copying and validating the selected GGUF in private device storage…"
            runCatching { LocalGgufModelRuntime.importModel(appContext, uri) }
                .onSuccess { imported ->
                    runCatching { LocalGgufModelRuntime.setActiveModel(appContext, imported.id) }
                    ggufModels = LocalGgufModelRuntime.listModels(appContext)
                    ggufStatus = "Imported and selected ${imported.displayName}. It will load on the device when first used."
                }
                .onFailure { error -> ggufStatus = "Import failed: ${error.message ?: "Invalid GGUF file"}" }
            ggufImporting = false
        }
    }
    val normPolicy = remember(budgetPolicy) { AiModelRuntimeEngine.normalizedPolicyForToday(budgetPolicy) }
    val catalog = remember(modelRegistry) { AiModelRuntimeEngine.mergedCatalog(modelRegistry) }
    val selectableAgents = remember(activeAgents) {
        activeAgents.filter { it.category == NodeCategory.AGENT }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedAgentId by remember(selectableAgents) { mutableStateOf(selectableAgents.firstOrNull()?.id.orEmpty()) }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, LOCAL, CLOUD

    // Tab 2: Local LLM Server discovery
    var selectedBackend by remember { mutableStateOf(LocalLlmBackend.OLLAMA) }
    var serverUrl by remember { mutableStateOf(LocalLlmBackend.OLLAMA.defaultBaseUrl) }
    var discovering by remember { mutableStateOf(false) }
    var discoveryStatus by remember { mutableStateOf<String?>(null) }
    var discoveredModels by remember { mutableStateOf<List<ModelRegistryEntry>>(emptyList()) }

    // Tab 3: Budget, Data Minimization & Tool Sandbox
    var dailyTokensInput by remember(normPolicy.dailyTokenLimit) { mutableStateOf(normPolicy.dailyTokenLimit.toString()) }
    var dailyUsdInput by remember(normPolicy.dailyCostLimitUsd) { mutableStateOf(String.format(Locale.US, "%.2f", normPolicy.dailyCostLimitUsd)) }
    var dataMinEnabled by remember(normPolicy.dataMinimizationEnabled) { mutableStateOf(normPolicy.dataMinimizationEnabled) }
    var fallbackLocal by remember(normPolicy.fallbackToLocalOnBudgetExceeded) { mutableStateOf(normPolicy.fallbackToLocalOnBudgetExceeded) }
    var maxToolSteps by remember(normPolicy.maxToolCallSteps) { mutableStateOf(normPolicy.maxToolCallSteps.toString()) }

    var piiSampleInput by remember { mutableStateOf("Contact raj@example.com or +91 98765 43210 from 192.168.1.42") }
    val piiPreview = remember(piiSampleInput) { AiModelRuntimeEngine.minimizeOutboundPrompt(piiSampleInput) }

    var sandboxTool by remember { mutableStateOf("calculator") }
    var sandboxArg1 by remember { mutableStateOf("(125 * 4) + 32 / 8") }
    var sandboxArg2 by remember { mutableStateOf("data.user.name") }
    var sandboxResult by remember { mutableStateOf<ToolCallTraceEntry?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = ElectricCyan)
                Column {
                    Text("AI Models, Ollama & Budgets", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "$projectName • ${catalog.size} models • ${normPolicy.tokensUsedToday} tokens today",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedMint
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 530.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Registry", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("models_tab_registry")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Local Server", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("models_tab_local")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Budgets & Tools", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("models_tab_budgets")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("On-device GGUF", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("models_tab_gguf")
                    )
                }

                when (selectedTab) {
                    0 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectableAgents.isNotEmpty()) {
                                Text(
                                    text = "Target Agent for 1-Tap Model Assignment:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    selectableAgents.forEach { ag ->
                                        FilterChip(
                                            selected = selectedAgentId == ag.id,
                                            onClick = { selectedAgentId = ag.id },
                                            label = { Text(ag.name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ALL" to "All (${catalog.size})", "LOCAL" to "Local ($0)", "CLOUD" to "Cloud BYOK").forEach { (key, lbl) ->
                                    FilterChip(
                                        selected = filterMode == key,
                                        onClick = { filterMode = key },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            val visible = remember(catalog, filterMode) {
                                when (filterMode) {
                                    "LOCAL" -> catalog.filter { it.isLocal }
                                    "CLOUD" -> catalog.filter { !it.isLocal }
                                    else -> catalog
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.heightIn(max = 320.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(visible, key = { it.id }) { entry ->
                                    val tint = if (entry.isLocal) VerifiedMint else ElectricCyan
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = glass.glassTop,
                                        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    Icon(
                                                        imageVector = if (entry.isLocal) Icons.Default.Computer else Icons.Default.Cloud,
                                                        contentDescription = null,
                                                        tint = tint,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = entry.displayName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "${entry.modelId} • ${entry.contextWindowTokens / 1024}K ctx" +
                                                        if (entry.isLocal) " • $0 Local"
                                                        else " • $${entry.inputCostPer1MTokensUsd}/1M in",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = tint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(entry.providerType.displayName)
                                                        if (entry.supportsToolCalling) append(" • Tools")
                                                        if (entry.sizeLabel.isNotBlank()) append(" • ${entry.sizeLabel}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Button(
                                                onClick = {
                                                    if (selectedAgentId.isNotBlank()) {
                                                        onAssignModelToAgent(selectedAgentId, entry)
                                                    }
                                                },
                                                enabled = selectedAgentId.isNotBlank(),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = tint, contentColor = Color.Black)
                                            ) {
                                                Text("Use", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Connect your PC / Mac / Linux Ollama, LM Studio, or llama.cpp server on localhost or LAN (Zero cloud fees, 100% private).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LocalLlmBackend.entries.forEach { b ->
                                    FilterChip(
                                        selected = selectedBackend == b,
                                        onClick = {
                                            selectedBackend = b
                                            serverUrl = b.defaultBaseUrl
                                        },
                                        label = { Text(b.displayName, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                label = { Text("Local / LAN Server Base URL *") },
                                placeholder = { Text("http://192.168.1.10:11434") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("local_llm_url_input")
                            )
                            Button(
                                onClick = {
                                    discovering = true
                                    discoveryStatus = null
                                    scope.launch {
                                        onDiscoverLocalModels(selectedBackend, serverUrl.trim()).onSuccess { list ->
                                            discoveredModels = list
                                            discoveryStatus = "Discovered ${list.size} live local model(s) from ${selectedBackend.displayName}!"
                                        }.onFailure { err ->
                                            discoveryStatus = "Unreachable: ${err.message ?: "Check server & LAN IP"}"
                                        }
                                        discovering = false
                                    }
                                },
                                enabled = !discovering && serverUrl.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth().testTag("discover_local_models_btn")
                            ) {
                                if (discovering) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                                } else {
                                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (discovering) "Scanning Server..." else "Discover Live Local Models", fontWeight = FontWeight.Bold)
                            }

                            discoveryStatus?.let { msg ->
                                val isOk = msg.startsWith("Discovered")
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOk) VerifiedMint else BiolumCoral
                                )
                            }

                            discoveredModels.forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = VerifiedMint.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.modelId, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${entry.endpointUrl} • ${entry.sizeLabel.ifBlank { "Local" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                if (selectedAgentId.isNotBlank()) {
                                                    onAssignModelToAgent(selectedAgentId, entry)
                                                }
                                            },
                                            enabled = selectedAgentId.isNotBlank(),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black)
                                        ) {
                                            Text("Assign", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("True local inference: choose a GGUF file from your device. Model weights are copied into Ritav's private app storage; prompts are processed on this phone with the CPU runtime and are not sent to an API or server.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(
                                onClick = { ggufPicker.launch(arrayOf("*/*")) },
                                enabled = !ggufImporting && ggufWorkingModelId == null,
                                modifier = Modifier.fillMaxWidth().testTag("import_gguf_model_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black)
                            ) {
                                if (ggufImporting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                                else Icon(Icons.Default.Memory, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (ggufImporting) "Importing & validating…" else "Import GGUF from device")
                            }
                            Text("Start with a small instruct model (around 0.5B–3B parameters, Q4 quantization). Larger models need substantially more RAM and storage. Ritav does not download models automatically.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                            ggufStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = if (it.startsWith("Import failed") || it.startsWith("Load failed")) BiolumCoral else VerifiedMint) }
                            if (ggufModels.isEmpty()) Text("No valid GGUF models imported yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ggufModels.forEach { model ->
                                Surface(shape = RoundedCornerShape(12.dp), color = glass.glassTop, border = BorderStroke(1.dp, (if (model.isSelected) VerifiedMint else ElectricCyan).copy(alpha = 0.38f)), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(model.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text("${model.architecture} • ${model.quantLabel} • ${model.sizeLabel}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                        Text("${model.parameterLabel} • Context ${model.contextLength}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (model.isSelected || model.isLoaded) Text(listOfNotNull(if (model.isSelected) "Selected for local agents" else null, if (model.isLoaded) "Loaded in RAM" else null).joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedButton(onClick = {
                                                scope.launch {
                                                    runCatching { LocalGgufModelRuntime.setActiveModel(appContext, model.id) }
                                                        .onSuccess {
                                                            ggufModels = LocalGgufModelRuntime.listModels(appContext)
                                                            ggufStatus = "${model.displayName} selected. It will auto-load on the next local agent request."
                                                        }
                                                        .onFailure { ggufStatus = "Selection failed: ${it.message}" }
                                                }
                                            }, enabled = ggufWorkingModelId == null && !model.isSelected, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 1.dp)) {
                                                Text(if (model.isSelected) "Selected" else "Use for AI", style = MaterialTheme.typography.labelSmall)
                                            }
                                            Button(onClick = {
                                                scope.launch {
                                                    ggufWorkingModelId = model.id
                                                    ggufStatus = "Loading model into device memory…"
                                                    runCatching { LocalGgufModelRuntime.setActiveModel(appContext, model.id); LocalGgufModelRuntime.loadModel(appContext, model.id) }
                                                        .onSuccess {
                                                            ggufModels = LocalGgufModelRuntime.listModels(appContext)
                                                            ggufStatus = "Loaded on-device CPU runtime: ${model.displayName}."
                                                        }
                                                        .onFailure { ggufStatus = "Load failed: ${it.message ?: "Device could not load this model"}" }
                                                    ggufWorkingModelId = null
                                                }
                                            }, enabled = ggufWorkingModelId == null && !model.isLoaded, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 1.dp), colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black)) {
                                                Text(if (ggufWorkingModelId == model.id) "Loading…" else if (model.isLoaded) "Loaded" else "Load now", style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(onClick = {
                                                scope.launch {
                                                    runCatching { LocalGgufModelRuntime.removeModel(appContext, model.id) }
                                                        .onSuccess {
                                                            ggufModels = LocalGgufModelRuntime.listModels(appContext)
                                                            ggufStatus = "Removed ${model.displayName} from private model storage."
                                                        }
                                                        .onFailure { ggufStatus = "Remove failed: ${it.message}" }
                                                }
                                            }, enabled = ggufWorkingModelId == null, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 1.dp)) {
                                                Text("Remove", style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                            }
                                        }
                                    }
                                }
                            }
                            if (LocalGgufModelRuntime.currentLoadedModelId() != null) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        LocalGgufModelRuntime.unloadModel()
                                        ggufModels = LocalGgufModelRuntime.listModels(appContext)
                                        ggufStatus = "Model unloaded from RAM. The selected GGUF remains in private storage."
                                    }
                                }, enabled = ggufWorkingModelId == null, modifier = Modifier.fillMaxWidth()) {
                                    Text("Unload model from RAM")
                                }
                            }
                        }
                    }

                    2 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Live Usage Meter
                            val tokenFrac = (normPolicy.tokensUsedToday.toFloat() / normPolicy.dailyTokenLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = glass.glassTop,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Daily Cloud Usage (${normPolicy.requestsCountToday} reqs)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        TextButton(onClick = onResetBudgetUsage, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                            Text("Reset", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { tokenFrac },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (tokenFrac > 0.85f) BiolumCoral else VerifiedMint
                                    )
                                    Text(
                                        text = "Tokens: ${normPolicy.tokensUsedToday} / ${normPolicy.dailyTokenLimit} • Est. Spend: $${String.format(Locale.US, "%.4f", normPolicy.estimatedCostUsdToday)} / $${String.format(Locale.US, "%.2f", normPolicy.dailyCostLimitUsd)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = ElectricCyan
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = dailyTokensInput,
                                    onValueChange = { dailyTokensInput = it.filter(Char::isDigit) },
                                    label = { Text("Daily Token Cap") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dailyUsdInput,
                                    onValueChange = { dailyUsdInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    label = { Text("Daily USD Cap") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Data Minimization (PII Redaction)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Scrubs emails, phones, IPs & 12-digit IDs before cloud calls", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = dataMinEnabled,
                                    onCheckedChange = { dataMinEnabled = it },
                                    modifier = Modifier.testTag("data_minimization_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Fallback to $0 Local on Budget Limit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Keeps agents working offline if cloud cap is reached", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = fallbackLocal, onCheckedChange = { fallbackLocal = it })
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Max Tool Steps:", style = MaterialTheme.typography.labelSmall)
                                listOf("2", "4", "6").forEach { s ->
                                    FilterChip(selected = maxToolSteps == s, onClick = { maxToolSteps = s }, label = { Text(s) })
                                }
                            }

                            Button(
                                onClick = {
                                    onUpdateBudgetPolicy(
                                        normPolicy.copy(
                                            dailyTokenLimit = dailyTokensInput.toIntOrNull()?.coerceAtLeast(1000) ?: 250_000,
                                            dailyCostLimitUsd = dailyUsdInput.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 5.0,
                                            dataMinimizationEnabled = dataMinEnabled,
                                            fallbackToLocalOnBudgetExceeded = fallbackLocal,
                                            maxToolCallSteps = maxToolSteps.toIntOrNull()?.coerceIn(1, 6) ?: 4
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth().testTag("save_budget_policy_btn")
                            ) {
                                Icon(Icons.Default.Shield, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Budget & Privacy Policy", fontWeight = FontWeight.Bold)
                            }

                            HorizontalDivider()
                            Text("Live Data Minimization Preview", style = MaterialTheme.typography.labelMedium, color = SolarAmber, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = piiSampleInput,
                                onValueChange = { piiSampleInput = it },
                                label = { Text("Sample Outbound Prompt") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Redacted (${piiPreview.redactionCount}): ${piiPreview.sanitizedText}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = VerifiedMint
                            )

                            HorizontalDivider()
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Build, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                Text("Live Local Tool Calling Sandbox", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("calculator", "json_extract", "search_local_memory", "get_device_clock").forEach { t ->
                                    FilterChip(
                                        selected = sandboxTool == t,
                                        onClick = {
                                            sandboxTool = t
                                            sandboxArg1 = when (t) {
                                                "calculator" -> "(125 * 4) + 32 / 8"
                                                "json_extract" -> """{"data":{"user":{"name":"Ritav"}}}"""
                                                "search_local_memory" -> "security"
                                                else -> ""
                                            }
                                        },
                                        label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (sandboxTool != "get_device_clock") {
                                OutlinedTextField(
                                    value = sandboxArg1,
                                    onValueChange = { sandboxArg1 = it },
                                    label = {
                                        Text(
                                            when (sandboxTool) {
                                                "calculator" -> "Arithmetic Expression"
                                                "json_extract" -> "JSON Payload"
                                                else -> "Vector Search Query"
                                            }
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (sandboxTool == "json_extract") {
                                OutlinedTextField(
                                    value = sandboxArg2,
                                    onValueChange = { sandboxArg2 = it },
                                    label = { Text("Dot Path (e.g. data.user.name)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val args = when (sandboxTool) {
                                        "calculator" -> mapOf("expression" to sandboxArg1)
                                        "json_extract" -> mapOf("json" to sandboxArg1, "path" to sandboxArg2)
                                        "search_local_memory" -> mapOf("query" to sandboxArg1)
                                        else -> emptyMap()
                                    }
                                    scope.launch {
                                        sandboxResult = onRunToolSandbox(sandboxTool, args)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("run_tool_sandbox_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Execute Local Tool", style = MaterialTheme.typography.labelMedium)
                            }
                            sandboxResult?.let { tr ->
                                Text(
                                    text = "${tr.toolName} (${tr.durationMs}ms): ${tr.output}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (tr.success) VerifiedMint else BiolumCoral
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
