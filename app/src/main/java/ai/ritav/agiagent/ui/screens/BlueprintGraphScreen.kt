package ai.ritav.agiagent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.AgentPort
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.WireFlowDirection
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.ui.coding.ComputerUseAndCodingStudioDialog
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.ecosystem.EcosystemMarketplaceDialog
import ai.ritav.agiagent.ui.graph.CreateSpecialNodeDialog
import ai.ritav.agiagent.ui.graph.FloatingWireInspectorCard
import ai.ritav.agiagent.ui.graph.GraphWireMath
import ai.ritav.agiagent.ui.graph.NodeConfigEditorDialog
import ai.ritav.agiagent.ui.graph.NodeContextActionDialog
import ai.ritav.agiagent.ui.graph.ProMaxBlueprintNodeCard
import ai.ritav.agiagent.ui.graph.ResizableGroupFrameCard
import ai.ritav.agiagent.ui.graph.SelectionBatchActionBar
import ai.ritav.agiagent.ui.graph.WorkflowExecutionInspectorDialog
import ai.ritav.agiagent.ui.graph.WorkflowPortabilityDialog
import ai.ritav.agiagent.ui.knowledge.KnowledgeHubAndTeamDialog
import ai.ritav.agiagent.ui.graph.WorkflowRunTriggerDialog
import ai.ritav.agiagent.ui.integrations.IntegrationsHubDialog
import ai.ritav.agiagent.data.GitHubDeviceOAuth
import ai.ritav.agiagent.ui.models.ModelRegistryAndBudgetsDialog
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CanvasToolMode {
    EDIT_PAN,
    SCISSORS_CUT,
    MARQUEE_SELECT
}

private data class LiveDragWire(
    val sourceNodeId: String,
    val sourcePort: AgentPort,
    val startScreenPx: Offset,
    val currentScreenPx: Offset
)

