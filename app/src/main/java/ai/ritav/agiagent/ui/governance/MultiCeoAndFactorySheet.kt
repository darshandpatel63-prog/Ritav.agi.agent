package ai.ritav.agiagent.ui.governance

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.CeoConflictProposal
import ai.ritav.agiagent.domain.FactoryBlueprintProposal
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

/**
 * Phase 6 Governance Studio combining:
 * - Tab 0: Multi-CEO Conflict & Arbitration Console (Blueprint §12: 0, 1, 2, 3+ CEOs, zero forced default)
 * - Tab 1: CEO Agent Factory v2 (Blueprint §11: Dry-Run Blueprint preview before Approve & Spawn)
 */
@Composable
fun GovernanceStudioDialog(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .testTag("governance_studio_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = glass.dockFill,
            border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ProMaxSectionHeader(
                            icon = if (selectedTab == 0) Icons.Default.Gavel else Icons.Default.AutoAwesome,
                            title = if (selectedTab == 0) "Multi-CEO Arbitration (§12)" else "Agent Factory v2 (§11)",
                            subtitle = "${uiState.activeProjectCeos.size} active CEO(s) • Zero forced default • Owner always authoritative",
                            tint = if (selectedTab == 0) SolarAmber else ElectricCyan
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_governance_studio_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Close Governance Studio")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ObsidianCanvas.copy(alpha = 0.55f),
                    contentColor = ElectricCyan
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Multi-CEO (${uiState.activeProjectCeos.size})") },
                        modifier = Modifier.testTag("tab_multi_ceo")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Factory v2 (${uiState.activeProjectFactoryProposals.size})") },
                        modifier = Modifier.testTag("tab_agent_factory")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (selectedTab == 0) {
                    MultiCeoArbitrationTab(uiState = uiState, viewModel = viewModel)
                } else {
                    AgentFactoryV2Tab(uiState = uiState, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun MultiCeoArbitrationTab(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val agents = remember(uiState.activeProjectAgents) {
        uiState.activeProjectAgents.filter { it.category == NodeCategory.AGENT }
    }
    val conflicts = uiState.activeProjectCeoConflicts
    val ceoCount = uiState.activeProjectCeos.size
    var conflictTitle by remember { mutableStateOf("") }
    var conflictScope by remember { mutableStateOf("Release & Performance") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SpatialGlassCard(accentColor = SolarAmber, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CEO Topology: $ceoCount Active CEO(s)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = when (ceoCount) {
                                0 -> "Flat peer mode (0 CEOs) — agents operate directly under Owner."
                                1 -> "Single-CEO mode — clear top coordinator with Owner override."
                                else -> "Multi-CEO Council ($ceoCount CEOs) — explicit scope ownership + conflict arbitration."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LiveStatusBeacon(
                        label = "$ceoCount CEO",
                        tint = if (ceoCount >= 2) SolarAmber else ElectricCyan,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            }
        }

        item {
            Text("Assign CEO Roles & Scope Domains", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
        }

        items(agents, key = { it.id }) { ag ->
            val currentlyCeo = ag.isCeo || ag.role.contains("CEO", ignoreCase = true) || ag.canSpawnAgents
            var scopeDraft by remember(ag.id, ag.ceoScopeDomain) {
                mutableStateOf(ag.ceoScopeDomain.ifBlank { ag.role })
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (currentlyCeo) SolarAmber.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (currentlyCeo) SolarAmber.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AgentSpiritAvatar(
                            species = ag.species,
                            status = ag.status,
                            size = 38.dp,
                            reducedMotion = uiState.settings.reducedMotion,
                            interactive = false
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ag.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (currentlyCeo) "CEO • Scope: $scopeDraft" else "Specialist • ${ag.role}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (currentlyCeo) SolarAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentlyCeo,
                            onCheckedChange = { enable ->
                                viewModel.toggleAgentCeoStatus(ag.id, enable, scopeDraft)
                            },
                            modifier = Modifier.testTag("ceo_toggle_${ag.id}")
                        )
                    }
                    if (currentlyCeo) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Engineering", "Security", "Growth & Content", "Operations").forEach { preset ->
                                FilterChip(
                                    selected = scopeDraft.equals(preset, ignoreCase = true),
                                    onClick = {
                                        scopeDraft = preset
                                        viewModel.toggleAgentCeoStatus(ag.id, true, preset)
                                    },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Conflict Arbitration Simulator / Logger
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SpatialGlassCard(accentColor = ElectricCyan, modifier = Modifier.fillMaxWidth()) {
                Text("Log Multi-CEO Arbitration Case", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = conflictTitle,
                    onValueChange = { conflictTitle = it },
                    label = { Text("Conflict Topic") },
                    placeholder = { Text("e.g., Parallel speed vs extra QA verification pass") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = conflictScope,
                        onValueChange = { conflictScope = it },
                        label = { Text("Scope Domain") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            viewModel.createCeoConflictScenario(
                                title = conflictTitle,
                                scopeDomain = conflictScope,
                                optionA = "Ship fast in parallel (Performance Mode)",
                                optionB = "Run extra security & verification pass first"
                            )
                            conflictTitle = ""
                        },
                        modifier = Modifier.align(Alignment.CenterVertically).testTag("create_ceo_conflict_btn")
                    ) {
                        Text("Log Case")
                    }
                }
            }
        }

        items(conflicts, key = { it.id }) { conflict ->
            CeoConflictCard(
                conflict = conflict,
                onResolve = { decision, rule -> viewModel.resolveCeoConflict(conflict.id, decision, rule) }
            )
        }
    }
}

@Composable
private fun CeoConflictCard(
    conflict: CeoConflictProposal,
    onResolve: (String, String) -> Unit
) {
    val resolved = conflict.resolvedDecision != null
    SpatialGlassCard(
        accentColor = if (resolved) VerifiedMint else BiolumCoral,
        modifier = Modifier.fillMaxWidth().testTag("ceo_conflict_card_${conflict.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(conflict.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                text = if (resolved) conflict.ruleUsed else "OPEN",
                style = MaterialTheme.typography.labelSmall,
                color = if (resolved) VerifiedMint else BiolumCoral,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Scope: ${conflict.scopeDomain} • Parties: ${conflict.proposingCeoNames.joinToString(" vs ")}",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan
        )
        Text("Option A: ${conflict.optionA}", style = MaterialTheme.typography.bodySmall)
        Text("Option B: ${conflict.optionB}", style = MaterialTheme.typography.bodySmall)

        if (resolved) {
            Surface(shape = RoundedCornerShape(10.dp), color = VerifiedMint.copy(alpha = 0.14f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, null, tint = VerifiedMint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Decision (${conflict.ruleUsed}): ${conflict.resolvedDecision}", style = MaterialTheme.typography.labelMedium, color = VerifiedMint)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { onResolve(conflict.optionA, "Scope Ownership Rule") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Scope -> A", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onResolve(conflict.optionB, "Majority Vote") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Vote -> B", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = { onResolve(conflict.optionB, "Authoritative Owner Override") },
                    colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = ObsidianCanvas),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Owner Override", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AgentFactoryV2Tab(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    var goalInput by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf("DEV_QA") }
    val proposals = uiState.activeProjectFactoryProposals

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SpatialGlassCard(accentColor = ElectricCyan, modifier = Modifier.fillMaxWidth()) {
                Text("Dry-Run Blueprint Generator (§11)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "Preview proposed specialist agents, cute Ritavino avatars, typed wires, and safety boundaries before anything touches your live Graph.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    label = { Text("Team Mission / Objective") },
                    placeholder = { Text("e.g., Ship offline local-first release with automated QA") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("factory_goal_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "DEV_QA" to "Dev & QA Squad",
                        "GROWTH" to "Content & Growth",
                        "SECURITY" to "Research & Security"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = selectedPreset == key,
                            onClick = { selectedPreset = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Button(
                    onClick = {
                        viewModel.generateFactoryDryRunProposal(goalInput, selectedPreset)
                        goalInput = ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("generate_factory_dryrun_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Dry-Run Blueprint")
                }
            }
        }

        if (proposals.isEmpty()) {
            item {
                SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No Factory dry-run proposals yet.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tap 'Generate Dry-Run Blueprint' above to preview a complete multi-agent squad before approving spawn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(proposals, key = { it.id }) { prop ->
                FactoryProposalCard(
                    prop = prop,
                    reducedMotion = uiState.settings.reducedMotion,
                    onApproveSpawn = { viewModel.approveAndSpawnFactoryProposal(prop.id) },
                    onDiscard = { viewModel.discardFactoryProposal(prop.id) }
                )
            }
        }
    }
}

@Composable
private fun FactoryProposalCard(
    prop: FactoryBlueprintProposal,
    reducedMotion: Boolean,
    onApproveSpawn: () -> Unit,
    onDiscard: () -> Unit
) {
    val accent = when (prop.status) {
        "APPROVED" -> VerifiedMint
        "DISCARDED" -> BiolumCoral
        else -> SolarAmber
    }
    SpatialGlassCard(
        accentColor = accent,
        modifier = Modifier.fillMaxWidth().testTag("factory_proposal_card_${prop.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(prop.goal, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Proposed by: ${prop.ceoName}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }
            LiveStatusBeacon(label = prop.status, tint = accent, reducedMotion = reducedMotion)
        }

        // Proposed Agents Preview with Cute Ritavino Avatars
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            prop.proposedAgents.forEach { pa ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianCanvas.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp).width(126.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AgentSpiritAvatar(
                            species = pa.species,
                            status = AgentStatus.READY,
                            size = 42.dp,
                            reducedMotion = reducedMotion,
                            interactive = false
                        )
                        Text(pa.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(pa.role, style = MaterialTheme.typography.labelSmall, color = ElectricCyan, maxLines = 1)
                    }
                }
            }
        }

        // Proposed Typed Wires
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountTree, null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Proposed Typed Wires:", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
            }
            prop.proposedWires.forEach { w ->
                Text("• $w", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Safety Boundary Guarantee
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = VerifiedMint.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, null, tint = VerifiedMint, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(prop.safetyBoundaryNote, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
            }
        }

        if (prop.status == "DRY_RUN") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onApproveSpawn,
                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = ObsidianCanvas),
                    modifier = Modifier.weight(1f).testTag("approve_spawn_factory_btn_${prop.id}")
                ) {
                    Text("Approve & Spawn", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDiscard,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BiolumCoral),
                    modifier = Modifier.weight(0.6f)
                ) {
                    Text("Discard")
                }
            }
        }
    }
}
