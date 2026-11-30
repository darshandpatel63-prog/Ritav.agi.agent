package ai.ritav.agiagent.ui.governance

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ApprovalRequest
import ai.ritav.agiagent.domain.ComputerUseRunState
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.DiscoveredAndroidApp
import ai.ritav.agiagent.domain.WebsiteCapability
import ai.ritav.agiagent.domain.WebsitePermissionChoice
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas

/**
 * Pro-Max Approval Card featuring visual Risk Meter, selectable 12-capability scope chips,
 * and all 5 Blueprint §22 Website Permission Choices.
 */
@Composable
fun ProMaxApprovalCard(
    req: ApprovalRequest,
    reducedMotion: Boolean,
    onResolve: (WebsitePermissionChoice, List<WebsiteCapability>) -> Unit
) {
    val glass = LocalRitavGlass.current
    val resolved = req.resolvedChoice != null
    var selectedCaps by remember(req.id, req.requestedCapabilities) {
        mutableStateOf(req.requestedCapabilities.ifEmpty { listOf(WebsiteCapability.READ) }.toSet())
    }

    val riskFraction = when (req.riskLevel.lowercase()) {
        "high", "critical" -> 0.90f
        "medium" -> 0.56f
        else -> 0.25f
    }
    val riskColor = when (req.riskLevel.lowercase()) {
        "high", "critical" -> glass.neonCoral
        "medium" -> glass.neonAmber
        else -> glass.neonMint
    }

    SpatialGlassCard(
        accentColor = if (resolved) glass.neonMint else riskColor,
        modifier = Modifier.fillMaxWidth().testTag("approval_card_${req.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (resolved) Icons.Default.Security else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (resolved) glass.neonMint else riskColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("${req.agentName} → ${req.targetName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            LiveStatusBeacon(
                label = if (resolved) "RESOLVED" else "${req.riskLevel.uppercase()} RISK",
                tint = if (resolved) glass.neonMint else riskColor,
                reducedMotion = reducedMotion
            )
        }

        // Visual Risk Meter
        LinearProgressIndicator(
            progress = { riskFraction },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = riskColor,
            trackColor = if (glass.isDark) ObsidianCanvas.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceVariant
        )

        Text("Project: ${req.projectName} • Task: ${req.taskTitle}", style = MaterialTheme.typography.labelMedium, color = glass.neonCyan)
        Text("Action: ${req.requestedAction}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text("Reason: ${req.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // Selectable Per-Origin Capabilities
        if (!resolved) {
            Text("Scoped Capabilities (${selectedCaps.size} selected):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                WebsiteCapability.entries.forEach { cap ->
                    val chosen = cap in selectedCaps
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            selectedCaps = if (chosen && selectedCaps.size > 1) selectedCaps - cap else selectedCaps + cap
                        },
                        label = {
                            Text(
                                text = if (cap.highRisk) "⚠ ${cap.label}" else cap.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (chosen && cap.highRisk) glass.neonCoral else Color.Unspecified
                            )
                        }
                    )
                }
            }
        }

        if (resolved) {
            Surface(shape = RoundedCornerShape(10.dp), color = glass.neonMint.copy(alpha = 0.14f)) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, null, tint = glass.neonMint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${req.resolvedChoice?.label} • Caps: ${req.requestedCapabilities.joinToString { it.label }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.neonMint
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onResolve(WebsitePermissionChoice.ONLY_THIS_TIME, selectedCaps.toList()) },
                        modifier = Modifier.weight(1f).testTag("approve_once_${req.id}")
                    ) {
                        Text("Only This Time", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onResolve(WebsitePermissionChoice.DENY, selectedCaps.toList()) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.neonCoral),
                        modifier = Modifier.weight(1f).testTag("deny_approval_${req.id}")
                    ) {
                        Text("Deny", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { onResolve(WebsitePermissionChoice.ALWAYS_ALLOW_ACTION, selectedCaps.toList()) },
                        label = { Text("Always allow action", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { onResolve(WebsitePermissionChoice.ALLOW_SELECTED_ONCE, selectedCaps.toList()) },
                        label = { Text("Allow selected (once)", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { onResolve(WebsitePermissionChoice.ALWAYS_ALLOW_SELECTED, selectedCaps.toList()) },
                        label = { Text("Always allow selected for site", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    }
}

/**
 * Interactive Connector Card with full 12-Capability Origin Toggle Matrix,
 * Browser->Website Visual Tree indentation, Diagnostic Check, and Revoke/Restore controls.
 */
@Composable
fun ConnectorMatrixCard(
    conn: ConnectorEntry,
    isChildWebsiteOrigin: Boolean,
    reducedMotion: Boolean,
    onToggleCapability: (WebsiteCapability) -> Unit,
    onRunDiagnostic: () -> Unit,
    onRevoke: () -> Unit,
    onRestore: () -> Unit,
    onAddChildSite: (() -> Unit)? = null
) {
    val glass = LocalRitavGlass.current
    var expandedMatrix by remember { mutableStateOf(false) }
    val statusColor = when (conn.status) {
        ConnectorStatus.CONNECTED -> glass.neonMint
        ConnectorStatus.PENDING_CONSENT -> glass.neonAmber
        ConnectorStatus.REVOKED, ConnectorStatus.ERROR -> glass.neonCoral
        else -> glass.neonCyan
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isChildWebsiteOrigin) 18.dp else 0.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (isChildWebsiteOrigin) {
            Icon(
                imageVector = Icons.Default.SubdirectoryArrowRight,
                contentDescription = "Scoped under browser",
                tint = glass.neonCyan.copy(alpha = 0.80f),
                modifier = Modifier.padding(top = 14.dp, end = 4.dp).size(18.dp)
            )
        }
        SpatialGlassCard(accentColor = statusColor, modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${conn.name} (${conn.kind})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(conn.originOrPackage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LiveStatusBeacon(label = conn.status.label.uppercase(), tint = statusColor, reducedMotion = reducedMotion)
            }

            if (conn.lastDiagnosticNote.isNotBlank()) {
                Text(conn.lastDiagnosticNote, style = MaterialTheme.typography.labelSmall, color = glass.neonCyan)
            }

            // Summary / Expandable 12-Capability Matrix
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${conn.capabilities.size}/12 Capabilities Active",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.neonMint,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (expandedMatrix) "Hide 12-Cap Matrix ▲" else "Edit 12-Cap Matrix ▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.neonAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expandedMatrix = !expandedMatrix }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("toggle_matrix_${conn.id}")
                )
            }

            val capsToShow = if (expandedMatrix) WebsiteCapability.entries else conn.capabilities
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                capsToShow.forEach { cap ->
                    val enabled = cap in conn.capabilities
                    FilterChip(
                        selected = enabled,
                        onClick = { onToggleCapability(cap) },
                        label = {
                            Text(
                                text = if (cap.highRisk) "⚠ ${cap.label}" else cap.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRunDiagnostic,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("diag_conn_${conn.id}")
                ) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test", style = MaterialTheme.typography.labelSmall)
                }
                if (onAddChildSite != null) {
                    OutlinedButton(
                        onClick = onAddChildSite,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("add_site_under_${conn.id}")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Add Origin", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (conn.status == ConnectorStatus.REVOKED) {
                    Button(
                        onClick = onRestore,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Restore", style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    OutlinedButton(
                        onClick = onRevoke,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.neonCoral),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Revoke", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

/**
 * Loads real Android application icon from PackageManager safely into Compose ImageBitmap.
 */
@Composable
fun RealAndroidAppRow(
    app: DiscoveredAndroidApp,
    isChecked: Boolean,
    isAlreadyConnected: Boolean,
    onToggleCheck: () -> Unit,
    onQuickConnect: () -> Unit,
    onLaunchApp: (() -> Unit)? = null
) {
    val glass = LocalRitavGlass.current
    val context = LocalContext.current
    val iconBitmap: ImageBitmap? = remember(app.packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(app.packageName)
            val width = drawable.intrinsicWidth.coerceIn(48, 96)
            val height = drawable.intrinsicHeight.coerceIn(48, 96)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isChecked) glass.neonCyan.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isChecked) glass.neonCyan else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleCheck() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = isChecked, onCheckedChange = { onToggleCheck() })
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = "${app.appName} icon",
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(glass.neonCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Android, null, tint = glass.neonCyan, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${app.packageName} • Installed • ${app.controlMode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (onLaunchApp != null) {
                OutlinedButton(
                    onClick = onLaunchApp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("launch_app_${app.packageName}")
                ) {
                    Text("Open", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (isAlreadyConnected) {
                Text("Linked", style = MaterialTheme.typography.labelSmall, color = glass.neonMint, fontWeight = FontWeight.Bold)
            } else {
                Button(
                    onClick = onQuickConnect,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Connect", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private val COMPUTER_USE_STEPS = listOf(
    "1.Demo Obs",
    "2.Demo ID",
    "3.Demo Plan",
    "4.Policy",
    "5.Demo Permit",
    "6.Demo Act",
    "7.Demo Re-Obs",
    "8.Demo End"
)

/**
 * Interactive Computer-Use 8-Step Live Verifier (Blueprint §24, §50).
 */
@Composable
fun ComputerUseVerifierCard(
    state: ComputerUseRunState,
    reducedMotion: Boolean,
    onRunNormal: () -> Unit,
    onRunUiShiftAbort: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val accent = when {
        state.uiShiftAborted -> glass.neonCoral
        state.simulationComplete -> glass.neonMint
        state.isRunning -> glass.neonAmber
        else -> glass.neonCyan
    }
    SpatialGlassCard(
        accentColor = accent,
        modifier = Modifier.fillMaxWidth().testTag("computer_use_verifier_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.PhonelinkSetup, null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Computer-Use Policy-Flow Simulation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            LiveStatusBeacon(
                label = when {
                    state.uiShiftAborted -> "SAFE ABORT"
                    state.simulationComplete -> "SIMULATION COMPLETE"
                    state.isRunning -> "RUNNING"
                    else -> "READY"
                },
                tint = accent,
                reducedMotion = reducedMotion
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            COMPUTER_USE_STEPS.forEachIndexed { idx, label ->
                val active = idx == state.activeStepIndex
                val passed = idx < state.activeStepIndex || state.simulationComplete
                val color = when {
                    active && state.uiShiftAborted -> glass.neonCoral
                    active -> glass.neonAmber
                    passed -> glass.neonMint
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(color.copy(alpha = if (active) 0.24f else if (passed) 0.14f else 0.08f))
                        .border(1.dp, color.copy(alpha = if (active || passed) 0.85f else 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (active || passed) color else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text(state.statusNote, style = MaterialTheme.typography.bodySmall, color = if (state.uiShiftAborted) glass.neonCoral else MaterialTheme.colorScheme.onSurface)
        Text(
            text = "Demonstrates the intended 8-step policy flow only. It does not capture your screen, click/type/scroll, or verify a real action.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onRunNormal,
                enabled = !state.isRunning,
                modifier = Modifier.weight(1f).testTag("run_computer_use_verify_btn")
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Run Simulation", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onRunUiShiftAbort,
                enabled = !state.isRunning,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.neonAmber),
                modifier = Modifier.weight(1f).testTag("test_ui_shift_abort_btn")
            ) {
                Text("Simulate UI-Shift Abort", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun AddScopedWebsiteDialog(
    browserName: String,
    availableAgents: List<AgentNode>,
    onAdd: (String, String, List<WebsiteCapability>, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var caps by remember { mutableStateOf(setOf(WebsiteCapability.READ, WebsiteCapability.NAVIGATE)) }
    var selectedAgentIds by remember { mutableStateOf(emptySet<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Language, null, tint = glass.neonCyan, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Origin under $browserName")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Browser access never implies every website (§21). Grant exact per-origin capabilities.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Website Name *") }, placeholder = { Text("GitHub Docs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS Origin *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(
                    "Read + Navigate are the baseline for page inspection. Mutating actions need their own grants and a separate human approval.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    WebsiteCapability.entries.forEach { cap ->
                        FilterChip(
                            selected = cap in caps,
                            onClick = { caps = if (cap in caps && caps.size > 1) caps - cap else caps + cap },
                            label = { Text(cap.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Assign agents (optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (availableAgents.isEmpty()) {
                    Text("No agents are available in this project. This website will remain owner-operated.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        availableAgents.forEach { agent ->
                            FilterChip(
                                selected = agent.id in selectedAgentIds,
                                onClick = {
                                    selectedAgentIds = if (agent.id in selectedAgentIds) {
                                        selectedAgentIds - agent.id
                                    } else {
                                        selectedAgentIds + agent.id
                                    }
                                },
                                label = { Text(agent.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("website_agent_${agent.id}")
                            )
                        }
                    }
                }
                Text(
                    if (selectedAgentIds.isEmpty()) {
                        "No agent selected: agents cannot use this origin; owner-initiated actions remain available."
                    } else {
                        "${selectedAgentIds.size} agent(s) explicitly assigned to this origin."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, caps.toList(), selectedAgentIds.toList()) },
                enabled = name.isNotBlank() &&
                    url.trim().startsWith("https://", ignoreCase = true) &&
                    WebsiteCapability.READ in caps &&
                    WebsiteCapability.NAVIGATE in caps
            ) { Text("Add Scoped Origin") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