@Composable
fun BlueprintGraphScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onOpenAgentChat: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val glass = LocalRitavGlass.current

    var panX by remember { mutableFloatStateOf(20f) }
    var panY by remember { mutableFloatStateOf(16f) }
    var zoom by remember { mutableFloatStateOf(0.86f) }
    var canvasSizePx by remember { mutableStateOf(IntSize(1080, 1600)) }

    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var toolMode by remember { mutableStateOf(CanvasToolMode.EDIT_PAN) }
    var snapToGrid by remember { mutableStateOf(true) }

    // Interactive Pro-Max Graph State
    var selectedWireId by remember { mutableStateOf<String?>(null) }
    var contextMenuNodeId by remember { mutableStateOf<String?>(null) }
    var liveDragWire by remember { mutableStateOf<LiveDragWire?>(null) }
    var scissorsTrail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var marqueeStart by remember { mutableStateOf<Offset?>(null) }
    var marqueeCurrent by remember { mutableStateOf<Offset?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }

    var showCreateAgentDialog by remember { mutableStateOf(false) }
    var showCreateSpecialDialog by remember { mutableStateOf(false) }
    var showFactoryDialog by remember { mutableStateOf(false) }
    var showProjectSheet by remember { mutableStateOf(false) }
    var showCloneDialog by remember { mutableStateOf(false) }
    var showBridgeDialog by remember { mutableStateOf(false) }
    var showRunWorkflowDialog by remember { mutableStateOf(false) }
    var showRunInspectorDialog by remember { mutableStateOf(false) }
    var showPortabilityDialog by remember { mutableStateOf(false) }
    var showIntegrationsDialog by remember { mutableStateOf(false) }
    var showModelRegistryDialog by remember { mutableStateOf(false) }
    var showKnowledgeHubDialog by remember { mutableStateOf(false) }
    var showCodingSandboxDialog by remember { mutableStateOf(false) }
    var showMarketplaceDialog by remember { mutableStateOf(false) }
    var configEditorNodeId by remember { mutableStateOf<String?>(null) }

    val activeProject = uiState.activeProject
    val agents = remember(uiState.activeProjectAgents, searchQuery) {
        if (searchQuery.isBlank()) uiState.activeProjectAgents
        else uiState.activeProjectAgents.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.role.contains(searchQuery, ignoreCase = true)
        }
    }
    val wires = uiState.activeProjectWires
    val frames = uiState.activeProjectFrames
    val selectedWire = remember(wires, selectedWireId) {
        wires.firstOrNull { it.id == selectedWireId }
    }
    val contextMenuNode = remember(agents, contextMenuNodeId) {
        agents.firstOrNull { it.id == contextMenuNodeId }
    }
    val connectedPortIds = remember(wires) {
        buildSet {
            wires.forEach { w ->
                add("${w.sourceNodeId}:${w.sourcePortId}")
                add("${w.targetNodeId}:${w.targetPortId}")
            }
        }
    }

    // Magnetic Snap Target during Live Drag-to-Wire
    val magneticSnap = remember(liveDragWire, agents, panX, panY, zoom, density.density) {
        liveDragWire?.let { drag ->
            GraphWireMath.findMagneticSnapTarget(
                pointerScreenPx = drag.currentScreenPx,
                sourceNodeId = drag.sourceNodeId,
                sourcePortType = drag.sourcePort.type,
                agents = agents,
                panPx = Offset(panX, panY),
                zoom = zoom,
                density = density.density
            )
        }
    }

    val activeWirePackets = uiState.activeWirePackets
    val workflowRuns = uiState.activeProjectWorkflowRuns
    val workflowCheckpoints = uiState.activeProjectWorkflowCheckpoints
    val configEditorNode = remember(agents, configEditorNodeId) {
        agents.firstOrNull { it.id == configEditorNodeId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pro-Max Floating Translucent Command Bar
        Surface(
            color = glass.dockFill,
            border = BorderStroke(1.dp, glass.dockBorder),
            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
            shadowElevation = if (glass.isDark) 10.dp else 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showProjectSheet = true }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                            .testTag("project_switcher_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    (if (activeProject?.isLocalOnly == true) VerifiedMint else ElectricCyan).copy(alpha = 0.14f)
                                )
                                .border(
                                    1.dp,
                                    (if (activeProject?.isLocalOnly == true) VerifiedMint else ElectricCyan).copy(alpha = 0.45f),
                                    RoundedCornerShape(11.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (activeProject?.isLocalOnly == true) Icons.Default.Lock else Icons.Default.FolderOpen,
                                contentDescription = "Active Project",
                                tint = if (activeProject?.isLocalOnly == true) VerifiedMint else ElectricCyan,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = activeProject?.name ?: strings.appTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            LiveStatusBeacon(
                                label = when (toolMode) {
                                    CanvasToolMode.SCISSORS_CUT -> "SCISSORS MODE • Swipe wire to cut"
                                    CanvasToolMode.MARQUEE_SELECT -> "MARQUEE MODE • Drag box to select"
                                    CanvasToolMode.EDIT_PAN -> if (activeProject?.isLocalOnly == true) {
                                        "LOCAL-ONLY • ${agents.size} nodes • ${wires.size} wires"
                                    } else {
                                        "ON-DEVICE • ${agents.size} nodes • ${wires.size} wires"
                                    }
                                },
                                tint = when (toolMode) {
                                    CanvasToolMode.SCISSORS_CUT -> BiolumCoral
                                    CanvasToolMode.MARQUEE_SELECT -> SolarAmber
                                    CanvasToolMode.EDIT_PAN -> if (activeProject?.isLocalOnly == true) VerifiedMint else ElectricCyan
                                },
                                reducedMotion = uiState.settings.reducedMotion
                            )
                        }
                    }

                    // Emergency Stop Kill Switch (Blueprint §38)
                    FilledTonalButton(
                        onClick = { viewModel.triggerEmergencyStop() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (uiState.emergencyStopActive) BiolumCoral else BiolumCoral.copy(alpha = 0.16f),
                            contentColor = if (uiState.emergencyStopActive) Color.White else BiolumCoral
                        ),
                        border = BorderStroke(1.dp, BiolumCoral.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("emergency_stop_button")
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = strings.emergencyStop, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (uiState.emergencyStopActive) "RESUME" else strings.emergencyStop,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                // Pro-Max Blueprint Tool Ribbon: Run Graph, Traces, Scissors, Marquee, Snap, Factory, Auto-Layout, Fit, Clone, Bridge, Undo/Redo, Search
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            if (uiState.isWorkflowRunning) {
                                viewModel.cancelActiveWorkflow()
                            } else {
                                showRunWorkflowDialog = true
                            }
                        },
                        label = {
                            Text(
                                if (uiState.isWorkflowRunning) "Stop Run" else "Run Graph",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (uiState.isWorkflowRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                null,
                                modifier = Modifier.size(16.dp),
                                tint = if (uiState.isWorkflowRunning) Color.White else Color.Black
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (uiState.isWorkflowRunning) BiolumCoral else VerifiedMint,
                            labelColor = if (uiState.isWorkflowRunning) Color.White else Color.Black
                        ),
                        modifier = Modifier.testTag("run_workflow_chip")
                    )

                    AssistChip(
                        onClick = { showRunInspectorDialog = true },
                        label = {
                            Text(
                                if (workflowCheckpoints.isNotEmpty()) "Runs (${workflowRuns.size}) • CP"
                                else "Runs (${workflowRuns.size})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Timeline,
                                null,
                                modifier = Modifier.size(15.dp),
                                tint = if (workflowCheckpoints.isNotEmpty()) SolarAmber else ElectricCyan
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = (if (workflowCheckpoints.isNotEmpty()) SolarAmber else ElectricCyan).copy(alpha = 0.14f),
                            labelColor = if (workflowCheckpoints.isNotEmpty()) SolarAmber else ElectricCyan
                        ),
                        modifier = Modifier.testTag("workflow_runs_chip")
                    )

                    AssistChip(
                        onClick = { showPortabilityDialog = true },
                        label = {
                            Text(
                                "JSON",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.ImportExport, null, modifier = Modifier.size(15.dp), tint = VerifiedMint)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = VerifiedMint.copy(alpha = 0.13f),
                            labelColor = VerifiedMint
                        ),
                        modifier = Modifier.testTag("workflow_portability_chip")
                    )

                    AssistChip(
                        onClick = { showIntegrationsDialog = true },
                        label = {
                            Text(
                                "APIs (${uiState.activeProjectIntegrations.size})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Api, null, modifier = Modifier.size(15.dp), tint = ElectricCyan)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ElectricCyan.copy(alpha = 0.14f),
                            labelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("integrations_hub_chip")
                    )

                    AssistChip(
                        onClick = { showModelRegistryDialog = true },
                        label = {
                            Text(
                                "Models",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Memory, null, modifier = Modifier.size(15.dp), tint = SolarAmber)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = SolarAmber.copy(alpha = 0.14f),
                            labelColor = SolarAmber
                        ),
                        modifier = Modifier.testTag("model_registry_chip")
                    )

                    AssistChip(
                        onClick = { showKnowledgeHubDialog = true },
                        label = {
                            Text(
                                "Knowledge (${uiState.activeProjectKnowledgeDocs.size})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.AutoStories, null, modifier = Modifier.size(15.dp), tint = VerifiedMint)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = VerifiedMint.copy(alpha = 0.14f),
                            labelColor = VerifiedMint
                        ),
                        modifier = Modifier.testTag("knowledge_hub_chip")
                    )

                    AssistChip(
                        onClick = { showCodingSandboxDialog = true },
                        label = {
                            Text(
                                "Sandbox",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Terminal, null, modifier = Modifier.size(15.dp), tint = ElectricCyan)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ElectricCyan.copy(alpha = 0.14f),
                            labelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("coding_sandbox_chip")
                    )

                    AssistChip(
                        onClick = { showMarketplaceDialog = true },
                        label = {
                            Text(
                                "Marketplace",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Extension, null, modifier = Modifier.size(15.dp), tint = SolarAmber)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = SolarAmber.copy(alpha = 0.14f),
                            labelColor = SolarAmber
                        ),
                        modifier = Modifier.testTag("marketplace_chip")
                    )

                    AssistChip(
                        onClick = {
                            toolMode = if (toolMode == CanvasToolMode.SCISSORS_CUT) CanvasToolMode.EDIT_PAN else CanvasToolMode.SCISSORS_CUT
                            selectedWireId = null
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        label = {
                            Text(
                                if (toolMode == CanvasToolMode.SCISSORS_CUT) "Cutting ON" else "Cut Wire",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.ContentCut,
                                null,
                                modifier = Modifier.size(15.dp),
                                tint = if (toolMode == CanvasToolMode.SCISSORS_CUT) Color.White else BiolumCoral
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (toolMode == CanvasToolMode.SCISSORS_CUT) BiolumCoral else BiolumCoral.copy(alpha = 0.14f),
                            labelColor = if (toolMode == CanvasToolMode.SCISSORS_CUT) Color.White else BiolumCoral
                        ),
                        modifier = Modifier.testTag("scissors_mode_chip")
                    )

                    AssistChip(
                        onClick = {
                            toolMode = if (toolMode == CanvasToolMode.MARQUEE_SELECT) CanvasToolMode.EDIT_PAN else CanvasToolMode.MARQUEE_SELECT
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        label = {
                            Text(
                                if (toolMode == CanvasToolMode.MARQUEE_SELECT) "Box Select ON" else "Marquee",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.SelectAll,
                                null,
                                modifier = Modifier.size(15.dp),
                                tint = if (toolMode == CanvasToolMode.MARQUEE_SELECT) Color.Black else ElectricCyan
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (toolMode == CanvasToolMode.MARQUEE_SELECT) SolarAmber else ElectricCyan.copy(alpha = 0.12f),
                            labelColor = if (toolMode == CanvasToolMode.MARQUEE_SELECT) Color.Black else ElectricCyan
                        ),
                        modifier = Modifier.testTag("marquee_mode_chip")
                    )

                    AssistChip(
                        onClick = { snapToGrid = !snapToGrid },
                        label = { Text(if (snapToGrid) "Snap ON" else "Snap", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.GridOn,
                                null,
                                modifier = Modifier.size(15.dp),
                                tint = if (snapToGrid) VerifiedMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (snapToGrid) VerifiedMint.copy(alpha = 0.14f) else Color.Transparent
                        ),
                        modifier = Modifier.testTag("snap_grid_chip")
                    )

                    AssistChip(
                        onClick = { showFactoryDialog = true },
                        label = { Text(strings.agentFactory, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp), tint = SolarAmber) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = SolarAmber.copy(alpha = 0.14f)),
                        modifier = Modifier.testTag("ceo_factory_chip")
                    )

                    AssistChip(
                        onClick = { viewModel.autoLayoutActiveGraph() },
                        label = { Text(strings.autoLayout, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("auto_layout_chip")
                    )

                    AssistChip(
                        onClick = {
                            panX = 20f
                            panY = 16f
                            zoom = 0.86f
                        },
                        label = { Text(strings.fitGraph, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null, modifier = Modifier.size(15.dp)) }
                    )

                    AssistChip(
                        onClick = { showCloneDialog = true },
                        label = { Text(strings.cloneProject, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(15.dp)) }
                    )

                    AssistChip(
                        onClick = { showBridgeDialog = true },
                        label = { Text("Bridge (${uiState.workspace.bridges.size})", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.Link, null, modifier = Modifier.size(15.dp)) }
                    )

                    IconButton(onClick = { viewModel.undo() }, enabled = uiState.canUndo, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = uiState.canRedo, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "Search Graph", modifier = Modifier.size(18.dp))
                    }
                }

                if (showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchNodes) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("graph_search_input")
                    )
                }
            }
        }

        // Main Interactive Pro-Max Blueprint Canvas
        val panModifier = when (toolMode) {
            CanvasToolMode.EDIT_PAN -> Modifier
                .pointerInput(agents, wires, panX, panY, zoom) {
                    detectTapGestures(
                        onTap = { tapPx ->
                            // Hit-test Bezier wires (26dp generous touch radius)
                            val thresholdPx = 26f * density.density
                            var bestWireId: String? = null
                            var bestDist = thresholdPx
                            val agentMap = agents.associateBy { it.id }
                            for (wire in wires) {
                                val src = agentMap[wire.sourceNodeId] ?: continue
                                val dst = agentMap[wire.targetNodeId] ?: continue
                                val p0 = GraphWireMath.worldDpToScreenPx(
                                    GraphWireMath.portWorldAnchorByIdDp(src, wire.sourcePortId, isInput = false),
                                    Offset(panX, panY),
                                    zoom,
                                    density.density
                                )
                                val p3 = GraphWireMath.worldDpToScreenPx(
                                    GraphWireMath.portWorldAnchorByIdDp(dst, wire.targetPortId, isInput = true),
                                    Offset(panX, panY),
                                    zoom,
                                    density.density
                                )
                                val dist = GraphWireMath.distanceToCubicPx(tapPx, GraphWireMath.buildWireCubic(p0, p3))
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestWireId = wire.id
                                }
                            }
                            if (bestWireId != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedWireId = bestWireId
                                fabExpanded = false
                            } else {
                                selectedWireId = null
                                fabExpanded = false
                                viewModel.clearSelection()
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.45f, 1.85f)
                        panX += pan.x
                        panY += pan.y
                    }
                }

            CanvasToolMode.SCISSORS_CUT -> Modifier.pointerInput(agents, wires, panX, panY, zoom) {
                detectDragGestures(
                    onDragStart = { start ->
                        scissorsTrail = listOf(start)
                    },
                    onDragEnd = {
                        if (scissorsTrail.size >= 2) {
                            val agentMap = agents.associateBy { it.id }
                            val slicedIds = mutableSetOf<String>()
                            for (wire in wires) {
                                val src = agentMap[wire.sourceNodeId] ?: continue
                                val dst = agentMap[wire.targetNodeId] ?: continue
                                val p0 = GraphWireMath.worldDpToScreenPx(
                                    GraphWireMath.portWorldAnchorByIdDp(src, wire.sourcePortId, isInput = false),
                                    Offset(panX, panY),
                                    zoom,
                                    density.density
                                )
                                val p3 = GraphWireMath.worldDpToScreenPx(
                                    GraphWireMath.portWorldAnchorByIdDp(dst, wire.targetPortId, isInput = true),
                                    Offset(panX, panY),
                                    zoom,
                                    density.density
                                )
                                val cubic = GraphWireMath.buildWireCubic(p0, p3)
                                for (i in 0 until scissorsTrail.lastIndex) {
                                    if (GraphWireMath.segmentIntersectsCubic(scissorsTrail[i], scissorsTrail[i + 1], cubic)) {
                                        slicedIds.add(wire.id)
                                        break
                                    }
                                }
                            }
                            if (slicedIds.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.deleteWires(slicedIds)
                                if (selectedWireId in slicedIds) selectedWireId = null
                            }
                        }
                        scissorsTrail = emptyList()
                    },
                    onDragCancel = { scissorsTrail = emptyList() },
                    onDrag = { change, _ ->
                        change.consume()
                        scissorsTrail = (scissorsTrail + change.position).takeLast(36)
                    }
                )
            }

            CanvasToolMode.MARQUEE_SELECT -> Modifier.pointerInput(agents, panX, panY, zoom) {
                detectDragGestures(
                    onDragStart = { start ->
                        marqueeStart = start
                        marqueeCurrent = start
                    },
                    onDragEnd = {
                        val s = marqueeStart
                        val e = marqueeCurrent
                        if (s != null && e != null) {
                            val box = Rect(
                                left = min(s.x, e.x),
                                top = min(s.y, e.y),
                                right = max(s.x, e.x),
                                bottom = max(s.y, e.y)
                            )
                            val hitIds = agents.filter { ag ->
                                GraphWireMath.nodeRectScreenPx(ag, Offset(panX, panY), zoom, density.density).overlaps(box)
                            }.map { it.id }.toSet()
                            viewModel.selectNodesInSet(hitIds)
                            if (hitIds.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                toolMode = CanvasToolMode.EDIT_PAN
                            }
                        }
                        marqueeStart = null
                        marqueeCurrent = null
                    },
                    onDragCancel = {
                        marqueeStart = null
                        marqueeCurrent = null
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        marqueeCurrent = change.position
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(Color.Transparent)
                .onSizeChanged { canvasSizePx = it }
                .then(panModifier)
                .testTag("blueprint_graph_canvas")
        ) {
            val gridMinorColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)
            val gridMajorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)

            // 1. Resizable Group Frames (Background Layer)
            frames.forEach { frame ->
                val fx = (frame.x * density.density * zoom + panX).roundToInt()
                val fy = (frame.y * density.density * zoom + panY).roundToInt()
                ResizableGroupFrameCard(
                    frame = frame,
                    zoom = zoom,
                    density = density.density,
                    modifier = Modifier.offset { IntOffset(fx, fy) },
                    onMoveFrame = { dx, dy -> viewModel.moveGroupFrame(frame.id, dx, dy) },
                    onMoveEnd = { viewModel.persistCurrentGraphPositions() },
                    onResizeFrame = { dw, dh -> viewModel.resizeGroupFrame(frame.id, dw, dh) },
                    onDeleteFrame = { viewModel.deleteGroupFrame(frame.id) }
                )
            }

            // 2. Architectural Blueprint Grid + Animated Typed Bezier Wires + Live Rubber-Band Drag Wire + Scissors Trail + Marquee Box
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 44f * zoom
                val majorEvery = 4
                val offsetX = ((panX % step) + step) % step
                val offsetY = ((panY % step) + step) % step

                var idx = 0
                var x = offsetX
                while (x < size.width) {
                    drawLine(
                        color = if (idx % majorEvery == 0) gridMajorColor else gridMinorColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = if (idx % majorEvery == 0) 1.4f else 0.75f
                    )
                    x += step
                    idx++
                }
                idx = 0
                var y = offsetY
                while (y < size.height) {
                    drawLine(
                        color = if (idx % majorEvery == 0) gridMajorColor else gridMinorColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (idx % majorEvery == 0) 1.4f else 0.75f
                    )
                    y += step
                    idx++
                }

                // Draw Typed Bezier Wires anchored accurately to Port Sockets
                val agentMap = agents.associateBy { it.id }
                wires.forEach { wire ->
                    val src = agentMap[wire.sourceNodeId] ?: return@forEach
                    val dst = agentMap[wire.targetNodeId] ?: return@forEach
                    val startPt = GraphWireMath.worldDpToScreenPx(
                        GraphWireMath.portWorldAnchorByIdDp(src, wire.sourcePortId, isInput = false),
                        Offset(panX, panY),
                        zoom,
                        density.density
                    )
                    val endPt = GraphWireMath.worldDpToScreenPx(
                        GraphWireMath.portWorldAnchorByIdDp(dst, wire.targetPortId, isInput = true),
                        Offset(panX, panY),
                        zoom,
                        density.density
                    )
                    val cubic = GraphWireMath.buildWireCubic(startPt, endPt)
                    val isSelectedWire = wire.id == selectedWireId
                    val wireColor = Color(wire.portType.colorHex)

                    val path = Path().apply {
                        moveTo(cubic.p0.x, cubic.p0.y)
                        cubicTo(cubic.c1.x, cubic.c1.y, cubic.c2.x, cubic.c2.y, cubic.p3.x, cubic.p3.y)
                    }

                    val activePacket = activeWirePackets[wire.id]
                    val isCarryingData = activePacket != null
                    val effectiveWireColor = when {
                        isSelectedWire -> Color.White
                        activePacket?.direction == WireFlowDirection.REVERSE -> SolarAmber
                        isCarryingData -> VerifiedMint
                        else -> wireColor
                    }

                    // Outer luminous aura glow (intensifies strictly when real data is crossing this wire)
                    drawPath(
                        path = path,
                        color = effectiveWireColor.copy(alpha = when {
                            isCarryingData -> 0.52f
                            isSelectedWire -> 0.45f
                            else -> 0.14f
                        }),
                        style = Stroke(width = (if (isCarryingData || isSelectedWire) 14f else 7.5f) * zoom, cap = StrokeCap.Round)
                    )
                    // Main crisp wire stroke
                    drawPath(
                        path = path,
                        color = effectiveWireColor,
                        style = Stroke(width = (if (isCarryingData || isSelectedWire) 4.0f else 2.6f) * zoom, cap = StrokeCap.Round)
                    )

                    // Directional Arrowhead(s): Forward at t=0.58; if bidirectional, Reverse return arrowhead at t=0.42!
                    val arrowLen = 9f * zoom
                    val arrowWing = 5.5f * zoom
                    val fwdT = if (wire.isBidirectional) 0.58f else 0.50f
                    val fwdPt = GraphWireMath.samplePoint(cubic, fwdT)
                    val fwdTan = GraphWireMath.sampleTangent(cubic, fwdT)
                    val fwdPerp = Offset(-fwdTan.y, fwdTan.x)
                    val fwdTip = Offset(fwdPt.x + fwdTan.x * arrowLen * 0.6f, fwdPt.y + fwdTan.y * arrowLen * 0.6f)
                    val fwdL = Offset(fwdPt.x - fwdTan.x * arrowLen * 0.4f + fwdPerp.x * arrowWing, fwdPt.y - fwdTan.y * arrowLen * 0.4f + fwdPerp.y * arrowWing)
                    val fwdR = Offset(fwdPt.x - fwdTan.x * arrowLen * 0.4f - fwdPerp.x * arrowWing, fwdPt.y - fwdTan.y * arrowLen * 0.4f - fwdPerp.y * arrowWing)
                    drawLine(effectiveWireColor, fwdL, fwdTip, strokeWidth = 2.4f * zoom, cap = StrokeCap.Round)
                    drawLine(effectiveWireColor, fwdR, fwdTip, strokeWidth = 2.4f * zoom, cap = StrokeCap.Round)

                    if (wire.isBidirectional) {
                        val revPt = GraphWireMath.samplePoint(cubic, 0.42f)
                        val revTan = GraphWireMath.sampleTangent(cubic, 0.42f)
                        val revPerp = Offset(-revTan.y, revTan.x)
                        val revColor = if (activePacket?.direction == WireFlowDirection.REVERSE) SolarAmber else effectiveWireColor.copy(alpha = 0.78f)
                        val revTip = Offset(revPt.x - revTan.x * arrowLen * 0.6f, revPt.y - revTan.y * arrowLen * 0.6f)
                        val revL = Offset(revPt.x + revTan.x * arrowLen * 0.4f + revPerp.x * arrowWing, revPt.y + revTan.y * arrowLen * 0.4f + revPerp.y * arrowWing)
                        val revR = Offset(revPt.x + revTan.x * arrowLen * 0.4f - revPerp.x * arrowWing, revPt.y + revTan.y * arrowLen * 0.4f - revPerp.y * arrowWing)
                        drawLine(revColor, revL, revTip, strokeWidth = 2.2f * zoom, cap = StrokeCap.Round)
                        drawLine(revColor, revR, revTip, strokeWidth = 2.2f * zoom, cap = StrokeCap.Round)
                    }

                    // REAL Event-Driven Packet Animation ONLY on the exact wire actively carrying data,
                    // traveling strictly in the true direction (FORWARD: 0->1, REVERSE: 1->0). Zero idle animation!
                    if (activePacket != null) {
                        val travelT = if (activePacket.direction == WireFlowDirection.FORWARD) {
                            activePacket.progress.coerceIn(0f, 1f)
                        } else {
                            (1f - activePacket.progress).coerceIn(0f, 1f)
                        }
                        val packetTint = if (activePacket.direction == WireFlowDirection.REVERSE) SolarAmber else VerifiedMint
                        val pulsePt = GraphWireMath.samplePoint(cubic, travelT)
                        drawCircle(packetTint.copy(alpha = 0.36f), radius = 15.5f * zoom, center = pulsePt)
                        drawCircle(packetTint.copy(alpha = 0.78f), radius = 8.5f * zoom, center = pulsePt)
                        drawCircle(Color.White, radius = 4.2f * zoom, center = pulsePt)
                    }

                    // Socket endpoints
                    drawCircle(effectiveWireColor, radius = 4.2f * zoom, center = startPt)
                    drawCircle(effectiveWireColor, radius = 4.2f * zoom, center = endPt)
                }

                // Live Rubber-Band Drag-to-Wire Preview + Magnetic Snap Halo!
                liveDragWire?.let { drag ->
                    val targetPt = magneticSnap?.screenAnchor ?: drag.currentScreenPx
                    val previewColor = when {
                        magneticSnap == null -> Color(drag.sourcePort.type.colorHex)
                        magneticSnap.isCompatible -> VerifiedMint
                        else -> BiolumCoral
                    }
                    val cubic = GraphWireMath.buildWireCubic(drag.startScreenPx, targetPt)
                    val path = Path().apply {
                        moveTo(cubic.p0.x, cubic.p0.y)
                        cubicTo(cubic.c1.x, cubic.c1.y, cubic.c2.x, cubic.c2.y, cubic.p3.x, cubic.p3.y)
                    }
                    drawPath(
                        path = path,
                        color = previewColor.copy(alpha = 0.35f),
                        style = Stroke(width = 11f * zoom, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = path,
                        color = previewColor,
                        style = Stroke(
                            width = 3.4f * zoom,
                            cap = StrokeCap.Round,
                            pathEffect = if (magneticSnap?.isCompatible == true) null else PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                        )
                    )
                    drawCircle(previewColor.copy(alpha = 0.32f), radius = 16f * zoom, center = targetPt)
                    drawCircle(Color.White, radius = 5.5f * zoom, center = targetPt)
                }

                // Glowing Coral Laser Trail in Scissors Cut Mode
                if (scissorsTrail.size >= 2) {
                    val slashPath = Path().apply {
                        moveTo(scissorsTrail.first().x, scissorsTrail.first().y)
                        for (i in 1 until scissorsTrail.size) {
                            lineTo(scissorsTrail[i].x, scissorsTrail[i].y)
                        }
                    }
                    drawPath(
                        path = slashPath,
                        color = BiolumCoral.copy(alpha = 0.38f),
                        style = Stroke(width = 14f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = slashPath,
                        color = Color.White,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )
                }

                // Luminous Translucent Marquee Box Selection Overlay
                val mStart = marqueeStart
                val mCurr = marqueeCurrent
                if (mStart != null && mCurr != null) {
                    val left = min(mStart.x, mCurr.x)
                    val top = min(mStart.y, mCurr.y)
                    val width = max(mStart.x, mCurr.x) - left
                    val height = max(mStart.y, mCurr.y) - top
                    drawRect(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        topLeft = Offset(left, top),
                        size = Size(width, height)
                    )
                    drawRect(
                        color = ElectricCyan,
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                    )
                }
            }

            // 3. Draggable Pro-Max Blueprint Nodes
            val activePortType = liveDragWire?.sourcePort?.type ?: uiState.pendingWireStart?.portType
            val activeSourceNodeId = liveDragWire?.sourceNodeId ?: uiState.pendingWireStart?.sourceNodeId

            agents.forEach { agent ->
                val screenX = (agent.x * density.density * zoom + panX).roundToInt()
                val screenY = (agent.y * density.density * zoom + panY).roundToInt()
                val isSelected = agent.id in uiState.selectedNodeIds
                val snapForThisNode = magneticSnap?.takeIf { it.targetNode.id == agent.id }

                ProMaxBlueprintNodeCard(
                    agent = agent,
                    isSelected = isSelected,
                    connectedPortIds = connectedPortIds,
                    reducedMotion = uiState.settings.reducedMotion,
                    activeDragPortType = activePortType,
                    activeDragSourceNodeId = activeSourceNodeId,
                    snappedPortId = snapForThisNode?.targetPort?.id,
                    snappedCompatible = snapForThisNode?.isCompatible ?: false,
                    modifier = Modifier
                        .offset { IntOffset(screenX, screenY) }
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        }
                        .pointerInput(agent.id, zoom, snapToGrid, toolMode) {
                            if (toolMode == CanvasToolMode.EDIT_PAN) {
                                detectDragGestures(
                                    onDragEnd = { viewModel.persistCurrentGraphPositions() }
                                ) { change, dragAmount ->
                                    change.consume()
                                    viewModel.moveAgentNode(
                                        agentId = agent.id,
                                        dx = dragAmount.x / (density.density * zoom),
                                        dy = dragAmount.y / (density.density * zoom),
                                        snapToGrid = snapToGrid
                                    )
                                }
                            }
                        },
                    onSelect = {
                        selectedWireId = null
                        viewModel.toggleSelectNode(agent.id, multiSelect = toolMode == CanvasToolMode.MARQUEE_SELECT)
                    },
                    onOpenContextMenu = { contextMenuNodeId = agent.id },
                    onOpenChat = { onOpenAgentChat(agent.id) },
                    onTogglePause = { viewModel.toggleAgentPause(agent.id) },
                    onPortTap = { port -> viewModel.beginWireFromPort(agent.id, port) },
                    onStartWireDrag = { outPort ->
                        val anchorScreen = GraphWireMath.worldDpToScreenPx(
                            GraphWireMath.portWorldAnchorDp(agent, outPort),
                            Offset(panX, panY),
                            zoom,
                            density.density
                        )
                        liveDragWire = LiveDragWire(
                            sourceNodeId = agent.id,
                            sourcePort = outPort,
                            startScreenPx = anchorScreen,
                            currentScreenPx = anchorScreen
                        )
                    },
                    onUpdateWireDragDelta = { deltaLocal ->
                        liveDragWire = liveDragWire?.let { cur ->
                            cur.copy(currentScreenPx = cur.currentScreenPx + Offset(deltaLocal.x * zoom, deltaLocal.y * zoom))
                        }
                    },
                    onEndWireDrag = {
                        val drag = liveDragWire
                        val snap = magneticSnap
                        if (drag != null && snap != null) {
                            val ok = viewModel.connectPorts(
                                sourceNodeId = drag.sourceNodeId,
                                sourcePortId = drag.sourcePort.id,
                                sourcePortType = drag.sourcePort.type,
                                targetNodeId = snap.targetNode.id,
                                targetPortId = snap.targetPort.id,
                                targetPortType = snap.targetPort.type
                            )
                            if (ok) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        liveDragWire = null
                    }
                )
            }

            // 4. Floating Wire Inspector Card (Top Overlay when a wire is tapped)
            androidx.compose.animation.AnimatedVisibility(
                visible = selectedWire != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                selectedWire?.let { wire ->
                    val srcName = agents.firstOrNull { it.id == wire.sourceNodeId }?.name ?: "Source"
                    val dstName = agents.firstOrNull { it.id == wire.targetNodeId }?.name ?: "Target"
                    FloatingWireInspectorCard(
                        wire = wire,
                        sourceName = srcName,
                        targetName = dstName,
                        onUpdateWire = { lbl, filter, bidir -> viewModel.updateWire(wire.id, lbl, filter, bidir) },
                        onDisconnectWire = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.deleteWire(wire.id)
                            selectedWireId = null
                        },
                        onDismiss = { selectedWireId = null }
                    )
                }
            }

            // 5. Floating Selection Batch Action Bar (Top Overlay when 2+ nodes selected)
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.selectedNodeIds.size >= 2 && selectedWire == null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                SelectionBatchActionBar(
                    selectedCount = uiState.selectedNodeIds.size,
                    onAlign = { viewModel.alignSelectedNodes(it) },
                    onGroupIntoFrame = { viewModel.createGroupFrameForNodes(uiState.selectedNodeIds) },
                    onDuplicate = { viewModel.duplicateNodes(uiState.selectedNodeIds) },
                    onCloneToProject = { showCloneDialog = true },
                    onDeleteSelected = { viewModel.deleteNodes(uiState.selectedNodeIds) },
                    onClearSelection = { viewModel.clearSelection() }
                )
            }

            // 6. Interactive Tap-to-Jump Minimap with Live Viewport Box (Bottom-Start)
            val worldMaxX = remember(agents) { (agents.maxOfOrNull { it.x } ?: 600f) + 340f }
            val worldMaxY = remember(agents) { (agents.maxOfOrNull { it.y } ?: 800f) + 280f }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .size(width = 128.dp, height = 88.dp)
                    .pointerInput(worldMaxX, worldMaxY, zoom, canvasSizePx) {
                        detectTapGestures { tapOffset ->
                            val targetWorldX = (tapOffset.x / size.width.toFloat()) * worldMaxX
                            val targetWorldY = (tapOffset.y / size.height.toFloat()) * worldMaxY
                            panX = (canvasSizePx.width / 2f) - targetWorldX * density.density * zoom
                            panY = (canvasSizePx.height / 2f) - targetWorldY * density.density * zoom
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    .testTag("blueprint_minimap"),
                shape = RoundedCornerShape(16.dp),
                color = glass.dockFill,
                border = BorderStroke(1.dp, glass.dockBorder),
                shadowElevation = 8.dp
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Mini frames
                        frames.forEach { fr ->
                            val fx = (fr.x / worldMaxX) * size.width
                            val fy = (fr.y / worldMaxY) * size.height
                            val fw = (fr.width / worldMaxX) * size.width
                            val fh = (fr.height / worldMaxY) * size.height
                            drawRect(
                                color = Color(fr.accentHex).copy(alpha = 0.22f),
                                topLeft = Offset(fx, fy),
                                size = Size(fw.coerceAtLeast(6f), fh.coerceAtLeast(6f))
                            )
                        }
                        // Mini nodes
                        agents.forEach { ag ->
                            val mx = ((ag.x + 120f) / worldMaxX) * size.width
                            val my = ((ag.y + 90f) / worldMaxY) * size.height
                            drawCircle(
                                color = Color(ag.species.accentHex),
                                radius = if (ag.id in uiState.selectedNodeIds) 4.6f else 3.2f,
                                center = Offset(mx.coerceIn(4f, size.width - 4f), my.coerceIn(4f, size.height - 4f))
                            )
                        }
                        // Live Viewport Indicator Box
                        val viewTopLeftWorld = GraphWireMath.screenPxToWorldDp(Offset.Zero, Offset(panX, panY), zoom, density.density)
                        val viewBotRightWorld = GraphWireMath.screenPxToWorldDp(
                            Offset(canvasSizePx.width.toFloat(), canvasSizePx.height.toFloat()),
                            Offset(panX, panY),
                            zoom,
                            density.density
                        )
                        val vx = ((viewTopLeftWorld.x / worldMaxX) * size.width).coerceIn(0f, size.width)
                        val vy = ((viewTopLeftWorld.y / worldMaxY) * size.height).coerceIn(0f, size.height)
                        val vw = (((viewBotRightWorld.x - viewTopLeftWorld.x) / worldMaxX) * size.width).coerceIn(10f, size.width)
                        val vh = (((viewBotRightWorld.y - viewTopLeftWorld.y) / worldMaxY) * size.height).coerceIn(10f, size.height)
                        drawRect(
                            color = ElectricCyan.copy(alpha = 0.85f),
                            topLeft = Offset(vx, vy),
                            size = Size(vw, vh),
                            style = Stroke(width = 1.5f)
                        )
                    }
                    Text(
                        text = "MAP ${(zoom * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }

            // 7. Bottom-End Zoom Pill + Expandable Quick-Add FAB
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = fabExpanded) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                showCreateSpecialDialog = true
                            },
                            containerColor = glass.dockFill,
                            contentColor = SolarAmber,
                            shape = RoundedCornerShape(16.dp),
                            icon = { Icon(Icons.Default.DashboardCustomize, null, modifier = Modifier.size(18.dp)) },
                            text = { Text("Node / Frame", style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("add_special_node_fab")
                        )
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                showCreateAgentDialog = true
                            },
                            containerColor = glass.dockFill,
                            contentColor = ElectricCyan,
                            shape = RoundedCornerShape(16.dp),
                            icon = { Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(18.dp)) },
                            text = { Text(strings.addAgent, style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("add_new_agent_option_fab")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Compact Spatial Glass Zoom Controls (- / +)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = glass.dockFill,
                        border = BorderStroke(1.dp, glass.dockBorder),
                        shadowElevation = 6.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { zoom = (zoom - 0.14f).coerceIn(0.45f, 1.85f) },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { zoom = (zoom + 0.14f).coerceIn(0.45f, 1.85f) },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    FloatingActionButton(
                        onClick = { fabExpanded = !fabExpanded },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("add_agent_fab")
                    ) {
                        Icon(
                            imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                            contentDescription = strings.addAgent
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs & Context Action Sheets ---

    contextMenuNode?.let { node ->
        val wireCount = wires.count { it.sourceNodeId == node.id || it.targetNodeId == node.id }
        val upstreamWire = wires.firstOrNull { it.targetNodeId == node.id && it.isBidirectional }
        val upstreamNode = upstreamWire?.let { w -> agents.firstOrNull { it.id == w.sourceNodeId } }
        NodeContextActionDialog(
            node = node,
            connectedWireCount = wireCount,
            hasUpstreamSupervisor = upstreamNode != null,
            upstreamSupervisorName = upstreamNode?.name,
            onOpenChat = { onOpenAgentChat(node.id) },
            onQuickConnect = {
                node.outputPorts.firstOrNull()?.let { viewModel.beginWireFromPort(node.id, it) }
            },
            onAssignTask = { taskTitle -> viewModel.assignQuickTaskToAgent(node.id, taskTitle) },
            onReturnReviewToUpstream = { summary -> viewModel.sendReturnReviewToUpstream(node.id, summary) },
            onConfigureNode = { configEditorNodeId = node.id },
            onDuplicate = { viewModel.duplicateNodes(setOf(node.id)) },
            onGroupIntoFrame = { viewModel.createGroupFrameForNodes(setOf(node.id), "${node.name} Pod") },
            onCloneToProject = {
                viewModel.selectNodesInSet(setOf(node.id))
                showCloneDialog = true
            },
            onTogglePause = { viewModel.toggleAgentPause(node.id) },
            onSetSleepMinutes = { mins -> viewModel.setAgentSleepTimer(node.id, mins) },
            onDisconnectAllWires = { viewModel.disconnectAllWiresForNode(node.id) },
            onDelete = { viewModel.deleteAgent(node.id) },
            onDismiss = { contextMenuNodeId = null }
        )
    }

    configEditorNode?.let { node ->
        NodeConfigEditorDialog(
            node = node,
            savedIntegrations = uiState.activeProjectIntegrations,
            onSaveConfig = { cfg -> viewModel.updateNodeConfig(node.id, cfg) },
            onDismiss = { configEditorNodeId = null }
        )
    }

    if (showIntegrationsDialog && activeProject != null) {
        IntegrationsHubDialog(
            projectName = activeProject.name,
            isLocalOnly = activeProject.isLocalOnly,
            savedIntegrations = uiState.activeProjectIntegrations,
            testingConnectorId = uiState.testingConnectorId,
            onSaveConnector = { name, preset, baseUrl, authType, authHeader, queryParam, secret, headersRaw, isLocal ->
                viewModel.saveIntegrationConnector(
                    name = name,
                    preset = preset,
                    baseUrl = baseUrl,
                    authType = authType,
                    authHeaderName = authHeader,
                    authQueryParamName = queryParam,
                    rawSecret = secret,
                    defaultHeadersRaw = headersRaw,
                    isLocalServer = isLocal
                )
            },
            onTestConnector = { viewModel.testIntegrationConnector(it) },
            onDeleteConnector = { viewModel.deleteIntegrationConnector(it) },
            onRequestGitHubDeviceAuthorization = { clientId, scopes ->
                GitHubDeviceOAuth.requestDeviceAuthorization(clientId, scopes)
            },
            onConnectGitHubDeviceAuthorization = { clientId, authorization, onWaiting, reconnectConnectorId ->
                viewModel.connectGitHubDeviceAuthorization(clientId, authorization, onWaiting, reconnectConnectorId)
            },
            onRefreshGitHubOAuth = { viewModel.refreshGitHubOAuth(it) },
            onConfirmGitHubRemoteRevocation = {
                viewModel.deleteIntegrationConnector(it, remoteRevocationConfirmed = true)
            },
            onConfirmGitLabRemoteRevocation = {
                viewModel.deleteIntegrationConnector(it, gitLabRemoteRevocationConfirmed = true)
            },
            onConnectSlackOAuth = { clientId, redirectUri, code, verifier, reconnectConnectorId ->
                viewModel.connectSlackOAuth(clientId, redirectUri, code, verifier, reconnectConnectorId)
            },
            onConnectGitLabOAuth = { clientId, redirectUri, code, verifier, reconnectConnectorId ->
                viewModel.connectGitLabOAuth(clientId, redirectUri, code, verifier, reconnectConnectorId)
            },
            onRequestMicrosoftGraphDeviceAuthorization = { clientId ->
                viewModel.requestMicrosoftGraphDeviceAuthorization(clientId)
            },
            onConnectMicrosoftGraphDeviceAuthorization = { clientId, authorization, onWaiting, reconnectConnectorId ->
                viewModel.connectMicrosoftGraphDeviceAuthorization(clientId, authorization, onWaiting, reconnectConnectorId)
            },
            onConfirmSlackAccessTokenRevocation = {
                viewModel.revokeSlackOAuthAccessToken(it)
            },
            onConfirmSlackWorkspaceUninstall = {
                viewModel.deleteIntegrationConnector(it, slackWorkspaceUninstallConfirmed = true)
            },
            onExecuteConsoleRequest = { req -> viewModel.executeApiConsoleRequest(req) },
            onFetchOpenApiUrl = { url -> viewModel.fetchOpenApiSpecFromUrl(url) },
            onSpawnHttpNode = { name, sub, cfg -> viewModel.spawnHttpNodeFromIntegration(name, sub, cfg) },
            onDismiss = { showIntegrationsDialog = false }
        )
    }

    if (showModelRegistryDialog && activeProject != null) {
        ModelRegistryAndBudgetsDialog(
            projectName = activeProject.name,
            activeAgents = agents,
            modelRegistry = uiState.workspace.modelRegistry,
            budgetPolicy = uiState.workspace.aiBudgetPolicy,
            onDiscoverLocalModels = { backend, url -> viewModel.discoverAndRegisterLocalModels(backend, url) },
            onAssignModelToAgent = { agentId, entry -> viewModel.assignRegistryModelToAgent(agentId, entry) },
            onUpdateBudgetPolicy = { pol -> viewModel.updateAiBudgetPolicy(pol) },
            onResetBudgetUsage = { viewModel.resetDailyAiBudgetUsage() },
            onRunToolSandbox = { tool, args -> viewModel.runToolCallSandbox(tool, args) },
            onDismiss = { showModelRegistryDialog = false }
        )
    }

    if (showRunWorkflowDialog && activeProject != null) {
        WorkflowRunTriggerDialog(
            projectName = activeProject.name,
            nodeCount = agents.size,
            wireCount = wires.size,
            isLocalOnly = activeProject.isLocalOnly,
            onRunWorkflow = { prompt -> viewModel.runActiveProjectWorkflow(prompt) },
            onDismiss = { showRunWorkflowDialog = false }
        )
    }

    if (showRunInspectorDialog) {
        WorkflowExecutionInspectorDialog(
            runs = workflowRuns,
            checkpoints = workflowCheckpoints,
            isRunning = uiState.isWorkflowRunning,
            onStopRun = { viewModel.cancelActiveWorkflow() },
            onResumeCheckpoint = { cp -> viewModel.resumeWorkflowCheckpoint(cp) },
            onStartNewRun = { showRunWorkflowDialog = true },
            onDismiss = { showRunInspectorDialog = false }
        )
    }

    if (showPortabilityDialog && activeProject != null) {
        val exported = remember(activeProject.id, agents, wires, frames) {
            viewModel.exportActiveProjectWorkflowJson()
        }
        WorkflowPortabilityDialog(
            projectId = activeProject.id,
            projectName = activeProject.name,
            exportJsonResult = exported,
            onImportWorkflowJson = { rawJson, replaceCurrent ->
                viewModel.importWorkflowJsonIntoActiveProject(rawJson, replaceCurrent)
            },
            onDismiss = { showPortabilityDialog = false }
        )
    }

    if (showCreateAgentDialog) {
        CreateAgentDialog(
            onDismiss = { showCreateAgentDialog = false },
            onCreate = { name, role, species, instructions, category, canSpawn ->
                viewModel.createAgent(name, role, species, instructions, category, canSpawn)
                showCreateAgentDialog = false
            }
        )
    }

    if (showCreateSpecialDialog) {
        CreateSpecialNodeDialog(
            onDismiss = { showCreateSpecialDialog = false },
            onCreateSpecialNode = { cat, name, sub, cfg ->
                viewModel.createSpecialNode(cat, name, sub, cfg)
                showCreateSpecialDialog = false
            },
            onCreateFrame = { title ->
                viewModel.createGroupFrameForNodes(uiState.selectedNodeIds, title)
                showCreateSpecialDialog = false
            }
        )
    }

    if (showFactoryDialog) {
        CeoAgentFactoryDialog(
            onDismiss = { showFactoryDialog = false },
            onLaunchFactory = { goal ->
                viewModel.runCeoAgentFactory(goal)
                showFactoryDialog = false
            }
        )
    }

    if (showProjectSheet) {
        ProjectSwitcherDialog(
            projects = uiState.workspace.projects,
            activeProjectId = uiState.workspace.activeProjectId,
            onDismiss = { showProjectSheet = false },
            onSelectProject = {
                viewModel.selectProject(it)
                showProjectSheet = false
            },
            onCreateProject = { name, desc, instr, localOnly ->
                viewModel.createProject(name, desc, instr, localOnly)
                showProjectSheet = false
            }
        )
    }

    if (showCloneDialog) {
        CloneProjectDialog(
            selectedCount = if (uiState.selectedNodeIds.isEmpty()) agents.size else uiState.selectedNodeIds.size,
            onDismiss = { showCloneDialog = false },
            onClone = { newName, keepWires ->
                viewModel.cloneSelectedToNewProject(newName, keepWires)
                showCloneDialog = false
            }
        )
    }

    if (showBridgeDialog) {
        CrossProjectBridgeDialog(
            projects = uiState.workspace.projects,
            activeProjectId = uiState.workspace.activeProjectId,
            existingBridges = uiState.workspace.bridges,
            onDismiss = { showBridgeDialog = false },
            onCreateBridge = { targetProjId, purpose, type ->
                viewModel.createCrossProjectBridge(targetProjId, purpose, type)
                showBridgeDialog = false
            }
        )
    }

    if (showKnowledgeHubDialog) {
        KnowledgeHubAndTeamDialog(
            projectName = activeProject?.name ?: strings.appTitle,
            activeAgents = uiState.activeProjectAgents,
            documents = uiState.activeProjectKnowledgeDocs,
            traces = uiState.activeProjectMultiAgentTraces,
            evaluations = uiState.activeProjectRagEvaluations,
            onImportSafDocument = { uri, scope, agId ->
                viewModel.importKnowledgeDocumentFromUri(uri, scope, agId)
            },
            onIngestPastedDocument = { title, file, content, scope, agId ->
                viewModel.ingestPastedKnowledgeDocument(title, file, content, scope, agId)
            },
            onDeleteDocument = { docId -> viewModel.deleteKnowledgeDocument(docId) },
            onTestRagQuery = { q -> viewModel.runRagCitationTestAndEval(q) },
            onRunMultiAgentMission = { mode, goal, maxH, onStep ->
                viewModel.runMultiAgentTeamMission(mode, goal, maxH, onStep)
            },
            onDismiss = { showKnowledgeHubDialog = false }
        )
    }

    if (showCodingSandboxDialog) {
        ComputerUseAndCodingStudioDialog(
            projectName = activeProject?.name ?: strings.appTitle,
            isLocalOnlyProject = activeProject?.isLocalOnly ?: true,
            artifacts = uiState.activeProjectArtifacts,
            pairedHosts = uiState.workspace.remoteDevices,
            websiteConnectors = uiState.workspace.connectors.filter {
                it.projectId == activeProject?.id &&
                    it.kind.equals("Website", ignoreCase = true) &&
                    it.status == ConnectorStatus.CONNECTED
            },
            availableAgents = uiState.activeProjectAgents,
            browserLogs = uiState.activeProjectBrowserLogs,
            sandboxLogs = uiState.activeProjectSandboxLogs,
            diffProposals = uiState.activeProjectDiffProposals,
            gitCommits = uiState.activeProjectGitCommits,
            onRunBrowserAction = { url, act, sel, valTxt, appr, hostId, websiteId, agentId ->
                viewModel.runBrowserDomAction(url, act, sel, valTxt, appr, hostId, websiteId, agentId)
            },
            onRunSandboxCommand = { cmd, mode, appr, hostId ->
                viewModel.runSandboxCommand(cmd, mode, appr, hostId)
            },
            onProposeDiff = { path, summary, code ->
                viewModel.proposeCodingDiff(path, summary, code)
            },
            onResolveDiffProposal = { id, approve ->
                viewModel.resolveCodingDiffProposal(id, approve)
            },
            onCreateGitCommit = { branch, msg ->
                viewModel.createProjectGitCommit(branch, msg)
            },
            onDismiss = { showCodingSandboxDialog = false }
        )
    }

    if (showMarketplaceDialog) {
        EcosystemMarketplaceDialog(
            projectId = activeProject?.id ?: uiState.workspace.activeProjectId,
            projectName = activeProject?.name ?: strings.appTitle,
            activeAgents = uiState.activeProjectAgents,
            installedPlugins = uiState.workspace.installedPlugins,
            protocolEndpoints = uiState.workspace.protocolEndpoints,
            evaluationBenchmarks = uiState.activeProjectEvaluationBenchmarks,
            onInstallOrUpgradePlugin = { plg, perms, upg ->
                viewModel.installOrUpgradeMarketplacePlugin(plg, perms, upg)
            },
            onRollbackPlugin = { id -> viewModel.rollbackMarketplacePlugin(id) },
            onUninstallPlugin = { id -> viewModel.uninstallMarketplacePlugin(id) },
            onSpawnPluginNode = { id -> viewModel.spawnPluginCustomNode(id) },
            onInstallTemplate = { tplId -> viewModel.installWorkflowTemplate(tplId) },
            onRegisterAndProbeEndpoint = { name, proto, url ->
                viewModel.registerAndProbeProtocolEndpoint(name, proto, url)
            },
            onDiscoverMcpTools = { endpointId -> viewModel.discoverMcpTools(endpointId) },
            onCallMcpTool = { endpointId, toolName, argsJson, approved ->
                viewModel.callMcpTool(endpointId, toolName, argsJson, approved)
            },
            onSendA2aTask = { endpointId, taskText, approved ->
                viewModel.sendA2aTask(endpointId, taskText, approved)
            },
            onRunEvaluationBenchmark = { viewModel.runWorkspaceEvaluationBenchmark() },
            onDismiss = { showMarketplaceDialog = false }
        )
    }
}

@Composable
fun statusColor(status: AgentStatus): Color {
    val glass = LocalRitavGlass.current
    return when (status) {
        AgentStatus.READY -> glass.neonCyan
        AgentStatus.WORKING -> glass.neonMint
        AgentStatus.WAITING_PERMISSION -> glass.neonAmber
        AgentStatus.WAITING_DEPENDENCY -> glass.neonIndigo
        AgentStatus.PAUSED -> if (glass.isDark) Color(0xFF94A3B8) else Color(0xFF475569)
        AgentStatus.SLEEPING -> if (glass.isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
        AgentStatus.RECOVERING -> glass.neonAmber
        AgentStatus.COMPLETED -> glass.neonMint
        AgentStatus.ERROR -> glass.neonCoral
        AgentStatus.OFFLINE -> if (glass.isDark) Color(0xFF64748B) else Color(0xFF475569)
    }
}
