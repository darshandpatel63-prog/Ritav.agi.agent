package ai.ritav.agiagent.ui.governance

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.DesktopIntegrationCatalog
import ai.ritav.agiagent.data.DesktopIntegrationCategory
import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.RemoteOsPlatform
import ai.ritav.agiagent.viewmodel.PendingRemoteFileEditPreview
import ai.ritav.agiagent.viewmodel.PendingInkscapeSvgEdit
import ai.ritav.agiagent.viewmodel.RemoteFileBackupRecord
import ai.ritav.agiagent.viewmodel.RemoteFileBackupExport
import java.text.DateFormat
import java.util.Date
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import org.json.JSONObject

/**
 * Full Multi-OS Control Hub (Windows, macOS, Linux, iOS) secured by Zero-Trust Pairing Token.
 * Lets users pair their desktop/laptop/iOS devices running the Ritav Companion app and run real
 * OS actions directly from Android or via Agent Chat commands.
 */
@Composable
fun MultiOsRemoteControlSection(
    devices: List<RemoteDeviceBridgeConfig>,
    reducedMotion: Boolean,
    onAddDevice: (name: String, platform: RemoteOsPlatform, hostUrl: String, token: String) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onPingDevice: (String) -> Unit,
    onExecuteAction: (deviceId: String, action: String, target: String) -> Unit,
    pendingFileEditPreview: PendingRemoteFileEditPreview? = null,
    pendingInkscapeSvgEdit: PendingInkscapeSvgEdit? = null,
    onApplyInkscapeSvgEdit: () -> Unit = {},
    onRollbackInkscapeSvgEdit: () -> Unit = {},
    onDismissInkscapeSvgEdit: () -> Unit = {},
    onReopenInkscapeSvgEdit: () -> Unit = {},
    onPreviewFileEdit: (deviceId: String, target: String) -> Unit = { _, _ -> },
    onPreviewFilePatch: (deviceId: String, target: String) -> Unit = { _, _ -> },
    onApplyFileEdit: () -> Unit = {},
    onRollbackFileEdit: () -> Unit = {},
    onDismissFileEditPreview: () -> Unit = {},
    remoteFileBackups: List<RemoteFileBackupRecord> = emptyList(),
    backupRecoveryDeviceId: String? = null,
    backupRecoveryProjectPath: String = "",
    isLoadingRemoteFileBackups: Boolean = false,
    pendingRemoteFileBackupRestore: RemoteFileBackupRecord? = null,
    isRestoringRemoteFileBackup: Boolean = false,
    pendingRemoteFileBackupDelete: RemoteFileBackupRecord? = null,
    isDeletingRemoteFileBackup: Boolean = false,
    pendingRemoteFileBackupExport: RemoteFileBackupRecord? = null,
    isExportingRemoteFileBackup: Boolean = false,
    readyRemoteFileBackupExport: RemoteFileBackupExport? = null,
    onLoadRemoteFileBackups: (deviceId: String, projectPath: String) -> Unit = { _, _ -> },
    onLoadAllFileBackups: (deviceId: String) -> Unit = {},
    onRequestBackupRestore: (backupId: String) -> Unit = {},
    onConfirmBackupRestore: () -> Unit = {},
    onDismissBackupRestore: () -> Unit = {},
    onRequestBackupDelete: (backupId: String) -> Unit = {},
    onConfirmBackupDelete: () -> Unit = {},
    onDismissBackupDelete: () -> Unit = {},
    onRequestBackupExport: (backupId: String) -> Unit = {},
    onConfirmBackupExport: () -> Unit = {},
    onDismissBackupExport: () -> Unit = {},
    onBackupExportSaved: (Boolean) -> Unit = {},
    onOpenPersonalHostStudio: (() -> Unit)? = null
) {
    val glass = LocalRitavGlass.current
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showBackupRecoveryDialog by remember { mutableStateOf(false) }
    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val export = readyRemoteFileBackupExport
        if (uri != null && export != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri, "w")?.use { output ->
                    output.write(export.content.toByteArray(Charsets.UTF_8))
                } ?: error("Could not open the selected save location.")
            }.isSuccess
            onBackupExportSaved(saved)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Devices,
            title = "Ritav Personal Host & Remote Control",
            subtitle = "QR Pairing, LAN → VPN/Mesh → E2EE Relay, Host Permissions & Honest Offline Reporting.",
            tint = glass.neonCyan,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onOpenPersonalHostStudio != null) {
                        OutlinedButton(
                            onClick = onOpenPersonalHostStudio,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("open_personal_host_studio_btn")
                        ) {
                            Icon(Icons.Default.QrCode2, null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("QR & Relay", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("pair_remote_os_btn")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pair OS", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        )

        if (devices.isEmpty()) {
            SpatialGlassCard(accentColor = glass.neonCyan, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Control Windows, macOS, Linux & iOS from one agent workspace",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "1. Run the desktop host. It listens on 127.0.0.1 only by default.\n" +
                            "2. For phone access, explicitly enable a trusted private LAN or bind to your Tailscale IP; never port-forward this HTTP service publicly.\n" +
                            "3. Copy the pairing token from the desktop launch terminal, then add the host URL and token with 'Pair OS'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            devices.forEach { device ->
                RemoteOsDeviceCard(
                    device = device,
                    reducedMotion = reducedMotion,
                    onPing = { onPingDevice(device.id) },
                    onRemove = { onRemoveDevice(device.id) },
                    onExecute = { action, target -> onExecuteAction(device.id, action, target) },
                    onPreviewFileEdit = { target -> onPreviewFileEdit(device.id, target) },
                    onPreviewFilePatch = { target -> onPreviewFilePatch(device.id, target) },
                    onLoadFileBackups = { projectPath ->
                        showBackupRecoveryDialog = true
                        onLoadRemoteFileBackups(device.id, projectPath)
                    },
                    onLoadAllFileBackups = {
                        showBackupRecoveryDialog = true
                        onLoadAllFileBackups(device.id)
                    }
                )
            }
        }
    }


    if (showBackupRecoveryDialog) {
        AlertDialog(
            onDismissRequest = { if (!isLoadingRemoteFileBackups) showBackupRecoveryDialog = false },
            title = { Text(if (backupRecoveryProjectPath.isBlank()) "Protected backups — approved projects" else "Protected VS Code backups") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Host: " + (devices.firstOrNull { it.id == backupRecoveryDeviceId }?.name ?: "Paired desktop") +
                            (if (backupRecoveryProjectPath.isBlank()) "\nScope: all approved desktop project roots" else "\nProject: " + backupRecoveryProjectPath),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLoadingRemoteFileBackups) {
                        Text("Loading backup records from the desktop host…", style = MaterialTheme.typography.bodySmall)
                    } else if (remoteFileBackups.isEmpty()) {
                        Text(
                            if (backupRecoveryProjectPath.isBlank()) "No protected backups were found in approved project folders."
                            else "No protected backups were found for this approved project.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        remoteFileBackups.forEach { backup ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (backupRecoveryProjectPath.isBlank()) {
                                        Text(
                                            backup.projectPath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        backup.relativePath,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Saved: " + DateFormat.getDateTimeInstance().format(Date(backup.createdAtMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Original SHA-256: " + backup.originalSha256.take(16) +
                                            "\nApplied SHA-256: " + backup.appliedSha256.take(16) + "…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        when (backup.status) {
                                            "ready" -> "Ready — current file still matches the applied hash"
                                            "changed" -> "Restore blocked — the file has changed since this backup"
                                            else -> "Restore blocked — the source file is missing or unreadable"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (backup.canRollback) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    OutlinedButton(
                                        onClick = { onRequestBackupRestore(backup.backupId) },
                                        enabled = backup.canRollback && !isLoadingRemoteFileBackups && !isRestoringRemoteFileBackup &&
                                            !isDeletingRemoteFileBackup && !isExportingRemoteFileBackup,
                                        modifier = Modifier.fillMaxWidth().testTag("restore_remote_file_backup_${backup.backupId.take(8)}")
                                    ) {
                                        Text("Restore Original")
                                    }
                                    OutlinedButton(
                                        onClick = { onRequestBackupExport(backup.backupId) },
                                        enabled = !isLoadingRemoteFileBackups && !isExportingRemoteFileBackup &&
                                            !isDeletingRemoteFileBackup && !isRestoringRemoteFileBackup,
                                        modifier = Modifier.fillMaxWidth().testTag("export_remote_file_backup_${backup.backupId.take(8)}")
                                    ) {
                                        Text("Export Original")
                                    }
                                    OutlinedButton(
                                        onClick = { onRequestBackupDelete(backup.backupId) },
                                        enabled = !isLoadingRemoteFileBackups && !isDeletingRemoteFileBackup &&
                                            !isExportingRemoteFileBackup && !isRestoringRemoteFileBackup,
                                        modifier = Modifier.fillMaxWidth().testTag("delete_remote_file_backup_${backup.backupId.take(8)}")
                                    ) {
                                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Delete Backup")
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Backup listings contain metadata only. Export Original transfers one verified backup after confirmation and a save-location choice. Restore refuses to overwrite newer edits; Delete removes only the selected backup.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showBackupRecoveryDialog = false },
                    enabled = !isLoadingRemoteFileBackups
                ) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        backupRecoveryDeviceId?.let { id ->
                            if (backupRecoveryProjectPath.isBlank()) onLoadAllFileBackups(id)
                            else onLoadRemoteFileBackups(id, backupRecoveryProjectPath)
                        }
                    },
                    enabled = !isLoadingRemoteFileBackups && backupRecoveryDeviceId != null
                ) {
                    Text("Refresh")
                }
            }
        )
    }

    if (pendingRemoteFileBackupRestore != null) {
        AlertDialog(
            onDismissRequest = { if (!isRestoringRemoteFileBackup) onDismissBackupRestore() },
            title = { Text("Restore this original file?") },
            text = {
                Text(
                    "Project: ${pendingRemoteFileBackupRestore.projectPath}\nFile: '${pendingRemoteFileBackupRestore.relativePath}'\nRitav will restore this file from the protected backup on the paired desktop host. The current file must still match the SHA-256 recorded at apply time. Any newer edit causes the host to refuse the restore. This action replaces the current file with the backed-up original."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmBackupRestore,
                    enabled = !isRestoringRemoteFileBackup && !isDeletingRemoteFileBackup && !isExportingRemoteFileBackup,
                    modifier = Modifier.testTag("confirm_remote_file_backup_restore")
                ) {
                    Text(if (isRestoringRemoteFileBackup) "Restoring…" else "Restore Original")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBackupRestore,
                    enabled = !isRestoringRemoteFileBackup
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingRemoteFileBackupDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingRemoteFileBackup) onDismissBackupDelete() },
            title = { Text("Permanently delete this backup?") },
            text = {
                Text(
                    "Project: ${pendingRemoteFileBackupDelete.projectPath}\nFile: '${pendingRemoteFileBackupDelete.relativePath}'\nThis removes the selected protected original backup from the paired desktop host. The current project file is not changed, but this backup cannot be used for recovery after deletion."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmBackupDelete,
                    enabled = !isDeletingRemoteFileBackup && !isRestoringRemoteFileBackup && !isExportingRemoteFileBackup,
                    modifier = Modifier.testTag("confirm_remote_file_backup_delete")
                ) {
                    Text(if (isDeletingRemoteFileBackup) "Deleting…" else "Permanently Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBackupDelete,
                    enabled = !isDeletingRemoteFileBackup
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingRemoteFileBackupExport != null) {
        AlertDialog(
            onDismissRequest = { if (!isExportingRemoteFileBackup) onDismissBackupExport() },
            title = { Text("Export this original backup?") },
            text = {
                Text(
                    "Project: ${pendingRemoteFileBackupExport.projectPath}\nFile: '${pendingRemoteFileBackupExport.relativePath}'\nRitav will transfer the verified backup text from the paired desktop to this Android device. The backup is checked against its original SHA-256 and sensitive-content filters before export. Nothing is saved automatically or added to chat/workspace history. Continue only on a trusted private network."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmBackupExport,
                    enabled = !isExportingRemoteFileBackup && !isDeletingRemoteFileBackup && !isRestoringRemoteFileBackup,
                    modifier = Modifier.testTag("confirm_remote_file_backup_export")
                ) {
                    Text(if (isExportingRemoteFileBackup) "Verifying…" else "Verify & Prepare Export")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBackupExport,
                    enabled = !isExportingRemoteFileBackup
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (readyRemoteFileBackupExport != null) {
        AlertDialog(
            onDismissRequest = onDismissBackupExport,
            title = { Text("Save verified backup") },
            text = {
                Text(
                    "The backup passed SHA-256 and content checks. Choose a location on this device to save '${readyRemoteFileBackup.fileName}'. The file will be written only after you select a destination."
                )
            },
            confirmButton = {
                Button(
                    onClick = { backupExportLauncher.launch(readyRemoteFileBackup.fileName) },
                    modifier = Modifier.testTag("save_remote_file_backup_export")
                ) {
                    Text("Choose Save Location")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissBackupExport) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingFileEditPreview != null) {
        AlertDialog(
            onDismissRequest = {
                if (!pendingFileEditPreview.isApplying && !pendingFileEditPreview.isRollingBack) {
                    onDismissFileEditPreview()
                }
            },
            title = {
                Text(
                    when {
                        pendingFileEditPreview.backupId != null -> "VS Code edit applied"
                        pendingFileEditPreview.applyAttempted && !pendingFileEditPreview.isApplying -> "Check apply / recover"
                        else -> "Review VS Code edit preview"
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        when {
                            pendingFileEditPreview.backupId != null -> "APPLIED • SHA-256 VERIFIED • BACKUP READY"
                            pendingFileEditPreview.applyAttempted -> "APPLY RESULT NOT VERIFIED • RECOVERY AVAILABLE"
                            else -> "PREVIEW ONLY • NO FILE HAS BEEN CHANGED"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "File: " + pendingFileEditPreview.relativePath +
                            "\nCurrent SHA-256: " + pendingFileEditPreview.sourceSha256 +
                            "\nProposed SHA-256: " + pendingFileEditPreview.replacementSha256,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        pendingFileEditPreview.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (pendingFileEditPreview.backupId == null && pendingFileEditPreview.applyAttempted) {
                            "The apply request was sent but Android did not receive a verifiable result. Operation ID: " + pendingFileEditPreview.operationId +
                                "\nUse Check / Roll Back. The host restores only if its protected backup exists and the file still matches the proposed SHA-256; otherwise it refuses."
                        } else if (pendingFileEditPreview.backupId == null) {
                            "No file has changed yet. Apply requires a fresh confirmation; the preview expires after two minutes. The desktop host rechecks both SHA-256 values and creates a protected backup before replacing the file."
                        } else {
                            "The file was applied and verified. Backup ID: " + pendingFileEditPreview.backupId +
                                "\nRollback is allowed only while the file still matches the applied SHA-256. The protected backup is stored outside the project folder."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                if (pendingFileEditPreview.backupId != null ||
                    (pendingFileEditPreview.applyAttempted && !pendingFileEditPreview.isApplying)) {
                    OutlinedButton(
                        onClick = onRollbackFileEdit,
                        enabled = !pendingFileEditPreview.isApplying && !pendingFileEditPreview.isRollingBack,
                        modifier = Modifier.testTag("rollback_vscode_edit")
                    ) {
                        Text(
                            when {
                                pendingFileEditPreview.isRollingBack -> "Restoring…"
                                pendingFileEditPreview.backupId == null -> "Check / Roll Back"
                                else -> "Rollback to Original"
                            }
                        )
                    }
                } else if (pendingFileEditPreview.applySupported) {
                    Button(
                        onClick = onApplyFileEdit,
                        enabled = !pendingFileEditPreview.isApplying && !pendingFileEditPreview.isRollingBack,
                        modifier = Modifier.testTag("apply_vscode_edit")
                    ) {
                        Text(if (pendingFileEditPreview.isApplying) "Applying…" else "Apply Reviewed Edit")
                    }
                } else {
                    Text(
                        "Preview only — update desktop host to v1.6.0 for Apply/Rollback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissFileEditPreview,
                    enabled = !pendingFileEditPreview.isApplying && !pendingFileEditPreview.isRollingBack,
                    modifier = Modifier.testTag("close_vscode_edit_preview")
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (pendingInkscapeSvgEdit != null && pendingInkscapeSvgEdit.isVisible) {
        AlertDialog(
            onDismissRequest = {
                if (!pendingInkscapeSvgEdit.isApplying && !pendingInkscapeSvgEdit.isRollingBack) {
                    onDismissInkscapeSvgEdit()
                }
            },
            title = {
                Text(
                    when {
                        pendingInkscapeSvgEdit.backupId != null -> "Inkscape SVG applied"
                        pendingInkscapeSvgEdit.applyAttempted -> "Check SVG apply / recover"
                        else -> "Review Inkscape SVG replacement"
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        when {
                            pendingInkscapeSvgEdit.backupId != null -> "APPLIED • SHA-256 VERIFIED • PROTECTED BACKUP READY"
                            pendingInkscapeSvgEdit.applyAttempted -> "APPLY RESULT NOT VERIFIED • CHECK RECOVERY"
                            else -> "PREVIEW ONLY • NO SVG FILE HAS BEEN CHANGED"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "SVG: " + pendingInkscapeSvgEdit.path +
                            "\nCurrent SHA-256: " + pendingInkscapeSvgEdit.sourceSha256 +
                            "\nProposed SHA-256: " + pendingInkscapeSvgEdit.replacementSha256,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        pendingInkscapeSvgEdit.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        when {
                            pendingInkscapeSvgEdit.backupId != null ->
                                "A protected original SVG backup is stored outside the approved project roots. Rollback is one-use and refuses to overwrite newer SVG changes."
                            pendingInkscapeSvgEdit.applyAttempted ->
                                "The apply request was sent but its result was not verified. Check / Roll Back asks the host to verify the operation ID and restore only when the SVG still matches the proposed SHA-256."
                            else ->
                                "No write has occurred. Apply is a separate explicit action and this preview expires after two minutes. The desktop owner must independently grant file-content-write."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                if (pendingInkscapeSvgEdit.backupId != null ||
                    (pendingInkscapeSvgEdit.applyAttempted && !pendingInkscapeSvgEdit.isApplying)
                ) {
                    OutlinedButton(
                        onClick = onRollbackInkscapeSvgEdit,
                        enabled = !pendingInkscapeSvgEdit.isApplying && !pendingInkscapeSvgEdit.isRollingBack,
                        modifier = Modifier.testTag("rollback_inkscape_svg_edit")
                    ) {
                        Text(
                            when {
                                pendingInkscapeSvgEdit.isRollingBack -> "Restoring…"
                                pendingInkscapeSvgEdit.backupId == null -> "Check / Roll Back"
                                else -> "Rollback Original SVG"
                            }
                        )
                    }
                } else if (pendingInkscapeSvgEdit.applySupported) {
                    Button(
                        onClick = onApplyInkscapeSvgEdit,
                        enabled = !pendingInkscapeSvgEdit.isApplying && !pendingInkscapeSvgEdit.isRollingBack,
                        modifier = Modifier.testTag("apply_inkscape_svg_edit")
                    ) {
                        Text(if (pendingInkscapeSvgEdit.isApplying) "Applying…" else "Apply Reviewed SVG")
                    }
                } else {
                    Text(
                        "Preview only — update desktop host to Inkscape adapter v1.9.0 for Apply / Rollback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissInkscapeSvgEdit,
                    enabled = !pendingInkscapeSvgEdit.isApplying && !pendingInkscapeSvgEdit.isRollingBack,
                    modifier = Modifier.testTag("close_inkscape_svg_review")
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showAddDialog) {
        PairRemoteOsDeviceDialog(
            onPair = { name, platform, url, token ->
                onAddDevice(name, platform, url, token)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun RemoteOsDeviceCard(
    device: RemoteDeviceBridgeConfig,
    reducedMotion: Boolean,
    onPing: () -> Unit,
    onRemove: () -> Unit,
    onExecute: (action: String, target: String) -> Unit,
    onPreviewFileEdit: (target: String) -> Unit,
    onPreviewFilePatch: (target: String) -> Unit = {},
    onLoadFileBackups: (projectPath: String) -> Unit,
    onLoadAllFileBackups: () -> Unit = {}
) {
    val glass = LocalRitavGlass.current
    var commandInput by remember(device.id) { mutableStateOf("") }
    var projectPathInput by remember(device.id) { mutableStateOf("") }
    var projectAdapterId by remember(device.id) { mutableStateOf("") }
    var showProjectTrustDialog by remember(device.id) { mutableStateOf(false) }
    var projectRelativeFilePathInput by remember(device.id) { mutableStateOf("") }
    var projectReplacementContentInput by remember(device.id) { mutableStateOf("") }
    var creativeSvgReplacementContentInput by remember(device.id) { mutableStateOf("") }
    var projectStructuredPatchInput by remember(device.id) { mutableStateOf("") }
    var showFileReadTrustDialog by remember(device.id) { mutableStateOf(false) }
    var steamAppIdInput by remember(device.id) { mutableStateOf("") }
    var steamLaunchConfirmAppId by remember(device.id) { mutableStateOf<String?>(null) }
    val detectedAdapterIds = device.hostAdapters?.map { it.id }?.toSet()
    val supportsSteamLibrary = device.hostAdapters?.any {
        it.id == "steam" && it.version in setOf("1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
    } == true
    val supportedWorkspaceVerifierIds = setOf(
        "vscode", "android-studio", "intellij-idea", "pycharm", "webstorm", "rider",
        "blender", "unity", "godot", "unreal", "krita", "gimp", "inkscape", "audacity"
    )
    val supportedCreativeDocumentVerifierIds = setOf("blender", "krita", "gimp", "inkscape", "audacity")
    val supportedGameProjectVerifierIds = setOf("unity", "godot", "unreal")
    val supportsProjectWorkspaceVerification = device.hostAdapters?.any {
        it.id == projectAdapterId && when {
            projectAdapterId in setOf("vscode", "android-studio", "intellij-idea", "pycharm", "webstorm", "rider") ->
                it.version in setOf("1.3.0", "1.4.0", "1.5.0", "1.6.0", "1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
            projectAdapterId in supportedCreativeDocumentVerifierIds || projectAdapterId in supportedGameProjectVerifierIds ->
                it.version in setOf("1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
            else -> false
        }
    } == true && projectAdapterId in supportedWorkspaceVerifierIds
    val supportsVscodeFileRead = device.hostAdapters?.any {
        it.id == "vscode" && it.version in setOf("1.4.0", "1.5.0", "1.6.0", "1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
    } == true
    val supportsVscodeFileEditPreview = device.hostAdapters?.any {
        it.id == "vscode" && it.version in setOf("1.5.0", "1.6.0", "1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
    } == true
    val supportsVscodeBackupRecovery = device.hostAdapters?.any {
        it.id == "vscode" && it.version in setOf("1.6.0", "1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
    } == true
    val supportsVscodeHostWideBackupInventory = device.hostAdapters?.any {
        it.id == "vscode" && it.version in setOf("1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")
    } == true
    val desktopPresets = remember(device.platform, detectedAdapterIds) {
        val catalog = DesktopIntegrationCatalog.forPlatform(device.platform)
        if (detectedAdapterIds == null) catalog else catalog.filter { it.id in detectedAdapterIds }
    }
    val projectPresets = desktopPresets.filter {
        it.id in setOf("vscode", "android-studio", "intellij-idea", "blender", "krita", "gimp", "unreal", "godot")
    }
    val statusColor = if (device.isConnected) glass.neonMint else glass.neonAmber
    val hostCapabilities = device.hostGrantedCapabilities
    val effectiveCapabilities = hostCapabilities?.filter { it in device.allowedCapabilities }.orEmpty()
    val canUse: (HostCapabilityScope) -> Boolean = { capability ->
        !device.revoked &&
            capability in device.allowedCapabilities &&
            hostCapabilities?.contains(capability) == true
    }

    SpatialGlassCard(
        accentColor = statusColor,
        modifier = Modifier.fillMaxWidth().testTag("remote_device_card_${device.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (device.platform == RemoteOsPlatform.IOS) Icons.Default.PhoneIphone else Icons.Default.Computer,
                        contentDescription = device.platform.label,
                        tint = glass.neonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${device.name} • ${device.platform.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = device.hostUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LiveStatusBeacon(
                    label = if (device.isConnected) "ONLINE" else "STANDBY",
                    tint = statusColor,
                    reducedMotion = reducedMotion
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Unpair device", tint = glass.neonCoral, modifier = Modifier.size(18.dp))
                }
            }

            if (device.lastStatusNote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = device.lastStatusNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }

            Text(
                text = if (hostCapabilities == null) {
                    "Host grants: unknown • tap Ping to read the desktop allowlist"
                } else {
                    "Effective actions: " + (effectiveCapabilities.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: "none")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hostCapabilities == null || effectiveCapabilities.isEmpty()) glass.neonAmber else glass.neonMint
            )

            val reportedAdapters = device.hostAdapters
            Text(
                text = when {
                    reportedAdapters == null -> "Desktop adapters: not reported by this host"
                    reportedAdapters.isEmpty() -> "Desktop adapters: none detected • quick launch only"
                    else -> "Detected adapters (metadata only): " + reportedAdapters.joinToString { "${it.displayName} v${it.version}" }
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (reportedAdapters.isNullOrEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else glass.neonCyan
            )

            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = {
                    Text(
                        when (device.platform) {
                            RemoteOsPlatform.WINDOWS -> "App name, URL, or one read-only diagnostic (whoami/hostname/systeminfo)..."
                            RemoteOsPlatform.MACOS -> "App name, URL, or one read-only diagnostic (whoami/hostname/uname)..."
                            RemoteOsPlatform.LINUX -> "App name, URL, or one read-only diagnostic (whoami/hostname/uname)..."
                            RemoteOsPlatform.IOS -> "Shortcut name or URL (capability support varies)..."
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (desktopPresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Quick launch • installed catalog apps only; host owner must grant OPEN_APP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DesktopIntegrationCategory.entries.forEach { category ->
                        val categoryPresets = desktopPresets.filter { it.category == category }
                        if (categoryPresets.isNotEmpty()) {
                            Text(
                                category.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categoryPresets.forEach { preset ->
                                    val target = preset.targetFor(device.platform).orEmpty()
                                    FilterChip(
                                        selected = commandInput == target,
                                        onClick = { commandInput = target },
                                        enabled = canUse(HostCapabilityScope.OPEN_APP),
                                        label = { Text(preset.shortLabel, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (supportsSteamLibrary) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = glass.glassTop,
                    border = BorderStroke(1.dp, glass.dockBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            "Steam Library • read-only discovery",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.neonCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Scans Steam appmanifest files on this desktop and lists fully installed entries. No library files or game data are changed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Scanning requires the separate Read Steam Library permission on both controller and desktop host. Launching also requires Launch Apps.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { onExecute("steam-discover", "") },
                            enabled = canUse(HostCapabilityScope.STEAM_LIBRARY_READ),
                            modifier = Modifier.fillMaxWidth().testTag("steam_discover_library"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Scan Installed Games", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            "Scan results appear in this host's latest status and Personal Host → Dispatch logs. Copy an App ID from that list.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = steamAppIdInput,
                            onValueChange = { value ->
                                steamAppIdInput = value.filter { it.isDigit() }.take(10)
                            },
                            label = { Text("Installed Steam App ID") },
                            placeholder = { Text("e.g. 730") },
                            singleLine = true,
                            enabled = canUse(HostCapabilityScope.OPEN_APP),
                            modifier = Modifier.fillMaxWidth().testTag("steam_app_id_input")
                        )
                        Button(
                            onClick = { steamLaunchConfirmAppId = steamAppIdInput },
                            enabled = canUse(HostCapabilityScope.OPEN_APP) &&
                                steamAppIdInput.matches(Regex("^[1-9][0-9]{0,9}$")),
                            modifier = Modifier.fillMaxWidth().testTag("steam_review_game_launch")
                        ) {
                            Icon(Icons.Default.Launch, null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Review Game Launch", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (device.hostAdapters != null && projectPresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Open project • requires Workspace Files permission and owner-approved desktop folders",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        projectPresets.forEach { preset ->
                            FilterChip(
                                selected = projectAdapterId == preset.id,
                                onClick = { projectAdapterId = preset.id },
                                enabled = canUse(HostCapabilityScope.FILE_WORKSPACE),
                                label = { Text(preset.shortLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = projectPathInput,
                        onValueChange = { projectPathInput = it },
                        label = { Text(if (projectAdapterId == "inkscape") "Absolute SVG document path" else "Desktop project path") },
                        placeholder = { Text(if (projectAdapterId == "inkscape") "/approved/artwork/design.svg" else "Absolute path inside an approved host folder") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { showProjectTrustDialog = true },
                            enabled = projectAdapterId.isNotBlank() && projectAdapterId != "unity" &&
                                projectPathInput.isNotBlank() && canUse(HostCapabilityScope.FILE_WORKSPACE),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Open Approved Project", style = MaterialTheme.typography.labelSmall)
                        }
                        if (projectAdapterId in supportedWorkspaceVerifierIds) {
                            OutlinedButton(
                                onClick = {
                                    val payload = JSONObject()
                                        .put("adapterId", projectAdapterId)
                                        .put("path", projectPathInput.trim())
                                        .toString()
                                    onExecute("inspect-project", payload)
                                },
                                enabled = projectPathInput.isNotBlank() &&
                                    supportsProjectWorkspaceVerification &&
                                    canUse(HostCapabilityScope.FILE_WORKSPACE),
                                modifier = Modifier.fillMaxWidth().testTag("inspect_ide_workspace_readonly"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Verify Project / Document (read-only)", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (projectAdapterId in supportedWorkspaceVerifierIds) {
                        Text(
                            when {
                                !supportsProjectWorkspaceVerification ->
                                    "Read-only verification requires this app adapter to be reported by the paired desktop host. Update the desktop host and tap Ping to refresh its adapter list."
                                projectAdapterId in supportedCreativeDocumentVerifierIds ->
                                    "Creative-document verification reads at most a 4 KiB file header to check format signatures for Blender, Krita, GIMP, Inkscape or Audacity. It does not parse, edit, upload or execute document content."
                                projectAdapterId == "unity" ->
                                    "Unity verification checks the Assets and ProjectSettings directories plus a Unity project manifest, then lists bounded source/config metadata. Unity Hub project launching is not enabled here."
                                projectAdapterId == "godot" ->
                                    "Godot verification requires a regular project.godot manifest, inspects the configured main scene and bounded .tscn sections, and checks res:// resource references stay inside the approved project without symlinks. It does not read scripts, run the game, execute editor scripts or build."
                                projectAdapterId == "unreal" ->
                                    "Unreal verification reads one approved .uproject JSON manifest only, capped at 16 KiB and 512 lines. It validates bounded module, plugin and target-platform metadata but returns counts only; names, engine association and descriptions stay hidden. It does not launch Unreal Editor, run builds or execute scripts."
                                else ->
                                    "Bounded metadata-only verification identifies common project markers and source kinds. Gradle workspaces also inspect bounded libs.versions.toml library and plugin aliases, returning only counts and fixed recognized labels while hiding alias names, plugin IDs, coordinates and versions. JetBrains checks also report .idea directory and .iml module metadata. It does not read general source contents, run build commands or change project files; hidden, dependency, build and likely credential paths are skipped."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (projectAdapterId == "vscode") {
                        if (supportsVscodeFileRead) {
                            OutlinedTextField(
                                value = projectRelativeFilePathInput,
                                onValueChange = { projectRelativeFilePathInput = it },
                                label = { Text("One relative file path") },
                                placeholder = { Text("src/main.kt") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("read_vscode_file_relative_path")
                            )
                            OutlinedButton(
                                onClick = { showFileReadTrustDialog = true },
                                enabled = projectPathInput.isNotBlank() &&
                                    projectRelativeFilePathInput.isNotBlank() &&
                                    canUse(HostCapabilityScope.FILE_CONTENT_READ),
                                modifier = Modifier.fillMaxWidth().testTag("read_vscode_file_once"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Read One Selected File (read-only)", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedTextField(
                                value = projectReplacementContentInput,
                                onValueChange = { projectReplacementContentInput = it.take(8 * 1024) },
                                label = { Text("Proposed full-file replacement (UTF-8 text)") },
                                placeholder = { Text("Paste the complete proposed file content here") },
                                minLines = 4,
                                maxLines = 10,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("vscode_edit_replacement_content")
                            )
                            OutlinedTextField(
                                value = projectStructuredPatchInput,
                                onValueChange = { projectStructuredPatchInput = it.take(8 * 1024) },
                                label = { Text("Structured line patch (JSON array)") },
                                placeholder = { Text("""[{"startLine":2,"expectedLines":["old"],"replacementLines":["new"]}]""") },
                                minLines = 2,
                                maxLines = 5,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("vscode_structured_patch_json")
                            )
                            OutlinedButton(
                                onClick = {
                                    val payload = JSONObject()
                                        .put("adapterId", "vscode")
                                        .put("projectPath", projectPathInput.trim())
                                        .put("relativePath", projectRelativeFilePathInput.trim())
                                        .put("patch", org.json.JSONArray(projectStructuredPatchInput))
                                        .toString()
                                    onPreviewFilePatch(payload)
                                },
                                enabled = supportsVscodeFileEditPreview &&
                                    projectPathInput.isNotBlank() &&
                                    projectRelativeFilePathInput.isNotBlank() &&
                                    projectStructuredPatchInput.isNotBlank() &&
                                    projectStructuredPatchInput.toByteArray(Charsets.UTF_8).size <= 8 * 1024 &&
                                    runCatching { org.json.JSONArray(projectStructuredPatchInput) }.isSuccess &&
                                    canUse(HostCapabilityScope.FILE_CONTENT_WRITE),
                                modifier = Modifier.fillMaxWidth().testTag("preview_vscode_structured_patch"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Preview Structured Patch (no write)", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    val payload = JSONObject()
                                        .put("adapterId", "vscode")
                                        .put("projectPath", projectPathInput.trim())
                                        .put("relativePath", projectRelativeFilePathInput.trim())
                                        .put("replacementContent", projectReplacementContentInput)
                                        .toString()
                                    onPreviewFileEdit(payload)
                                },
                                enabled = supportsVscodeFileEditPreview &&
                                    projectPathInput.isNotBlank() &&
                                    projectRelativeFilePathInput.isNotBlank() &&
                                    projectReplacementContentInput.isNotBlank() &&
                                    projectReplacementContentInput.toByteArray(Charsets.UTF_8).size <= 8 * 1024 &&
                                    canUse(HostCapabilityScope.FILE_CONTENT_WRITE),
                                modifier = Modifier.fillMaxWidth().testTag("preview_vscode_file_edit"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Preview Proposed File Edit (no write)", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onLoadFileBackups(projectPathInput.trim()) },
                                enabled = supportsVscodeBackupRecovery &&
                                    projectPathInput.isNotBlank() &&
                                    canUse(HostCapabilityScope.FILE_CONTENT_WRITE),
                                modifier = Modifier.fillMaxWidth().testTag("find_vscode_file_backups"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Find Protected Backups", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                "Per-project backup recovery is available on host adapter v1.6.0 or newer. Enter the approved absolute desktop project path; the host validates and canonicalizes it. The list contains metadata only; restoring requires a separate confirmation and the current file must still match the applied SHA-256.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onLoadAllFileBackups,
                                enabled = supportsVscodeHostWideBackupInventory && canUse(HostCapabilityScope.FILE_CONTENT_WRITE),
                                modifier = Modifier.fillMaxWidth().testTag("find_all_approved_vscode_backups"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Scan All Approved Projects", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                if (supportsVscodeHostWideBackupInventory) {
                                    "Host-wide inventory scans only existing canonical projects inside desktop-owner approved roots. It shows metadata only, up to 20 records; backups whose project has moved outside the approved roots are hidden."
                                } else {
                                    "Host-wide inventory requires desktop host adapter v1.7.0. Per-project recovery remains available on v1.6.0."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Requires the separate Edit Project Files controller grant and file-content-write desktop-owner grant. Preview only: one existing UTF-8 file, maximum 8 KiB current file and 8 KiB proposed content. No file is changed.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Requires the separate Read Project File Contents controller grant and the desktop owner's file-content-read grant. One UTF-8 text file, maximum 16 KiB; no writes or execution.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                "One-file content inspection requires paired host adapter v1.4.0 or newer. Metadata-only workspace inspection remains available on v1.3.0.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (projectAdapterId == "inkscape") {
                        if (pendingInkscapeSvgEdit != null &&
                            pendingInkscapeSvgEdit.deviceId == device.id &&
                            !pendingInkscapeSvgEdit.isVisible
                        ) {
                            OutlinedButton(
                                onClick = onReopenInkscapeSvgEdit,
                                modifier = Modifier.fillMaxWidth().testTag("reopen_inkscape_svg_recovery")
                            ) {
                                Text(
                                    if (pendingInkscapeSvgEdit.backupId != null || pendingInkscapeSvgEdit.applyAttempted) {
                                        "Review / Recover Last SVG Edit"
                                    } else {
                                        "Review Pending SVG Preview"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        OutlinedTextField(
                            value = creativeSvgReplacementContentInput,
                            onValueChange = { creativeSvgReplacementContentInput = it.take(8 * 1024) },
                            label = { Text("Proposed complete SVG document") },
                            placeholder = { Text("Paste the complete replacement SVG markup") },
                            minLines = 4,
                            maxLines = 10,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("inkscape_svg_replacement_content")
                        )
                        OutlinedButton(
                            onClick = {
                                val payload = JSONObject()
                                    .put("adapterId", "inkscape")
                                    .put("path", projectPathInput.trim())
                                    .put("replacementContent", creativeSvgReplacementContentInput)
                                    .toString()
                                onExecute("preview-creative-document-edit", payload)
                            },
                            enabled = supportsProjectWorkspaceVerification &&
                                projectPathInput.isNotBlank() &&
                                creativeSvgReplacementContentInput.isNotBlank() &&
                                creativeSvgReplacementContentInput.toByteArray(Charsets.UTF_8).size <= 8 * 1024 &&
                                canUse(HostCapabilityScope.FILE_CONTENT_WRITE),
                            modifier = Modifier.fillMaxWidth().testTag("preview_inkscape_svg_edit"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Preview SVG Replacement (no write)", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            "Inkscape editing is limited to one approved uncompressed .svg (8 KiB). The preview blocks common active content. Apply requires a separate tap within two minutes, rechecks both hashes and creates an owner-private backup; rollback is allowed only while the file still matches the applied hash.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showProjectTrustDialog) {
                        AlertDialog(
                            onDismissRequest = { showProjectTrustDialog = false },
                            title = { Text("Open a trusted project?") },
                            text = {
                                Text(
                                    "Ritav will launch the selected editor with this project. Project files may contain scripts, plugins or tasks that can execute code or access files using the desktop account's normal permissions. Continue only when you trust this project and its source. The approved-folder check is not a sandbox."
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val payload = JSONObject()
                                            .put("adapterId", projectAdapterId)
                                            .put("path", projectPathInput.trim())
                                            .toString()
                                        showProjectTrustDialog = false
                                        onExecute("open-project", payload)
                                    },
                                    modifier = Modifier.testTag("confirm_trusted_project_open")
                                ) {
                                    Text("I Trust This Project — Open")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showProjectTrustDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                    if (showFileReadTrustDialog) {
                        AlertDialog(
                            onDismissRequest = { showFileReadTrustDialog = false },
                            title = { Text("Read this one project file?") },
                            text = {
                                Text(
                                    "Ritav will read only '${projectRelativeFilePathInput.trim()}' from the selected VS Code workspace and show the result in a temporary banner. It will not save the contents in chat history, workflow history or the host audit log, and it will not modify or execute the file. Hidden, credential-like, generated and dependency paths are blocked; known secret/payment patterns are filtered, but this is not a complete secret detector. The file is limited to 16 KiB and UTF-8 text. The read request is authenticated with the pairing token and HMAC, but the direct LAN HTTP response is not encrypted or independently signed. Use a trusted network or VPN. Continue only when you intend to reveal this file to the paired Android device."
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val payload = JSONObject()
                                            .put("adapterId", "vscode")
                                            .put("projectPath", projectPathInput.trim())
                                            .put("relativePath", projectRelativeFilePathInput.trim())
                                            .toString()
                                        showFileReadTrustDialog = false
                                        onExecute("read-project-file", payload)
                                    },
                                    modifier = Modifier.testTag("confirm_read_vscode_file")
                                ) {
                                    Text("Read This File Once")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showFileReadTrustDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                    Text(
                        "The paired host must set RITAV_ALLOWED_PROJECT_ROOTS. Opening an editor does not sandbox its later file access.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onPing,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ping", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = { onExecute("open-app", commandInput) },
                    enabled = commandInput.isNotBlank() && canUse(HostCapabilityScope.OPEN_APP),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Launch, null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open App", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onExecute("open-url", commandInput) },
                    enabled = commandInput.isNotBlank() && canUse(HostCapabilityScope.OPEN_URL),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Open URL", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onExecute("run-command", commandInput) },
                    enabled = commandInput.isNotBlank() && canUse(HostCapabilityScope.RUN_TERMINAL),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Terminal, null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Diagnostics", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { onExecute("system-info", "") },
                    enabled = canUse(HostCapabilityScope.SYSTEM_TELEMETRY),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("OS Info", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    steamLaunchConfirmAppId?.let { appId ->
        AlertDialog(
            onDismissRequest = { steamLaunchConfirmAppId = null },
            title = { Text("Launch this Steam game?") },
            text = {
                Text(
                    "Ritav will ask the paired desktop's Steam client to launch App ID $appId. Only an App ID found in the fully-installed local Steam library is accepted. No executable path, launch arguments, installation or background game control is sent."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        steamLaunchConfirmAppId = null
                        onExecute("steam-launch-game", appId)
                    },
                    enabled = canUse(HostCapabilityScope.OPEN_APP),
                    modifier = Modifier.testTag("steam_confirm_game_launch")
                ) { Text("Launch through Steam") }
            },
            dismissButton = {
                TextButton(onClick = { steamLaunchConfirmAppId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PairRemoteOsDeviceDialog(
    onPair: (name: String, platform: RemoteOsPlatform, hostUrl: String, token: String) -> Unit,
    onDismiss: () -> Unit
) {
    var platform by remember { mutableStateOf(RemoteOsPlatform.WINDOWS) }
    var name by remember { mutableStateOf("My Windows PC") }
    var hostUrl by remember { mutableStateOf("http://192.168.1.10:7742") }
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair Windows / macOS / Linux / iOS") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Select the target operating system and enter the LAN URL + Pairing Token displayed by Ritav Agi-Agent Companion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RemoteOsPlatform.entries.forEach { os ->
                        FilterChip(
                            selected = platform == os,
                            onClick = {
                                platform = os
                                if (name.startsWith("My ")) {
                                    name = "My ${os.label}"
                                }
                            },
                            label = { Text(os.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hostUrl,
                    onValueChange = { hostUrl = it },
                    label = { Text("LAN / Tailscale URL *") },
                    placeholder = { Text("http://192.168.1.10:7742") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Pairing Token (X-Ritav-Token) *") },
                    placeholder = { Text("Shown in Desktop / iOS Companion app") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onPair(name, platform, hostUrl, token) },
                enabled = hostUrl.isNotBlank() && token.isNotBlank()
            ) {
                Text("Pair & Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
