package ai.ritav.agiagent.ui.chat

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import ai.ritav.agiagent.data.ProjectWorkspaceManager
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.ProjectArtifactFile
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import java.io.File

enum class WorkspaceStudioTab(val label: String) {
    LIVE_PREVIEW("Live Preview"),
    FILES("Project Files"),
    EXPORT_ZIP("Download .ZIP")
}

/**
 * Full-screen Project Code Explorer, Interactive Web/App Live Preview (WebView),
 * and Play-Compliant .ZIP Downloader / Sharer (SAF CreateDocument + FileProvider).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProjectArtifactsAndPreviewDialog(
    project: Project,
    artifacts: List<ProjectArtifactFile>,
    initialTab: WorkspaceStudioTab = WorkspaceStudioTab.LIVE_PREVIEW,
    focusedHtmlOverride: String? = null,
    reducedMotion: Boolean = false,
    onBuildZipBytes: () -> ByteArray?,
    onCreateShareableZip: () -> File?,
    onSaveEditedArtifact: ((artifactId: String, newContent: String) -> Unit)? = null,
    onDeleteArtifact: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val glass = LocalRitavGlass.current

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedFileId by remember(artifacts) { mutableStateOf(artifacts.firstOrNull()?.id) }
    var mobileViewport by remember { mutableStateOf(true) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var copiedFileNotice by remember { mutableStateOf(false) }
    var isEditingCode by remember(selectedFileId) { mutableStateOf(false) }
    var draftCodeContent by remember(selectedFileId) { mutableStateOf("") }

    val selectedFile = remember(artifacts, selectedFileId) {
        artifacts.firstOrNull { it.id == selectedFileId } ?: artifacts.firstOrNull()
    }

    val liveHtml = remember(project.name, artifacts, focusedHtmlOverride, selectedFile?.id) {
        if (!focusedHtmlOverride.isNullOrBlank()) {
            focusedHtmlOverride
        } else {
            ProjectWorkspaceManager.buildLiveWebPreviewHtml(
                projectName = project.name,
                artifacts = artifacts,
                focusedArtifact = selectedFile?.takeIf { it.isPreviewableWeb }
            )
        }
    }

    // Play-Policy Compliant SAF Document Saver (zero broad storage permissions needed!)
    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            val bytes = onBuildZipBytes()
            if (bytes != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    exportStatus = "Saved .ZIP (${(bytes.size / 1024).coerceAtLeast(1)} KB) to your chosen folder!"
                }.onFailure { err ->
                    exportStatus = "Could not write ZIP: ${err.message}"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("project_artifacts_preview_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = glass.dockFill,
                    border = BorderStroke(1.dp, glass.dockBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Web, null, tint = glass.neonCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${project.name} • Code & Live Preview",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${artifacts.size} local file(s) • Interactive WebView + .ZIP Export",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.neonCyan
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_preview_dialog_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                // 3-Tab Switcher
                TabRow(selectedTabIndex = activeTab.ordinal) {
                    WorkspaceStudioTab.entries.forEach { tab ->
                        val title = if (tab == WorkspaceStudioTab.FILES) "${tab.label} (${artifacts.size})" else tab.label
                        Tab(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("workspace_tab_${tab.name}")
                        )
                    }
                }

                when (activeTab) {
                    WorkspaceStudioTab.LIVE_PREVIEW -> {
                        // Preview Controls Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiveStatusBeacon(
                                label = "INTERACTIVE LIVE RUN",
                                tint = glass.neonMint,
                                reducedMotion = reducedMotion
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = mobileViewport,
                                    onClick = { mobileViewport = true },
                                    label = { Text("Mobile", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, null, modifier = Modifier.size(14.dp)) }
                                )
                                FilterChip(
                                    selected = !mobileViewport,
                                    onClick = { mobileViewport = false },
                                    label = { Text("Full", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = { Icon(Icons.Default.DesktopWindows, null, modifier = Modifier.size(14.dp)) }
                                )
                                IconButton(
                                    onClick = { reloadNonce++ },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Reload Preview", tint = glass.neonCyan)
                                }
                            }
                        }

                        // Live Interactive WebView Container
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, glass.neonCyan.copy(alpha = 0.55f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .then(
                                        if (mobileViewport) Modifier.widthIn(max = 410.dp).fillMaxWidth()
                                        else Modifier.fillMaxWidth()
                                    )
                                    .fillMaxHeight()
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.allowFileAccess = false
                                            settings.allowContentAccess = false
                                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                            webViewClient = WebViewClient()
                                            webChromeClient = WebChromeClient()
                                        }
                                    },
                                    update = { webView ->
                                        val tagKey = "$reloadNonce:${liveHtml.hashCode()}"
                                        if (webView.tag != tagKey) {
                                            webView.tag = tagKey
                                            webView.loadDataWithBaseURL(
                                                "https://ritav.local/",
                                                liveHtml,
                                                "text/html",
                                                "UTF-8",
                                                null
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("live_interactive_webview")
                                )
                            }
                        }

                        // Quick bottom action bar inside Preview tab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { activeTab = WorkspaceStudioTab.FILES },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Code, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("View Source")
                            }
                            Button(
                                onClick = { activeTab = WorkspaceStudioTab.EXPORT_ZIP },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FolderZip, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download .ZIP")
                            }
                        }
                    }

                    WorkspaceStudioTab.FILES -> {
                        if (artifacts.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Code, null, tint = glass.neonCyan, modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No generated project files yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Ask any agent to build a website, app screen, backend API, or script — every generated code file automatically appears here!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Selectable File Chips Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    artifacts.forEach { file ->
                                        FilterChip(
                                            selected = file.id == selectedFile?.id,
                                            onClick = {
                                                selectedFileId = file.id
                                                copiedFileNotice = false
                                            },
                                            label = { Text(file.relativePath, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("artifact_file_chip_${file.id}")
                                        )
                                    }
                                }

                                selectedFile?.let { file ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.relativePath,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = glass.neonCyan
                                            )
                                            Text(
                                                text = "${file.language.uppercase()} • ${file.content.lines().size} lines • by ${file.createdByAgent}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (onSaveEditedArtifact != null) {
                                                if (isEditingCode) {
                                                    Button(
                                                        onClick = {
                                                            onSaveEditedArtifact(file.id, draftCodeContent)
                                                            isEditingCode = false
                                                            reloadNonce++
                                                            if (file.isPreviewableWeb) activeTab = WorkspaceStudioTab.LIVE_PREVIEW
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("save_edited_artifact_btn")
                                                    ) {
                                                        Icon(Icons.Default.Save, null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text(if (file.isPreviewableWeb) "Save & Run" else "Save", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                } else {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            draftCodeContent = file.content
                                                            isEditingCode = true
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("edit_artifact_code_btn")
                                                    ) {
                                                        Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text("Edit", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            if (file.isPreviewableWeb && !isEditingCode) {
                                                FilledTonalButton(
                                                    onClick = { activeTab = WorkspaceStudioTab.LIVE_PREVIEW },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Preview", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            if (!isEditingCode) {
                                                FilledTonalButton(
                                                    onClick = {
                                                        clipboard.setText(AnnotatedString(file.content))
                                                        copiedFileNotice = true
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (copiedFileNotice) "Copied ✓" else "Copy", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            IconButton(
                                                onClick = { onDeleteArtifact(file.id) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete File", tint = glass.neonCoral, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }

                                    // Inline Live Code Editor (Canvas/Artifact style) OR Line-Numbered Code Viewer
                                    if (isEditingCode) {
                                        OutlinedTextField(
                                            value = draftCodeContent,
                                            onValueChange = { draftCodeContent = it },
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .testTag("artifact_code_editor_field")
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = ObsidianCanvas,
                                            border = BorderStroke(1.dp, glass.neonCyan.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                        ) {
                                            val lines = remember(file.content) { file.content.lines() }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(rememberScrollState())
                                                    .horizontalScroll(rememberScrollState())
                                                    .padding(12.dp)
                                            ) {
                                                lines.forEachIndexed { idx, lineText ->
                                                    Row {
                                                        Text(
                                                            text = String.format("%3d  ", idx + 1),
                                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                            color = Color(0xFF64748B)
                                                        )
                                                        Text(
                                                            text = lineText,
                                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                            color = Color(0xFFE6F4FF)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    WorkspaceStudioTab.EXPORT_ZIP -> {
                        val zipFileName = remember(project.name) {
                            ProjectWorkspaceManager.suggestedZipFileName(project.name)
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = glass.neonMint.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, glass.neonMint.copy(alpha = 0.50f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.FolderZip, null, tint = glass.neonMint, modifier = Modifier.size(24.dp))
                                            Text(
                                                text = zipFileName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "Packages README.md, project_manifest.json, and all ${artifacts.size} generated project file(s) cleanly into a standard .ZIP archive.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            item {
                                Button(
                                    onClick = { saveZipLauncher.launch(zipFileName) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("save_project_zip_btn")
                                ) {
                                    Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Download / Save .ZIP to Phone")
                                }
                            }

                            item {
                                OutlinedButton(
                                    onClick = {
                                        val zipFile = onCreateShareableZip()
                                        if (zipFile != null) {
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    zipFile
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/zip"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    putExtra(Intent.EXTRA_SUBJECT, "${project.name} Project Archive")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share Project .ZIP"))
                                                exportStatus = "Opened share sheet for ${zipFile.name}!"
                                            }.onFailure { err ->
                                                exportStatus = "Share failed: ${err.message}"
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("share_project_zip_btn")
                                ) {
                                    Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Share .ZIP (WhatsApp, Drive, Telegram, Email)")
                                }
                            }

                            exportStatus?.let { msg ->
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = glass.neonCyan.copy(alpha = 0.14f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = msg,
                                            modifier = Modifier.padding(10.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = glass.neonCyan,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "Archive Contents (${artifacts.size + 2} entries):",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            item {
                                ArchiveEntryRow(path = "README.md", meta = "Auto-generated project guide")
                            }
                            item {
                                ArchiveEntryRow(path = "project_manifest.json", meta = "Project metadata manifest")
                            }
                            items(artifacts, key = { it.id }) { art ->
                                ArchiveEntryRow(
                                    path = art.relativePath,
                                    meta = "${art.language.uppercase()} • ${art.content.length} chars • ${art.createdByAgent}"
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
private fun ArchiveEntryRow(path: String, meta: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = path,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
