package ai.ritav.agiagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ai.ritav.agiagent.domain.MemoryClass
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.ui.components.AgentAvatarStatusDeck
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.monitor.HolographicConstellation3D
import ai.ritav.agiagent.ui.monitor.HysteresisGovernorCard
import ai.ritav.agiagent.ui.monitor.RegisterLocalModelDialog
import ai.ritav.agiagent.ui.monitor.RollingTelemetrySparklinesCard
import ai.ritav.agiagent.ui.monitor.Scheduler24x7Card
import ai.ritav.agiagent.ui.monitor.SharedLocalModelRegistrySection
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.AgentAvatarStatusViewModel
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

/**
 * Phase 7 Pro-Max Mission Control Screen:
 * 1. Interactive 3D Holographic Agent Constellation (Gyro/Touch Orbit + Orb Tap Inspection + 3D Wire Beams)
 * 2. Real Device Hardware Telemetry + Live Rolling Sparklines (RAM, Thermal Hysteresis, Active Workers)
 * 3. Hysteresis & Cooldown Thermal Governor + Custom Concurrency Cap + Project Priority Weights
 * 4. 24x7 Autonomous Scheduler & 8-Step Safe Auto-Resume Checklist (§33 & §34)
 * 5. Shared Local Model Registry Pro (§52 & §66 Dual-Install Ecosystem)
 * 6. Local Room Vector DB Studio & Verified Memory Trust Zones (Phase 3)
 * 7. Interactive Ritavino Avatar & Sensor Playground + Live Agent Fleet Status (Phase 4)
 */
