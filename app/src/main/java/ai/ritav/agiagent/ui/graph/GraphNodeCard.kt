package ai.ritav.agiagent.ui.graph

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Outbox
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentPort
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.GroupFrame
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.security.SecurityEngine
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.screens.statusColor
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

/**
 * Pro-Max Unreal-Blueprint / Figma-caliber Node Card supporting:
 * - All Blueprint node categories (Agent, Input, Output, App/Browser/Website Connector, Approval Gate, Schedule Trigger)
 * - Live Drag-to-Wire directly from Output port sockets + accessible Tap-to-Wire fallback
 * - Visual compatibility glow halos on Input ports when dragging or tapping a wire
 * - Long-press or 3-dot button for Rich Node Context Menu
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProMaxBlueprintNodeCard(
    agent: AgentNode,
    isSelected: Boolean,
    connectedPortIds: Set<String>,
    reducedMotion: Boolean,
    activeDragPortType: PortType?,
    activeDragSourceNodeId: String?,
    snappedPortId: String?,
    snappedCompatible: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
    onOpenContextMenu: () -> Unit,
    onOpenChat: () -> Unit,
    onTogglePause: () -> Unit,
    onPortTap: (AgentPort) -> Unit,
    onStartWireDrag: (AgentPort) -> Unit,
    onUpdateWireDragDelta: (Offset) -> Unit,
    onEndWireDrag: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val haptic = LocalHapticFeedback.current
    val accent = categoryAccentColor(agent)
    val isWireSource = activeDragSourceNodeId == agent.id

    val borderBrush = when {
        isWireSource -> Brush.linearGradient(listOf(SolarAmber, ElectricCyan))
        isSelected -> Brush.linearGradient(listOf(ElectricCyan, accent))
        agent.hasPendingApproval -> Brush.linearGradient(listOf(SolarAmber, BiolumCoral.copy(alpha = 0.7f)))
        else -> Brush.linearGradient(listOf(glass.specularRimStart, glass.specularRimEnd))
    }

    Surface(
        modifier = modifier
            .width(GraphWireMath.NODE_WIDTH_DP.dp)
            .combinedClickable(
                onClick = { onSelect() },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenContextMenu()
                }
            )
            .testTag("agent_node_${agent.id}"),
        shape = RoundedCornerShape(20.dp),
        color = glass.glassTop,
        border = BorderStroke(if (isSelected || isWireSource) 2.dp else 1.dp, borderBrush),
        shadowElevation = if (isSelected) 16.dp else 8.dp
    ) {
        Column {
            // Top Category Bioluminescent Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, accent.copy(alpha = 0.95f), Color.Transparent)
                        )
                    )
            )

            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                // Header: Avatar or Category Badge + Name + Role + Menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (agent.category == NodeCategory.AGENT) {
                        AgentSpiritAvatar(
                            species = agent.species,
                            status = agent.status,
                            size = 44.dp,
                            reducedMotion = reducedMotion
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIcon(agent.category),
                                contentDescription = agent.category.name,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = agent.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (agent.hasPendingApproval) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Badge(containerColor = SolarAmber) {
                                    Text("!", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Text(
                            text = categorySubtitle(agent),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Context Menu Button
                    IconButton(
                        onClick = onOpenContextMenu,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("node_menu_${agent.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Node actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Task summary + status pill
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = agent.currentTaskSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor(agent.status).copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = agent.status.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor(agent.status),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (agent.progress > 0f && agent.status == AgentStatus.WORKING) {
                    Spacer(modifier = Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { agent.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }

                // Typed Ports Row (Inputs Left / Outputs Right) with Live Drag-to-Wire & Magnetic Snap Halo!
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        agent.inputPorts.forEach { port ->
                            val isSnappedHere = snappedPortId == port.id
                            val canAcceptDrag = activeDragPortType != null &&
                                activeDragSourceNodeId != agent.id &&
                                SecurityEngine.arePortsCompatible(activeDragPortType, port.type)
                            val isMismatchHover = isSnappedHere && !snappedCompatible

                            BlueprintPortSocket(
                                port = port,
                                isConnected = "${agent.id}:${port.id}" in connectedPortIds,
                                isCompatibleHighlight = canAcceptDrag,
                                isSnappedTarget = isSnappedHere && snappedCompatible,
                                isMismatchHighlight = isMismatchHover,
                                onTap = { onPortTap(port) },
                                onStartDrag = null,
                                onDragDelta = null,
                                onEndDrag = null
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        agent.outputPorts.forEach { port ->
                            BlueprintPortSocket(
                                port = port,
                                isConnected = "${agent.id}:${port.id}" in connectedPortIds,
                                isCompatibleHighlight = false,
                                isSnappedTarget = false,
                                isMismatchHighlight = false,
                                onTap = { onPortTap(port) },
                                onStartDrag = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartWireDrag(port)
                                },
                                onDragDelta = onUpdateWireDragDelta,
                                onEndDrag = onEndWireDrag
                            )
                        }
                    }
                }

                // Quick Actions Footer
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (agent.category == NodeCategory.AGENT) {
                            agent.providerType.displayName.take(18)
                        } else {
                            "Drag out-port to wire"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (agent.category == NodeCategory.AGENT) {
                            IconButton(
                                onClick = onOpenChat,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.Chat,
                                    contentDescription = "Open Agent Chat",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onTogglePause,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = if (agent.status == AgentStatus.PAUSED || agent.status == AgentStatus.SLEEPING) {
                                    Icons.Default.PlayArrow
                                } else {
                                    Icons.Default.Pause
                                },
                                contentDescription = "Pause or Resume",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlueprintPortSocket(
    port: AgentPort,
    isConnected: Boolean,
    isCompatibleHighlight: Boolean,
    isSnappedTarget: Boolean,
    isMismatchHighlight: Boolean,
    onTap: () -> Unit,
    onStartDrag: (() -> Unit)?,
    onDragDelta: ((Offset) -> Unit)?,
    onEndDrag: (() -> Unit)?
) {
    val baseTint = Color(port.type.colorHex)
    val effectiveTint by animateColorAsState(
        targetValue = when {
            isMismatchHighlight -> BiolumCoral
            isSnappedTarget -> VerifiedMint
            isCompatibleHighlight -> VerifiedMint
            else -> baseTint
        },
        animationSpec = tween(160),
        label = "portTint"
    )
    val bgAlpha = when {
        isSnappedTarget -> 0.34f
        isMismatchHighlight -> 0.30f
        isCompatibleHighlight -> 0.24f
        else -> 0.13f
    }

    val dragModifier = if (!port.isInput && onStartDrag != null && onDragDelta != null && onEndDrag != null) {
        Modifier.pointerInput(port.id) {
            detectDragGestures(
                onDragStart = { onStartDrag() },
                onDragEnd = { onEndDrag() },
                onDragCancel = { onEndDrag() },
                onDrag = { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount)
                }
            )
        }
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(effectiveTint.copy(alpha = bgAlpha))
            .border(
                width = if (isSnappedTarget || isMismatchHighlight) 1.8.dp else 1.dp,
                color = effectiveTint.copy(alpha = if (isCompatibleHighlight || isSnappedTarget) 0.95f else 0.55f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable { onTap() }
            .then(dragModifier)
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag("port_${port.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (port.isInput) {
            PortDot(tint = effectiveTint, filled = isConnected || isSnappedTarget)
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = port.label,
            style = MaterialTheme.typography.labelSmall,
            color = effectiveTint,
            fontWeight = FontWeight.SemiBold
        )
        if (!port.isInput) {
            Spacer(modifier = Modifier.width(4.dp))
            PortDot(tint = effectiveTint, filled = isConnected)
        }
    }
}

@Composable
private fun PortDot(tint: Color, filled: Boolean) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (filled) tint else Color.Transparent)
            .border(1.5.dp, tint, CircleShape)
    )
}

/**
 * Draggable & Resizable Spatial Glass Group Frame (Blueprint §7).
 */
