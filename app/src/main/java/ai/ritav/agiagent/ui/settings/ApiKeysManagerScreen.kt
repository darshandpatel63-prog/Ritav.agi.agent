package ai.ritav.agiagent.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

/**
 * Dedicated Settings screen for:
 * 1. Adding, listing, filtering, testing & prioritizing multiple API keys across providers
 *    (including multiple keys for the same provider with automatic failover).
 * 2. Official "All Models ↗" and "Get API Key ↗" links for every AI provider.
 * 3. Associating each API key with specific agent roles AND pinning each project agent
 *    (e.g. Backend Dev -> Claude, Frontend Dev -> Gemini, Researcher -> OpenAI).
 */
@Composable
fun ApiKeysManagerScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val glass = LocalRitavGlass.current
    var selectedProviderFilter by remember { mutableStateOf<ProviderType?>(null) }
    var addDialogProvider by remember { mutableStateOf<ProviderType?>(null) }

    val orderedKeys = remember(uiState.workspace.apiKeys, selectedProviderFilter) {
        uiState.workspace.apiKeys
            .filter { selectedProviderFilter == null || it.providerType == selectedProviderFilter }
            .sortedBy { it.priority }
    }
    val projectAgents = remember(uiState.activeProjectAgents) {
        uiState.activeProjectAgents.filter { it.category == NodeCategory.AGENT }
    }
    val externalProviders = remember {
        ProviderType.entries.filter { it != ProviderType.ON_DEVICE_LOCAL }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dedicated_api_keys_manager_screen")
    ) {
        // Top Header Bar
        Surface(
            color = glass.dockFill,
            border = BorderStroke(1.dp, glass.dockBorder),
            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("api_keys_manager_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "API Keys & Role Routing Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.workspace.apiKeys.size} keys in Keystore • Multi-AI per role",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.neonCyan
                    )
                }
                Button(
                    onClick = { addDialogProvider = selectedProviderFilter ?: ProviderType.GEMINI },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("studio_add_key_btn")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Key")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Agent-to-AI Role Routing Matrix (Pin specific AI keys to Backend, Frontend, Design, etc.)
            item {
                ProMaxSectionHeader(
                    icon = Icons.Default.Hub,
                    title = "Agent-to-AI Role Matrix",
                    subtitle = "Use different AI models for different work — e.g. Claude for Backend, Gemini for Frontend.",
                    tint = glass.neonCyan
                )
            }

            item {
                SpatialGlassCard(
                    accentColor = glass.neonCyan,
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_role_routing_matrix")
                ) {
                    if (projectAgents.isEmpty()) {
                        Text(
                            text = "No active agents in this project yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        projectAgents.forEach { agent ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AgentSpiritAvatar(
                                        species = agent.species,
                                        status = agent.status,
                                        size = 34.dp,
                                        reducedMotion = uiState.settings.reducedMotion,
                                        interactive = false
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${agent.name} • ${agent.role}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Active: ${agent.modelLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = glass.neonCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = agent.assignedKeyId == null && agent.providerType == ProviderType.ON_DEVICE_LOCAL,
                                        onClick = { viewModel.assignKeyToAgent(agent.id, null) },
                                        label = { Text("On-Device Local", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("route_agent_${agent.id}_local")
                                    )
                                    uiState.workspace.apiKeys.sortedBy { it.priority }.forEach { key ->
                                        FilterChip(
                                            selected = agent.assignedKeyId == key.id,
                                            onClick = { viewModel.assignKeyToAgent(agent.id, key.id) },
                                            label = {
                                                Text(
                                                    text = "${key.label} (${key.modelId})",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.testTag("route_agent_${agent.id}_key_${key.id}")
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }

            // 2. Official AI Provider Directory (Each AI has 2 official links: All Models + Get API Key)
            item {
                ProMaxSectionHeader(
                    icon = Icons.Default.Psychology,
                    title = "Official AI Providers Directory",
                    subtitle = "Open official model catalogs & API key portals directly, or add multiple keys per AI.",
                    tint = glass.neonAmber
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    externalProviders.filter { it != ProviderType.CUSTOM_HTTPS }.forEach { pt ->
                        val keyCount = uiState.workspace.apiKeys.count { it.providerType == pt }
                        SpatialGlassCard(
                            accentColor = if (keyCount > 0) glass.neonMint else glass.neonIndigo,
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .width(236.dp)
                                .testTag("provider_dir_card_${pt.name}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pt.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (keyCount > 0) glass.neonMint.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "$keyCount key${if (keyCount == 1) "" else "s"}",
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (keyCount > 0) glass.neonMint else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = pt.suggestedModels.take(2).joinToString(" • ").ifBlank { pt.defaultBaseUrl },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (pt.modelsPageUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { openOfficialExternalUrl(context, pt.modelsPageUrl) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Models", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                if (pt.apiKeyPageUrl.isNotBlank()) {
                                    FilledTonalButton(
                                        onClick = { openOfficialExternalUrl(context, pt.apiKeyPageUrl) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.VpnKey, null, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Get Key", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                            Button(
                                onClick = { addDialogProvider = pt },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add ${pt.displayName.split(" ").first()} Key", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // 3. Saved API Keys List with Provider Filter Chips
            item {
                ProMaxSectionHeader(
                    icon = Icons.Default.Key,
                    title = "Saved API Keys (${orderedKeys.size})",
                    subtitle = "Reorder failover priority, tag roles & verify exact model connectivity.",
                    tint = glass.neonMint
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedProviderFilter == null,
                        onClick = { selectedProviderFilter = null },
                        label = { Text("All (${uiState.workspace.apiKeys.size})", style = MaterialTheme.typography.labelSmall) }
                    )
                    externalProviders.forEach { pt ->
                        val count = uiState.workspace.apiKeys.count { it.providerType == pt }
                        FilterChip(
                            selected = selectedProviderFilter == pt,
                            onClick = { selectedProviderFilter = pt },
                            label = { Text("${pt.displayName.split(" ").first()} ($count)", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (orderedKeys.isEmpty()) {
                item {
                    SpatialGlassCard(accentColor = glass.neonAmber, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No API keys added for this filter yet. Tap 'Add Key' above to connect Gemini, OpenAI, Claude, Groq, Mistral, OpenRouter, or Local Ollama.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(orderedKeys, key = { _, k -> k.id }) { idx, key ->
                    ByokKeyCardItem(
                        index = idx,
                        totalCount = orderedKeys.size,
                        key = key,
                        isTesting = uiState.testingKeyId == key.id,
                        anyTesting = uiState.testingKeyId != null,
                        diag = uiState.lastKeyTestResults[key.id],
                        reducedMotion = uiState.settings.reducedMotion,
                        onMovePriority = { id, up -> viewModel.moveByokKeyPriority(id, up) },
                        onTestKey = { id -> viewModel.testByokKeyLive(id) },
                        onSetKeyState = { id, st -> viewModel.setByokKeyState(id, st) },
                        onResetUsage = { id -> viewModel.resetByokKeyUsage(id) },
                        onDeleteKey = { id -> viewModel.deleteByokKey(id) },
                        onOpenOfficialUrl = { url -> openOfficialExternalUrl(context, url) },
                        onUpdateRoles = { tags -> viewModel.updateByokKeyRoleTags(key.id, tags) }
                    )
                }
            }
        }
    }

    addDialogProvider?.let { initialProv ->
        AddByokKeyProDialog(
            initialProvider = initialProv,
            onTestConnection = { prov, url, secret, model, localSrv ->
                viewModel.testRawByokConnection(prov, url, secret, model, localSrv)
            },
            onDismiss = { addDialogProvider = null },
            onSave = { prov, lbl, secret, model, url, cap, localSrv, roles, verified ->
                viewModel.addByokKey(prov, lbl, secret, model, url, cap, localSrv, roles, verified)
                addDialogProvider = null
            }
        )
    }
}