@Composable
fun Monitor3DScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    val avatarStatusVm: AgentAvatarStatusViewModel = viewModel()
    val avatarDeckState by avatarStatusVm.deckState.collectAsStateWithLifecycle()
    val agents = uiState.workspace.agents
    val wires = uiState.workspace.wires
    val profile = uiState.deviceProfile
    var showAddMemory by remember { mutableStateOf(false) }
    var showVectorStudio by remember { mutableStateOf(false) }
    var showAvatarStudio by remember { mutableStateOf(false) }
    var showRegisterModel by remember { mutableStateOf(false) }

    LaunchedEffect(agents, uiState.streamingAgentId, uiState.streamingStageLabel) {
        avatarStatusVm.syncFromWorkspaceAgents(
            agents = agents,
            streamingAgentId = uiState.streamingAgentId,
            streamingStageLabel = uiState.streamingStageLabel
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("monitor_3d_screen"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Cute Animated Agent Processing-Status Deck (Idle / Thinking / Executing)
        item {
            AgentAvatarStatusDeck(
                deckState = avatarDeckState,
                reducedMotion = uiState.settings.reducedMotion,
                onSelectAgent = { avatarStatusVm.selectFeaturedAgent(it) },
                onSetStatus = { id, st -> avatarStatusVm.setProcessingStatus(id, st) },
                onTriggerLiveDemo = { avatarStatusVm.triggerLiveCycleDemo(it) }
            )
        }

        // 1. Pro-Max 3D Holographic Agent Constellation
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.DeviceHub,
                title = strings.monitorTitle,
                subtitle = "Tap orb to inspect • Drag or tilt phone to orbit • 100% local compute (₹0/$0 cloud)",
                tint = glass.neonCyan,
                trailing = {
                    LiveStatusBeacon(
                        label = "${agents.size} LIVE",
                        tint = glass.neonMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            HolographicConstellation3D(
                agents = agents,
                wires = wires,
                activeWirePackets = uiState.activeWirePackets,
                governorMode = uiState.settings.governorMode,
                isHysteresisThrottled = uiState.hysteresisState.isThrottledByHysteresis,
                reducedMotion = uiState.settings.reducedMotion,
                onTogglePause = { viewModel.toggleAgentPause(it) },
                onSleepAgent = { agentId, mins -> viewModel.scheduleScopedSleep("AGENT", agentId, mins) },
                onWakeWorkspace = { viewModel.runEightStepAutoResume(scope = "WORKSPACE", expiredOnly = false) }
            )
        }

        // 2. Real Device Hardware Telemetry + Rolling Sparklines
        if (profile != null) {
            item {
                RollingTelemetrySparklinesCard(
                    title = strings.deviceHealth,
                    profile = profile,
                    history = uiState.telemetryHistory,
                    hysteresis = uiState.hysteresisState,
                    reducedMotion = uiState.settings.reducedMotion
                )
            }
        }

        // 3. Hysteresis & Cooldown Thermal Governor + Per-Project Priority Weights
        item {
            HysteresisGovernorCard(
                title = strings.thermalGovernor,
                currentMode = uiState.settings.governorMode,
                hysteresis = uiState.hysteresisState,
                projects = uiState.workspace.projects,
                reducedMotion = uiState.settings.reducedMotion,
                onSelectMode = { viewModel.setGovernorMode(it) },
                onMaxConcurrencyChange = { viewModel.updateGovernorMaxConcurrency(it) },
                onProjectWeightChange = { projectId, weight -> viewModel.updateProjectPriorityWeight(projectId, weight) }
            )
        }

        // 4. 24x7 Autonomous Scheduler & 8-Step Safe Auto-Resume Checklist (§33 & §34)
        item {
            Scheduler24x7Card(
                agents = uiState.activeProjectAgents.ifEmpty { agents },
                sleepSecondsRemaining = uiState.workspaceSleepSecondsRemaining,
                autoResumeState = uiState.autoResumeState,
                reducedMotion = uiState.settings.reducedMotion,
                onScheduleSleep = { scope, agentId, mins -> viewModel.scheduleScopedSleep(scope, agentId, mins) },
                onRunAutoResume = { scope, agentId -> viewModel.runEightStepAutoResume(scope = scope, targetAgentId = agentId, expiredOnly = false) }
            )
        }

        // 5. Shared Local Model Registry Pro (§52 & §66 Dual-Install)
        item {
            SharedLocalModelRegistrySection(
                models = uiState.workspace.localModels,
                reducedMotion = uiState.settings.reducedMotion,
                onVerifyDigest = { viewModel.verifyModelIntegrity(it) },
                onPromoteActive = { viewModel.promoteModelAsActive(it) },
                onOpenRegisterDialog = { showRegisterModel = true }
            )
        }

        // 6. Phase 3: Local On-Device Room Vector Database Console + Verified Memory Trust Zones
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.Memory,
                title = "Local Room Vector DB",
                subtitle = "${uiState.vectorStats.dimensions}-dim SQLite BLOB • ${uiState.vectorStats.totalVectors} vectors • ${uiState.vectorStats.preferenceCount} personal prefs",
                tint = glass.neonCyan,
                trailing = {
                    LiveStatusBeacon(
                        label = "${String.format("%.1f", uiState.vectorStats.lastSearchLatencyMs)}ms",
                        tint = glass.neonMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                cornerRadius = 18.dp,
                onClick = { showVectorStudio = true },
                modifier = Modifier.fillMaxWidth().testTag("open_vector_studio_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Semantic Vector Search Studio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Search long-term agent memories by cosine similarity, pin personal context, promote trust zones, or manage preferences (100% on-device).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { showVectorStudio = true }) {
                        Text("Explore")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.memoryTrust, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAddMemory = true }) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Text("Record Skill")
                }
            }
        }
        items(uiState.workspace.memories, key = { it.id }) { mem ->
            SpatialGlassCard(
                accentColor = glass.neonMint,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(mem.title, style = MaterialTheme.typography.titleSmall)
                    Text("${mem.memoryClass.label} • ${mem.trustZone.label}", style = MaterialTheme.typography.labelSmall, color = glass.neonMint)
                }
                Text(mem.mechanism, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Confidence ${(mem.confidence * 100).toInt()}% • Evidence: ${mem.evidenceCount} verified runs", style = MaterialTheme.typography.labelSmall, color = glass.neonAmber)
            }
        }

        // 7. Phase 4: Interactive Ritavino Avatar & Sensor Playground + Live Fleet Strip
        item {
            SpatialGlassCard(
                accentColor = glass.neonAmber,
                cornerRadius = 18.dp,
                onClick = { showAvatarStudio = true },
                modifier = Modifier.fillMaxWidth().testTag("monitor_open_avatar_studio")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = glass.neonAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ritavino Avatar & Gesture Studio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Test Accel/Gyro 3D tilt, Shake dizzy-giggle, Swipe Up/Down/Side reactions & customize 7 avatar accessories.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { showAvatarStudio = true }) {
                        Text("Play")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("Live Agent Fleet Status (§29) • Swipe or Tap Avatars", style = MaterialTheme.typography.titleMedium)
        }
        items(agents, key = { it.id }) { ag ->
            SpatialGlassCard(
                accentColor = Color(ag.species.accentHex),
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AgentSpiritAvatar(
                        species = ag.species,
                        status = ag.status,
                        size = 48.dp,
                        reducedMotion = uiState.settings.reducedMotion,
                        enableSwipeGestures = true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${ag.name} (${ag.role})", style = MaterialTheme.typography.titleSmall)
                        Text(ag.currentTaskSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = ag.status.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor(ag.status),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showAddMemory) {
        var title by remember { mutableStateOf("") }
        var mechanism by remember { mutableStateOf("") }
        var memClass by remember { mutableStateOf(MemoryClass.PROCEDURAL) }
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("Store Verified Knowledge (§39)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Store reusable mechanisms & relationships locally (never secrets).", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryClass.entries.forEach { mc ->
                            FilterChip(selected = mc == memClass, onClick = { memClass = mc }, label = { Text(mc.label) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Knowledge Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mechanism, onValueChange = { mechanism = it }, label = { Text("Verified Mechanism *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addVerifiedMemory(title, mechanism, memClass)
                        showAddMemory = false
                    },
                    enabled = title.isNotBlank() && mechanism.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddMemory = false }) { Text("Cancel") } }
        )
    }

    if (showVectorStudio) {
        VectorMemoryStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showVectorStudio = false }
        )
    }

    if (showAvatarStudio) {
        AvatarStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showAvatarStudio = false }
        )
    }

    if (showRegisterModel) {
        RegisterLocalModelDialog(
            onRegister = { name, version, runtime, accelerator, sizeMb, channel ->
                viewModel.registerLocalModelManifest(name, version, runtime, accelerator, sizeMb, channel)
            },
            onDismiss = { showRegisterModel = false }
        )
    }
}
