package ai.ritav.agiagent.ui.governance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.PersonalHostEngine
import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.LocalDeviceIdentity
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.RemoteHostStatus
import ai.ritav.agiagent.domain.RemoteOsPlatform
import ai.ritav.agiagent.domain.RemoteTaskDispatchLog
import ai.ritav.agiagent.domain.RemoteTransportMode
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

/**
 * Phase 6 Ritav Personal Host & Remote Access Studio:
 * - Device Identity & Signed QR Pairing (`ritav-pair://v1?...`)
 * - Direct LAN/VPN failover; E2EE relay remains an explicit external integration
 * - Controller scopes intersect with the host-owner allowlist reported by /api/health
 * - Honest Remote Task Dispatch & Offline/Waiting Audit Logs
 */
@Composable
fun PersonalHostHubDialog(
    controllerIdentity: LocalDeviceIdentity,
    devices: List<RemoteDeviceBridgeConfig>,
    taskLogs: List<RemoteTaskDispatchLog>,
    onPairFromQrUri: (rawUri: String) -> String,
    onPairManualHost: (
        name: String,
        platform: RemoteOsPlatform,
        lanUrl: String,
        vpnUrl: String,
        relayUrl: String,
        token: String,
        mode: RemoteTransportMode
    ) -> Unit,
    onUpdateTransportMode: (deviceId: String, mode: RemoteTransportMode) -> Unit,
    onToggleHostCapability: (deviceId: String, cap: HostCapabilityScope) -> Unit,
    onToggleHostRevocation: (deviceId: String, revoked: Boolean) -> Unit,
    onProbeHost: (deviceId: String) -> Unit,
    onDispatchTask: (deviceId: String, action: String, target: String) -> Unit,
    onRemoveHost: (deviceId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Hosts & QR Pair, 1 = Dispatch & Logs, 2 = Host Setup

    // Tab 0 pairing state
    var qrInput by remember { mutableStateOf("") }
    var qrFeedback by remember { mutableStateOf<String?>(null) }
    var showManualForm by remember { mutableStateOf(false) }
    var manualName by remember { mutableStateOf("") }
    var manualOs by remember { mutableStateOf(RemoteOsPlatform.WINDOWS) }
    var manualLan by remember { mutableStateOf("http://192.168.1.50:7742") }
    var manualVpn by remember { mutableStateOf("") }
    var manualRelay by remember { mutableStateOf("") }
    var manualToken by remember { mutableStateOf("") }
    var manualMode by remember { mutableStateOf(RemoteTransportMode.AUTO_FAILOVER) }

    // Tab 1 dispatch state
    var selectedHostId by remember(devices) { mutableStateOf(devices.firstOrNull()?.id) }
    var dispatchAction by remember { mutableStateOf("system-info") }
    var dispatchTarget by remember { mutableStateOf("") }

    // Tab 2 installer state
    var installerOs by remember { mutableStateOf(RemoteOsPlatform.WINDOWS) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.canvasDeep,
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
                    Text("Ritav Personal Host & Remote", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Controller ${controllerIdentity.deviceId} • FP ${controllerIdentity.publicFingerprintSha256.take(12)}… • ${devices.size} paired",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabRow(selectedTabIndex = activeTab, containerColor = Color.Transparent) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Hosts (${devices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("host_tab_hosts")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Dispatch (${taskLogs.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("host_tab_dispatch")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { Text("Installer", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("host_tab_installer")
                    )
                }

                when (activeTab) {
                    0 -> HostsAndQrTab(
                        devices = devices,
                        qrInput = qrInput,
                        onQrInputChange = { qrInput = it },
                        qrFeedback = qrFeedback,
                        onSubmitQr = {
                            val msg = onPairFromQrUri(qrInput)
                            qrFeedback = msg
                            if (msg.startsWith("Paired")) qrInput = ""
                        },
                        showManualForm = showManualForm,
                        onToggleManual = { showManualForm = !showManualForm },
                        manualName = manualName,
                        onManualNameChange = { manualName = it },
                        manualOs = manualOs,
                        onManualOsChange = { manualOs = it },
                        manualLan = manualLan,
                        onManualLanChange = { manualLan = it },
                        manualVpn = manualVpn,
                        onManualVpnChange = { manualVpn = it },
                        manualRelay = manualRelay,
                        onManualRelayChange = { manualRelay = it },
                        manualToken = manualToken,
                        onManualTokenChange = { manualToken = it },
                        manualMode = manualMode,
                        onManualModeChange = { manualMode = it },
                        onSaveManual = {
                            onPairManualHost(manualName, manualOs, manualLan, manualVpn, manualRelay, manualToken, manualMode)
                            manualName = ""
                            manualToken = ""
                            showManualForm = false
                        },
                        onUpdateTransportMode = onUpdateTransportMode,
                        onToggleCapability = onToggleHostCapability,
                        onToggleRevoke = onToggleHostRevocation,
                        onProbeHost = onProbeHost,
                        onRemoveHost = onRemoveHost
                    )

                    1 -> RemoteDispatchAndLogsTab(
                        devices = devices,
                        taskLogs = taskLogs,
                        selectedHostId = selectedHostId,
                        onSelectHost = { selectedHostId = it },
                        action = dispatchAction,
                        onSelectAction = { dispatchAction = it },
                        target = dispatchTarget,
                        onTargetChange = { dispatchTarget = it },
                        onDispatch = {
                            val hid = selectedHostId ?: return@RemoteDispatchAndLogsTab
                            onDispatchTask(hid, dispatchAction, dispatchTarget)
                        }
                    )

                    2 -> HostInstallerTab(
                        controllerIdentity = controllerIdentity,
                        selectedOs = installerOs,
                        onSelectOs = { installerOs = it },
                        copiedNotice = copiedNotice,
                        onCopyText = { label, text ->
                            clipboard.setText(AnnotatedString(text))
                            copiedNotice = "Copied $label to clipboard."
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("personal_host_dialog_close")) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun HostsAndQrTab(
    devices: List<RemoteDeviceBridgeConfig>,
    qrInput: String,
    onQrInputChange: (String) -> Unit,
    qrFeedback: String?,
    onSubmitQr: () -> Unit,
    showManualForm: Boolean,
    onToggleManual: () -> Unit,
    manualName: String,
    onManualNameChange: (String) -> Unit,
    manualOs: RemoteOsPlatform,
    onManualOsChange: (RemoteOsPlatform) -> Unit,
    manualLan: String,
    onManualLanChange: (String) -> Unit,
    manualVpn: String,
    onManualVpnChange: (String) -> Unit,
    manualRelay: String,
    onManualRelayChange: (String) -> Unit,
    manualToken: String,
    onManualTokenChange: (String) -> Unit,
    manualMode: RemoteTransportMode,
    onManualModeChange: (RemoteTransportMode) -> Unit,
    onSaveManual: () -> Unit,
    onUpdateTransportMode: (String, RemoteTransportMode) -> Unit,
    onToggleCapability: (String, HostCapabilityScope) -> Unit,
    onToggleRevoke: (String, Boolean) -> Unit,
    onProbeHost: (String) -> Unit,
    onRemoveHost: (String) -> Unit
) {
    val glass = LocalRitavGlass.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        // Signed QR URI Pairing Box
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glass.glassTop,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Signed QR Pairing URI (ritav-pair://v1)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricCyan)
                    OutlinedTextField(
                        value = qrInput,
                        onValueChange = onQrInputChange,
                        placeholder = { Text("Paste ritav-pair://v1?... from your computer") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("host_qr_uri_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onSubmitQr,
                            enabled = qrInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("host_qr_pair_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF06101B))
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verify & Pair QR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(onClick = onToggleManual, modifier = Modifier.testTag("host_toggle_manual_btn")) {
                            Text(if (showManualForm) "Hide" else "+ Manual")
                        }
                    }
                    if (!qrFeedback.isNullOrBlank()) {
                        Text(
                            text = qrFeedback,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (qrFeedback.startsWith("Paired")) VerifiedMint else BiolumCoral
                        )
                    }
                }
            }
        }

        if (showManualForm) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Multi-Transport Personal Host Config", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RemoteOsPlatform.entries.forEach { os ->
                                FilterChip(selected = manualOs == os, onClick = { onManualOsChange(os) }, label = { Text(os.label) })
                            }
                        }
                        OutlinedTextField(value = manualName, onValueChange = onManualNameChange, label = { Text("Host Name (e.g. Dev Workstation)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = manualLan, onValueChange = onManualLanChange, label = { Text("LAN Direct URL (http://192.168.x.x:7742)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = manualVpn, onValueChange = onManualVpnChange, label = { Text("VPN / Tailscale Mesh URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = manualRelay, onValueChange = onManualRelayChange, label = { Text("HTTPS Encrypted Relay URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = manualToken, onValueChange = onManualTokenChange, label = { Text("Pairing Secret Token (stored in Keystore)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RemoteTransportMode.entries.forEach { tm ->
                                FilterChip(selected = manualMode == tm, onClick = { onManualModeChange(tm) }, label = { Text(tm.label, style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                        Button(
                            onClick = onSaveManual,
                            enabled = (manualLan.isNotBlank() || manualVpn.isNotBlank() || manualRelay.isNotBlank()) && manualToken.length >= 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("host_save_manual_btn")
                        ) {
                            Text("Save Paired Host (Keystore Vault)")
                        }
                    }
                }
            }
        }

        if (devices.isEmpty()) {
            item {
                Text(
                    text = "No Personal Hosts paired yet. Paste a signed 'ritav-pair://v1?...' QR URI or add a LAN/VPN/Relay host above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                val statusTint = when {
                    dev.revoked || dev.hostStatus == RemoteHostStatus.REVOKED -> BiolumCoral
                    dev.hostStatus == RemoteHostStatus.ONLINE || dev.isConnected -> VerifiedMint
                    else -> SolarAmber
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, statusTint.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Computer, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${dev.name} (${dev.platform.label})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${if (dev.revoked) "REVOKED" else dev.hostStatus.label} • ${dev.transportMode.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusTint
                                )
                            }
                            IconButton(onClick = { onProbeHost(dev.id) }, modifier = Modifier.testTag("probe_host_${dev.id}")) {
                                Icon(Icons.Default.Refresh, contentDescription = "Probe Host", tint = ElectricCyan)
                            }
                            IconButton(
                                onClick = { onToggleRevoke(dev.id, !dev.revoked) },
                                modifier = Modifier.testTag("revoke_host_${dev.id}")
                            ) {
                                Icon(
                                    imageVector = if (dev.revoked) Icons.Default.Restore else Icons.Default.Block,
                                    contentDescription = if (dev.revoked) "Unblock host on this controller" else "Block host on this controller",
                                    tint = if (dev.revoked) VerifiedMint else SolarAmber
                                )
                            }
                            IconButton(onClick = { onRemoveHost(dev.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove Host", tint = BiolumCoral)
                            }
                        }

                        if (dev.lastStatusNote.isNotBlank()) {
                            Text(dev.lastStatusNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Transport Mode Selector
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RemoteTransportMode.entries.forEach { tm ->
                                FilterChip(
                                    selected = dev.transportMode == tm,
                                    onClick = { onUpdateTransportMode(dev.id, tm) },
                                    label = { Text(tm.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        // These chips control this Android controller only. The desktop host has
                        // an independent owner allowlist; an action needs permission on both sides.
                        val hostGrants = dev.hostGrantedCapabilities
                        val effective = hostGrants?.filter { it in dev.allowedCapabilities }.orEmpty()
                        Text("Controller-side scopes (local):", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Text(
                            text = "Desktop host grants: " + (hostGrants?.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: if (hostGrants == null) "unknown — tap Ping" else "none"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Effective intersection: " + (effective.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: "none"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (effective.isEmpty()) SolarAmber else VerifiedMint
                        )
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HostCapabilityScope.entries.forEach { cap ->
                                val granted = cap in dev.allowedCapabilities
                                FilterChip(
                                    selected = granted,
                                    onClick = { onToggleCapability(dev.id, cap) },
                                    label = { Text(cap.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteDispatchAndLogsTab(
    devices: List<RemoteDeviceBridgeConfig>,
    taskLogs: List<RemoteTaskDispatchLog>,
    selectedHostId: String?,
    onSelectHost: (String) -> Unit,
    action: String,
    onSelectAction: (String) -> Unit,
    target: String,
    onTargetChange: (String) -> Unit,
    onDispatch: () -> Unit
) {
    val glass = LocalRitavGlass.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glass.glassTop,
                border = BorderStroke(1.dp, glass.dockBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Dispatch Remote Task (Honest Execution)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricCyan)
                    if (devices.isEmpty()) {
                        Text("Pair a host first on the 'Hosts' tab.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            devices.forEach { d ->
                                FilterChip(selected = selectedHostId == d.id, onClick = { onSelectHost(d.id) }, label = { Text(d.name) })
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "system-info" to "Telemetry",
                                "open-app" to "Open App",
                                "open-url" to "Open URL",
                                "run-command" to "Terminal"
                            ).forEach { (key, label) ->
                                FilterChip(selected = action == key, onClick = { onSelectAction(key) }, label = { Text(label) })
                            }
                        }
                        if (action != "system-info") {
                            OutlinedTextField(
                                value = target,
                                onValueChange = onTargetChange,
                                label = { Text("Target App / URL / Read-only Diagnostic") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (action == "run-command") {
                                Text(
                                    "For safety, only a few read-only diagnostics are accepted. Shell scripts and arbitrary commands are disabled.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onDispatch,
                            enabled = selectedHostId != null && (action == "system-info" || target.isNotBlank()),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dispatch_remote_task_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color(0xFF06101B))
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dispatch Over Active Transport")
                        }
                    }
                }
            }
        }

        if (taskLogs.isEmpty()) {
            item {
                Text(
                    text = "No remote task logs yet. Offline hosts always report WAITING_OFFLINE transparently and never fake execution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(taskLogs, key = { it.id }) { log ->
                val tint = when (log.status) {
                    "EXECUTED" -> VerifiedMint
                    "WAITING_OFFLINE" -> SolarAmber
                    else -> BiolumCoral
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${log.deviceName} • ${log.action}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (log.encryptedEnvelopeUsed) "${log.status} • E2EE" else log.status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tint
                            )
                        }
                        Text(
                            text = "${log.transportUsed} • ${log.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(log.outputPreview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun HostInstallerTab(
    controllerIdentity: LocalDeviceIdentity,
    selectedOs: RemoteOsPlatform,
    onSelectOs: (RemoteOsPlatform) -> Unit,
    copiedNotice: String?,
    onCopyText: (label: String, text: String) -> Unit
) {
    val glass = LocalRitavGlass.current
    val snippet = remember(selectedOs, controllerIdentity) {
        PersonalHostEngine.buildPersonalHostInstallerSnippet(selectedOs, controllerIdentity)
    }
    val visualMatrix = remember(controllerIdentity.publicFingerprintSha256) {
        PersonalHostEngine.generatePairingVisualMatrix(
            "${controllerIdentity.deviceId}:${controllerIdentity.publicFingerprintSha256}"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = glass.glassTop,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Canvas(modifier = Modifier.size(64.dp)) {
                    val rows = visualMatrix.size
                    val cellW = size.width / rows
                    val cellH = size.height / rows
                    drawRect(Color.White)
                    for (r in 0 until rows) {
                        for (c in 0 until rows) {
                            if (visualMatrix[r][c]) {
                                drawRect(
                                    color = Color(0xFF06101B),
                                    topLeft = Offset(c * cellW, r * cellH),
                                    size = Size(cellW, cellH)
                                )
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = VerifiedMint, modifier = Modifier.size(14.dp))
                        Text("Controller Cryptographic Identity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("ID: ${controllerIdentity.deviceId}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = ElectricCyan)
                    Text("SHA-256: ${controllerIdentity.publicFingerprintSha256.take(20)}…", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RemoteOsPlatform.entries.forEach { os ->
                FilterChip(selected = selectedOs == os, onClick = { onSelectOs(os) }, label = { Text(os.label) })
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = glass.glassTop,
            border = BorderStroke(1.dp, glass.dockBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = SolarAmber, modifier = Modifier.size(16.dp))
                    Text("${selectedOs.label} Personal Host Command", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                OutlinedButton(
                    onClick = { onCopyText("${selectedOs.label} Host Command", snippet) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Setup Command")
                }
            }
        }

        if (!copiedNotice.isNullOrBlank()) {
            Text(copiedNotice, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = VerifiedMint.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = VerifiedMint, modifier = Modifier.size(16.dp))
                Text(
                    text = "Direct control uses a strong pairing token and timestamped HMAC-SHA256 signed requests with replay protection. The desktop host is local-only by default; prefer a private VPN such as Tailscale for remote access. The current desktop bridge does not provide a public internet relay or TLS endpoint.",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
