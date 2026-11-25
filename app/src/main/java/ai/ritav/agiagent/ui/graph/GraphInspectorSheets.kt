package ai.ritav.agiagent.ui.graph

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AlignHorizontalLeft
import androidx.compose.material.icons.filled.AlignVerticalTop
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

enum class GraphAlignMode {
    ALIGN_LEFT,
    ALIGN_TOP,
    DISTRIBUTE_H
}

/**
 * Floating Wire Inspector Card shown when tapping any Bezier wire on the Blueprint Canvas.
 * Allows inspecting route, editing label/filter rule, toggling active data pulse, or one-tap Disconnect!
 */
@Composable
fun FloatingWireInspectorCard(
    wire: GraphWire,
    sourceName: String,
    targetName: String,
    onUpdateWire: (label: String, filterRule: String, isBidirectional: Boolean) -> Unit,
    onDisconnectWire: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    val wireColor = Color(wire.portType.colorHex)
    var editedLabel by remember(wire.id) { mutableStateOf(wire.label) }
    var editedFilter by remember(wire.id) { mutableStateOf(wire.filterRule) }
    var isBidirectional by remember(wire.id) { mutableStateOf(wire.isBidirectional) }
    var expandedEdit by remember(wire.id) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("wire_inspector_card"),
        shape = RoundedCornerShape(20.dp),
        color = glass.dockFill,
        border = BorderStroke(1.5.dp, wireColor.copy(alpha = 0.72f)),
        shadowElevation = 14.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(wireColor.copy(alpha = 0.18f))
                            .border(1.dp, wireColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = wire.portType.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = wireColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sourceName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = if (wire.isBidirectional) Icons.Default.SwapHoriz else Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = if (wire.isBidirectional) "Bidirectional" else "One-way",
                        tint = if (wire.isBidirectional) SolarAmber else wireColor,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = targetName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close wire inspector", modifier = Modifier.size(17.dp))
                }
            }

            if (expandedEdit) {
                OutlinedTextField(
                    value = editedLabel,
                    onValueChange = { editedLabel = it },
                    label = { Text("Wire Route Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editedFilter,
                    onValueChange = { editedFilter = it },
                    label = { Text("Message / Data Filter Rule") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bidirectional Return-Review (↔)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "Allow downstream agent to return finished work back up to $sourceName for review",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isBidirectional, onCheckedChange = { isBidirectional = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateWire(editedLabel, editedFilter, isBidirectional)
                            expandedEdit = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Wire")
                    }
                    OutlinedButton(onClick = { expandedEdit = false }) {
                        Text("Cancel")
                    }
                }
            } else {
                Text(
                    text = "${wire.label.ifBlank { "Typed Wire" }} • ${if (wire.isBidirectional) "Bidirectional ↔ (Return Review ON)" else "One-Way →"} • Filter: ${wire.filterRule}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Packets animate strictly when real tasks or reviews cross this connector.",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerifiedMint
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { expandedEdit = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text("Edit Route", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onDisconnectWire,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BiolumCoral,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wire_disconnect_button"),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.LinkOff, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Disconnect", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/**
 * Floating Batch Action Bar shown whenever 2+ nodes are selected (via Marquee or Multi-Select).
 */
@Composable
fun SelectionBatchActionBar(
    selectedCount: Int,
    onAlign: (GraphAlignMode) -> Unit,
    onGroupIntoFrame: () -> Unit,
    onDuplicate: () -> Unit,
    onCloneToProject: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("selection_batch_bar"),
        shape = RoundedCornerShape(18.dp),
        color = glass.dockFill,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            BatchMiniAction(Icons.Default.AlignHorizontalLeft, "Align L") { onAlign(GraphAlignMode.ALIGN_LEFT) }
            BatchMiniAction(Icons.Default.AlignVerticalTop, "Align T") { onAlign(GraphAlignMode.ALIGN_TOP) }
            BatchMiniAction(Icons.Default.ViewColumn, "Spread") { onAlign(GraphAlignMode.DISTRIBUTE_H) }
            BatchMiniAction(Icons.Default.Dashboard, "Frame", SolarAmber) { onGroupIntoFrame() }
            BatchMiniAction(Icons.Default.ContentCopy, "Copy") { onDuplicate() }
            BatchMiniAction(Icons.Default.FolderCopy, "Clone") { onCloneToProject() }
            BatchMiniAction(Icons.Default.Delete, "Delete", BiolumCoral) { onDeleteSelected() }
            IconButton(onClick = onClearSelection, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Clear selection", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun BatchMiniAction(
    icon: ImageVector,
    label: String,
    tint: Color = ElectricCyan,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Rich Node Context Action Sheet (opened on Long-Press or 3-dot Menu on any Blueprint node).
 */
@Composable
fun NodeContextActionDialog(
    node: AgentNode,
    connectedWireCount: Int,
    hasUpstreamSupervisor: Boolean = false,
    upstreamSupervisorName: String? = null,
    onOpenChat: () -> Unit,
    onQuickConnect: () -> Unit,
    onAssignTask: (String) -> Unit,
    onReturnReviewToUpstream: ((String) -> Unit)? = null,
    onConfigureNode: (() -> Unit)? = null,
    onDuplicate: () -> Unit,
    onGroupIntoFrame: () -> Unit,
    onCloneToProject: () -> Unit,
    onTogglePause: () -> Unit,
    onSetSleepMinutes: (Int) -> Unit,
    onDisconnectAllWires: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var quickTaskText by remember { mutableStateOf("") }
    var showTaskInput by remember { mutableStateOf(false) }
    var returnReviewText by remember { mutableStateOf("") }
    var showReturnReviewInput by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AgentSpiritAvatar(species = node.species, status = node.status, size = 38.dp, interactive = false)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(node.name, style = MaterialTheme.typography.titleMedium)
                    Text("${node.role} • $connectedWireCount wires", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showTaskInput) {
                    OutlinedTextField(
                        value = quickTaskText,
                        onValueChange = { quickTaskText = it },
                        label = { Text("Assign Local Task to ${node.name}") },
                        placeholder = { Text("e.g. Audit layout accessibility & report") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (quickTaskText.isNotBlank()) {
                                    onAssignTask(quickTaskText.trim())
                                    onDismiss()
                                }
                            },
                            enabled = quickTaskText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Dispatch Task") }
                        TextButton(onClick = { showTaskInput = false }) { Text("Back") }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }

                if (showReturnReviewInput && onReturnReviewToUpstream != null) {
                    OutlinedTextField(
                        value = returnReviewText,
                        onValueChange = { returnReviewText = it },
                        label = { Text("Return Completed Work to ${upstreamSupervisorName ?: "Supervisor"} (←)") },
                        placeholder = { Text("Summarize completed deliverable for upstream review...") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (returnReviewText.isNotBlank()) {
                                    onReturnReviewToUpstream(returnReviewText.trim())
                                    onDismiss()
                                }
                            },
                            enabled = returnReviewText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) { Text("Send Back ← Review") }
                        TextButton(onClick = { showReturnReviewInput = false }) { Text("Back") }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }

                if (node.category == NodeCategory.AGENT) {
                    ContextActionRow(Icons.Default.Chat, "Open Direct Chat", ElectricCyan) {
                        onOpenChat()
                        onDismiss()
                    }
                    ContextActionRow(Icons.Default.Bolt, "Assign Quick Task", VerifiedMint) {
                        showTaskInput = !showTaskInput
                    }
                    if (hasUpstreamSupervisor && onReturnReviewToUpstream != null) {
                        ContextActionRow(
                            Icons.AutoMirrored.Filled.Reply,
                            "Return Work to ${upstreamSupervisorName ?: "Supervisor"} (← Review)",
                            SolarAmber
                        ) {
                            showReturnReviewInput = !showReturnReviewInput
                        }
                    }
                } else if (onConfigureNode != null) {
                    ContextActionRow(Icons.Default.Tune, "Configure Node Settings", ElectricCyan) {
                        onDismiss()
                        onConfigureNode()
                    }
                }
                if (node.outputPorts.isNotEmpty()) {
                    ContextActionRow(Icons.Default.Cable, "Quick Connect Wire (Tap Target)", SolarAmber) {
                        onQuickConnect()
                        onDismiss()
                    }
                }
                ContextActionRow(Icons.Default.ContentCopy, "Duplicate Node", ElectricCyan) {
                    onDuplicate()
                    onDismiss()
                }
                ContextActionRow(Icons.Default.Dashboard, "Wrap in Group Frame", SolarAmber) {
                    onGroupIntoFrame()
                    onDismiss()
                }
                ContextActionRow(Icons.Default.FolderCopy, "Copy to New Isolated Project", ElectricCyan) {
                    onCloneToProject()
                    onDismiss()
                }
                ContextActionRow(
                    icon = if (node.status == AgentStatus.PAUSED || node.status == AgentStatus.SLEEPING) Icons.Default.PlayArrow else Icons.Default.Pause,
                    label = if (node.status == AgentStatus.PAUSED || node.status == AgentStatus.SLEEPING) "Resume Agent" else "Pause Agent",
                    tint = MaterialTheme.colorScheme.onSurface
                ) {
                    onTogglePause()
                    onDismiss()
                }
                if (node.category == NodeCategory.AGENT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Nightlight, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(18.dp))
                        Text("Sleep:", style = MaterialTheme.typography.labelMedium)
                        listOf(30 to "30m", 120 to "2h", 240 to "4h").forEach { (mins, lbl) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onSetSleepMinutes(mins)
                                    onDismiss()
                                },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (connectedWireCount > 0) {
                    ContextActionRow(Icons.Default.LinkOff, "Disconnect All ($connectedWireCount) Wires", SolarAmber) {
                        onDisconnectAllWires()
                        onDismiss()
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                ContextActionRow(Icons.Default.Delete, "Delete Node", BiolumCoral) {
                    onDelete()
                    onDismiss()
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ContextActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}

/**
 * Dialog to add specialized Blueprint Canvas Nodes (Input, Output, App/Browser/Website Connector,
 * Approval Gate, 24x7 Schedule Trigger, or a blank Group Frame).
 */
@Composable
fun CreateSpecialNodeDialog(
    onDismiss: () -> Unit,
    onCreateSpecialNode: (NodeCategory, String, String, Map<String, String>) -> Unit,
    onCreateFrame: (String) -> Unit
) {
    val options = listOf(
        NodeCategory.HTTP_REQUEST to "HTTP Request",
        NodeCategory.DATA_TRANSFORM to "Data Transform",
        NodeCategory.CONDITION_IF to "IF Condition",
        NodeCategory.SWITCH_ROUTER to "Switch Router",
        NodeCategory.LOOP_ITERATOR to "Loop Iterator",
        NodeCategory.MERGE_JOIN to "Merge Join",
        NodeCategory.DELAY_TIMER to "Delay Timer",
        NodeCategory.NOTIFICATION to "OS Notification",
        NodeCategory.ERROR_HANDLER to "Error Handler",
        NodeCategory.SUB_WORKFLOW to "Sub-Workflow",
        NodeCategory.KNOWLEDGE_RAG to "Knowledge RAG",
        NodeCategory.SCHEDULE_TRIGGER to "Cron Schedule",
        NodeCategory.APPROVAL_GATE to "Approval Gate",
        NodeCategory.INPUT to "Input Trigger",
        NodeCategory.OUTPUT to "Output Sink",
        NodeCategory.APP_CONNECTOR to "App Connector",
        NodeCategory.WEBSITE_ORIGIN to "Website Origin",
        NodeCategory.BROWSER_CONNECTOR to "Browser Node",
        NodeCategory.GROUP_FRAME to "Group Frame"
    )
    var selectedCategory by remember { mutableStateOf(NodeCategory.HTTP_REQUEST) }
    var name by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var configPrimary by remember { mutableStateOf("") }
    var configSecondary by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Real Workflow Node") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add real executable nodes (Switch, Loop, Merge, Delay, OS Notify, Error Catch, Sub-Workflow, Cron, HTTP, IF, RAG, Approval Gate).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    options.forEach { (cat, label) ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                configPrimary = ""
                                configSecondary = ""
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (selectedCategory == NodeCategory.GROUP_FRAME) "Frame Title *" else "Node Name *") },
                    placeholder = {
                        Text(
                            when (selectedCategory) {
                                NodeCategory.HTTP_REQUEST -> "e.g. Fetch GitHub API"
                                NodeCategory.DATA_TRANSFORM -> "e.g. Format Summary"
                                NodeCategory.CONDITION_IF -> "e.g. Check Approval"
                                NodeCategory.SWITCH_ROUTER -> "e.g. Priority Router"
                                NodeCategory.LOOP_ITERATOR -> "e.g. Iterate Checklist"
                                NodeCategory.MERGE_JOIN -> "e.g. Combine Results"
                                NodeCategory.DELAY_TIMER -> "e.g. Cooldown 5s"
                                NodeCategory.NOTIFICATION -> "e.g. Notify User"
                                NodeCategory.ERROR_HANDLER -> "e.g. Catch API Failure"
                                NodeCategory.SUB_WORKFLOW -> "e.g. Run QA Project"
                                NodeCategory.KNOWLEDGE_RAG -> "e.g. Search Docs DB"
                                NodeCategory.WEBSITE_ORIGIN -> "e.g. github.com"
                                NodeCategory.APP_CONNECTOR -> "e.g. Android Notes"
                                NodeCategory.APPROVAL_GATE -> "e.g. Publish Approval"
                                NodeCategory.SCHEDULE_TRIGGER -> "e.g. Hourly Sync"
                                NodeCategory.GROUP_FRAME -> "e.g. Creative Media Pod"
                                else -> "e.g. Final Delivery Sink"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("special_node_name_input")
                )
                if (selectedCategory != NodeCategory.GROUP_FRAME) {
                    when (selectedCategory) {
                        NodeCategory.HTTP_REQUEST -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("HTTPS Endpoint URL") },
                                placeholder = { Text("https://api.github.com/zen") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("HTTP Method (GET / POST)") },
                                placeholder = { Text("GET") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.DATA_TRANSFORM -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Template (use {{input}})") },
                                placeholder = { Text("Briefing:\n{{input}}") },
                                singleLine = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("JSON Field to extract (optional)") },
                                placeholder = { Text("e.g. title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.CONDITION_IF -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Match Keyword / Value") },
                                placeholder = { Text("e.g. approved") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("Operator (contains / equals / not_empty)") },
                                placeholder = { Text("contains") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.SWITCH_ROUTER -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Route Rules (keyword=WireLabel;...)") },
                                placeholder = { Text("urgent=Alert;code=Dev;default=General") },
                                singleLine = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.LOOP_ITERATOR -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Delimiter (newline / comma / json_array)") },
                                placeholder = { Text("newline") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("Max Items (1-50)") },
                                placeholder = { Text("20") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.DELAY_TIMER -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Delay Seconds (1-60)") },
                                placeholder = { Text("3") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.NOTIFICATION -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Notification Title") },
                                placeholder = { Text("Workflow Complete") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("Body Template (use {{input}})") },
                                placeholder = { Text("Result: {{input}}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.ERROR_HANDLER -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Fallback Output Template (use {{input}})") },
                                placeholder = { Text("Recovered safely: {{input}}") },
                                singleLine = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.SUB_WORKFLOW -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Target Project Name or ID") },
                                placeholder = { Text("e.g. Ritav Launchpad") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.SCHEDULE_TRIGGER -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("WorkManager Interval Minutes (min 15)") },
                                placeholder = { Text("60") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = configSecondary,
                                onValueChange = { configSecondary = it },
                                label = { Text("Scheduled Trigger Prompt") },
                                placeholder = { Text("Run periodic health & summary check") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NodeCategory.KNOWLEDGE_RAG -> {
                            OutlinedTextField(
                                value = configPrimary,
                                onValueChange = { configPrimary = it },
                                label = { Text("Vector Search Query (blank = incoming text)") },
                                placeholder = { Text("e.g. project design rules") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        else -> {
                            OutlinedTextField(
                                value = subtitle,
                                onValueChange = { subtitle = it },
                                label = { Text("Scope / Target Package or URL") },
                                placeholder = { Text("e.g. https://github.com or Read + Draft") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedCategory == NodeCategory.GROUP_FRAME) {
                        onCreateFrame(name.trim())
                    } else {
                        val cfg = when (selectedCategory) {
                            NodeCategory.HTTP_REQUEST -> mapOf(
                                "url" to configPrimary.trim(),
                                "method" to configSecondary.trim().ifBlank { "GET" }.uppercase()
                            )
                            NodeCategory.DATA_TRANSFORM -> mapOf(
                                "template" to configPrimary,
                                "jsonField" to configSecondary.trim()
                            )
                            NodeCategory.CONDITION_IF -> mapOf(
                                "value" to configPrimary,
                                "operator" to configSecondary.trim().ifBlank { "contains" }.lowercase()
                            )
                            NodeCategory.SWITCH_ROUTER -> mapOf(
                                "routes" to configPrimary.ifBlank { "urgent=Alert;default=General" }
                            )
                            NodeCategory.LOOP_ITERATOR -> mapOf(
                                "delimiter" to configPrimary.trim().ifBlank { "newline" }.lowercase(),
                                "maxIterations" to (configSecondary.trim().toIntOrNull()?.coerceIn(1, 50) ?: 20).toString()
                            )
                            NodeCategory.MERGE_JOIN -> mapOf("separator" to "\n---\n", "deduplicate" to "true")
                            NodeCategory.DELAY_TIMER -> mapOf(
                                "delaySeconds" to (configPrimary.trim().toIntOrNull()?.coerceIn(1, 60) ?: 3).toString()
                            )
                            NodeCategory.NOTIFICATION -> mapOf(
                                "title" to configPrimary.trim().ifBlank { name.trim() },
                                "bodyTemplate" to configSecondary.ifBlank { "{{input}}" }
                            )
                            NodeCategory.ERROR_HANDLER -> mapOf(
                                "fallbackOutput" to configPrimary
                            )
                            NodeCategory.SUB_WORKFLOW -> mapOf(
                                "targetProjectId" to configPrimary.trim()
                            )
                            NodeCategory.SCHEDULE_TRIGGER -> mapOf(
                                "intervalMinutes" to (configPrimary.trim().toLongOrNull()?.coerceAtLeast(15L) ?: 60L).toString(),
                                "payload" to configSecondary.trim(),
                                "enabled" to "true"
                            )
                            NodeCategory.KNOWLEDGE_RAG -> mapOf("query" to configPrimary.trim())
                            else -> if (subtitle.isNotBlank()) mapOf("target" to subtitle.trim()) else emptyMap()
                        }
                        val subLabel = subtitle.trim().ifBlank {
                            configPrimary.trim().take(28).ifBlank { selectedCategory.name.replace('_', ' ') }
                        }
                        onCreateSpecialNode(selectedCategory, name.trim(), subLabel, cfg)
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_special_node_btn")
            ) {
                Text("Add to Graph")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
