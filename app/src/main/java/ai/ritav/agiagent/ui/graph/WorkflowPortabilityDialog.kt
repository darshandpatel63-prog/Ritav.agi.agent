package ai.ritav.agiagent.ui.graph

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.WorkflowPortabilityManager
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.VerifiedMint

/**
 * Versioned Workflow JSON Export & Validated Import Dialog (Blueprint Section 3.5 & 9.5).
 * Uses Android Storage Access Framework (CreateDocument / OpenDocument) — zero broad storage permissions.
 * Strictly strips all API keys/secrets via Zero-Trust Secret Firewall before export.
 */
@Composable
fun WorkflowPortabilityDialog(
    projectId: String,
    projectName: String,
    exportJsonResult: Result<String>,
    onImportWorkflowJson: (rawJson: String, replaceCurrent: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf("export") } // "export" | "import"
    var statusNote by remember { mutableStateOf("") }
    var importJsonText by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }

    val exportedText = exportJsonResult.getOrNull().orEmpty()
    val exportErr = exportJsonResult.exceptionOrNull()?.message

    // Validate live preview on import tab
    val importPreview = remember(importJsonText, projectId) {
        if (importJsonText.isBlank()) null
        else WorkflowPortabilityManager.parseAndValidateImport(importJsonText, projectId)
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && exportedText.isNotBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(exportedText.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                statusNote = "Saved secret-free workflow JSON file via Android SAF."
            }.onFailure { err ->
                statusNote = "Save failed: ${err.message}"
            }
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.onSuccess { content ->
                importJsonText = content
                statusNote = "Loaded file (${content.length} chars) — review validation below."
            }.onFailure { err ->
                statusNote = "Open failed: ${err.message}"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ImportExport, null, tint = ElectricCyan)
                Text("Workflow JSON (v1)")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == "export",
                        onClick = { activeTab = "export"; statusNote = "" },
                        label = { Text("Export Graph") },
                        leadingIcon = { Icon(Icons.Default.Upload, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("workflow_tab_export")
                    )
                    FilterChip(
                        selected = activeTab == "import",
                        onClick = { activeTab = "import"; statusNote = "" },
                        label = { Text("Import JSON") },
                        leadingIcon = { Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("workflow_tab_import")
                    )
                }

                if (statusNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricCyan.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (activeTab == "export") {
                    Text(
                        text = "Secret-free versioned JSON for '$projectName'. All API keys & sensitive tokens are stripped automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (exportErr != null) {
                        Text(
                            text = exportErr,
                            style = MaterialTheme.typography.bodySmall,
                            color = BiolumCoral
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Ritav Workflow JSON", exportedText))
                                    statusNote = "Copied ${exportedText.length} chars to clipboard."
                                },
                                modifier = Modifier.weight(1f).testTag("copy_workflow_json_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy JSON")
                            }
                            Button(
                                onClick = {
                                    val slug = projectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "ritav" }
                                    saveFileLauncher.launch("${slug}_workflow.json")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).testTag("save_workflow_json_btn")
                            ) {
                                Icon(Icons.Default.Download, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save File")
                            }
                        }
                        OutlinedTextField(
                            value = exportedText.take(4000),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Schema v1 Preview (${exportedText.length} chars)") },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            minLines = 6,
                            maxLines = 10,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(
                        text = "Load a '.json' Ritav workflow file via Android File Picker or paste JSON below. Every node & wire is schema-validated before import.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { openFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("open_workflow_file_btn")
                    ) {
                        Icon(Icons.Default.FileOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Workflow JSON File (SAF)")
                    }
                    OutlinedTextField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        label = { Text("Paste Ritav Workflow JSON (v1)") },
                        placeholder = { Text("{\"schemaVersion\": 1, \"nodes\": [...], \"wires\": [...]}") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth().testTag("import_workflow_json_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !replaceExisting,
                            onClick = { replaceExisting = false },
                            label = { Text("Merge into Graph") }
                        )
                        FilterChip(
                            selected = replaceExisting,
                            onClick = { replaceExisting = true },
                            label = { Text("Replace Graph") }
                        )
                    }
                    importPreview?.let { previewRes ->
                        previewRes.onSuccess { parsed ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = VerifiedMint.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, VerifiedMint.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Valid Schema v${parsed.bundle.schemaVersion}: '${parsed.bundle.projectName}'",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VerifiedMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${parsed.remappedNodes.size} node(s) • ${parsed.remappedWires.size} wire(s) • ${parsed.remappedFrames.size} frame(s)",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    if (parsed.warnings.isNotEmpty()) {
                                        Text(
                                            text = parsed.warnings.joinToString(" "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }.onFailure { err ->
                            Text(
                                text = "Validation Error: ${err.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BiolumCoral
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeTab == "import") {
                Button(
                    onClick = {
                        onImportWorkflowJson(importJsonText, replaceExisting)
                        onDismiss()
                    },
                    enabled = importPreview?.isSuccess == true,
                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                    modifier = Modifier.testTag("confirm_import_workflow_btn")
                ) {
                    Text(if (replaceExisting) "Replace Graph" else "Import Nodes")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