@Composable
fun ResizableGroupFrameCard(
    frame: GroupFrame,
    zoom: Float,
    density: Float,
    modifier: Modifier = Modifier,
    onMoveFrame: (dxDp: Float, dyDp: Float) -> Unit,
    onMoveEnd: () -> Unit,
    onResizeFrame: (dwDp: Float, dhDp: Float) -> Unit,
    onDeleteFrame: () -> Unit
) {
    val accent = Color(frame.accentHex)
    Box(
        modifier = modifier
            .size(width = (frame.width * zoom).dp, height = (frame.height * zoom).dp)
            .clip(RoundedCornerShape(22.dp))
            .background(accent.copy(alpha = 0.08f))
            .border(1.5.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(22.dp))
            .testTag("group_frame_${frame.id}")
    ) {
        // Draggable Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.16f))
                .pointerInput(frame.id, zoom) {
                    detectDragGestures(
                        onDragEnd = { onMoveEnd() },
                        onDragCancel = { onMoveEnd() }
                    ) { change, drag ->
                        change.consume()
                        onMoveFrame(drag.x / (density * zoom), drag.y / (density * zoom))
                    }
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = frame.title,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Delete Group Frame",
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onDeleteFrame() }
            )
        }

        // Tactile Bottom-Right Resize Handle
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.24f))
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .pointerInput(frame.id, zoom) {
                    detectDragGestures(
                        onDragEnd = { onMoveEnd() },
                        onDragCancel = { onMoveEnd() }
                    ) { change, drag ->
                        change.consume()
                        onResizeFrame(drag.x / (density * zoom), drag.y / (density * zoom))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.OpenWith,
                contentDescription = "Resize Group Frame",
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun categoryAccentColor(node: AgentNode): Color = when (node.category) {
    NodeCategory.AGENT -> Color(node.species.accentHex)
    NodeCategory.INPUT -> VerifiedMint
    NodeCategory.OUTPUT -> Color(0xFF10B981)
    NodeCategory.APP_CONNECTOR -> ElectricCyan
    NodeCategory.BROWSER_CONNECTOR -> Color(0xFF38BDF8)
    NodeCategory.WEBSITE_ORIGIN -> Color(0xFF60A5FA)
    NodeCategory.APPROVAL_GATE -> BiolumCoral
    NodeCategory.SCHEDULE_TRIGGER -> Color(0xFFA78BFA)
    NodeCategory.HTTP_REQUEST -> Color(0xFF38BDF8)
    NodeCategory.DATA_TRANSFORM -> SolarAmber
    NodeCategory.CONDITION_IF -> Color(0xFFF472B6)
    NodeCategory.KNOWLEDGE_RAG -> VerifiedMint
    NodeCategory.SWITCH_ROUTER -> Color(0xFFC084FC)
    NodeCategory.LOOP_ITERATOR -> Color(0xFF34D399)
    NodeCategory.MERGE_JOIN -> Color(0xFF60A5FA)
    NodeCategory.DELAY_TIMER -> SolarAmber
    NodeCategory.NOTIFICATION -> ElectricCyan
    NodeCategory.ERROR_HANDLER -> BiolumCoral
    NodeCategory.SUB_WORKFLOW -> Color(0xFF818CF8)
    NodeCategory.GROUP_FRAME -> SolarAmber
}

private fun categoryIcon(cat: NodeCategory): ImageVector = when (cat) {
    NodeCategory.INPUT -> Icons.Default.Input
    NodeCategory.OUTPUT -> Icons.Default.Outbox
    NodeCategory.APP_CONNECTOR -> Icons.Default.Apps
    NodeCategory.BROWSER_CONNECTOR -> Icons.Default.Language
    NodeCategory.WEBSITE_ORIGIN -> Icons.Default.Public
    NodeCategory.APPROVAL_GATE -> Icons.Default.Shield
    NodeCategory.SCHEDULE_TRIGGER -> Icons.Default.Schedule
    NodeCategory.HTTP_REQUEST -> Icons.Default.Http
    NodeCategory.DATA_TRANSFORM -> Icons.Default.Transform
    NodeCategory.CONDITION_IF -> Icons.Default.AccountTree
    NodeCategory.KNOWLEDGE_RAG -> Icons.Default.Memory
    NodeCategory.SWITCH_ROUTER -> Icons.Default.AltRoute
    NodeCategory.LOOP_ITERATOR -> Icons.Default.Loop
    NodeCategory.MERGE_JOIN -> Icons.Default.CallMerge
    NodeCategory.DELAY_TIMER -> Icons.Default.Timer
    NodeCategory.NOTIFICATION -> Icons.Default.NotificationsActive
    NodeCategory.ERROR_HANDLER -> Icons.Default.BugReport
    NodeCategory.SUB_WORKFLOW -> Icons.Default.Hub
    else -> Icons.Default.Apps
}

private fun categorySubtitle(node: AgentNode): String = when (node.category) {
    NodeCategory.AGENT -> node.role
    NodeCategory.INPUT -> "INPUT TRIGGER • ${node.role}"
    NodeCategory.OUTPUT -> "OUTPUT SINK • ${node.role}"
    NodeCategory.APP_CONNECTOR -> "APP CONNECTOR • ${node.role}"
    NodeCategory.BROWSER_CONNECTOR -> "BROWSER • ${node.role}"
    NodeCategory.WEBSITE_ORIGIN -> "WEBSITE ORIGIN • ${node.role}"
    NodeCategory.APPROVAL_GATE -> "APPROVAL GATE • ${node.role}"
    NodeCategory.SCHEDULE_TRIGGER -> {
        val mins = node.nodeConfig["intervalMinutes"].orEmpty()
        val on = node.nodeConfig["enabled"] == "true"
        if (on && mins.isNotBlank()) "SCHEDULE ON • every ${mins}m" else "SCHEDULE TRIGGER • ${node.role}"
    }
    NodeCategory.HTTP_REQUEST -> "HTTP ${node.nodeConfig["method"] ?: "GET"} • ${node.nodeConfig["url"]?.take(22)?.ifBlank { node.role } ?: node.role}"
    NodeCategory.DATA_TRANSFORM -> "TRANSFORM • ${node.role}"
    NodeCategory.CONDITION_IF -> "IF (${node.nodeConfig["operator"] ?: "contains"}) • ${node.role}"
    NodeCategory.KNOWLEDGE_RAG -> "LOCAL RAG • ${node.role}"
    NodeCategory.SWITCH_ROUTER -> "SWITCH ROUTER • ${node.role}"
    NodeCategory.LOOP_ITERATOR -> "LOOP (${node.nodeConfig["delimiter"] ?: "lines"}) • max ${node.nodeConfig["maxIterations"] ?: "20"}"
    NodeCategory.MERGE_JOIN -> "MERGE JOIN • ${node.role}"
    NodeCategory.DELAY_TIMER -> "DELAY ${node.nodeConfig["delaySeconds"] ?: "2"}s • ${node.role}"
    NodeCategory.NOTIFICATION -> "OS NOTIFY • ${node.nodeConfig["title"]?.take(20)?.ifBlank { node.role } ?: node.role}"
    NodeCategory.ERROR_HANDLER -> "ERROR CATCH • ${node.role}"
    NodeCategory.SUB_WORKFLOW -> "SUB-WORKFLOW • ${node.nodeConfig["targetProjectId"]?.take(18)?.ifBlank { node.role } ?: node.role}"
    NodeCategory.GROUP_FRAME -> node.role
}
