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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import ai.ritav.agiagent.data.PersonalHostEngine
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.coding.ComputerUseAndCodingStudioDialog
import ai.ritav.agiagent.ui.governance.AddScopedWebsiteDialog
import ai.ritav.agiagent.ui.governance.ComputerUseVerifierCard
import ai.ritav.agiagent.ui.governance.ConnectorMatrixCard
import ai.ritav.agiagent.ui.governance.GovernanceStudioDialog
import ai.ritav.agiagent.ui.governance.MultiOsRemoteControlSection
import ai.ritav.agiagent.ui.governance.PersonalHostHubDialog
import ai.ritav.agiagent.ui.governance.ProMaxApprovalCard
import ai.ritav.agiagent.ui.governance.RealAndroidAppRow
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

@Composable
fun ApprovalsConnectorsScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    var appQuery by remember { mutableStateOf("") }
    var approvalFilter by remember { mutableStateOf("ALL") } // ALL, PENDING, RESOLVED
    var showGovernanceStudio by remember { mutableStateOf(false) }
    var showPersonalHostDialog by remember { mutableStateOf(false) }
    var showCodingSandboxDialog by remember { mutableStateOf(false) }
    var governanceInitialTab by remember { mutableIntStateOf(0) }
    var addSiteForBrowser by remember { mutableStateOf<ConnectorEntry?>(null) }
    var selectedAppPkgs by remember { mutableStateOf<Set<String>>(emptySet()) }

    val allApprovals = uiState.workspace.approvals
    val filteredApprovals = remember(allApprovals, approvalFilter) {
        when (approvalFilter) {
            "PENDING" -> allApprovals.filter { it.resolvedChoice == null }
            "RESOLVED" -> allApprovals.filter { it.resolvedChoice != null }
            else -> allApprovals
        }
    }

    val connectors = uiState.workspace.connectors.filter { it.projectId == uiState.activeProject?.id }
    val browserConnectors = connectors.filter { it.kind.equals("Browser", ignoreCase = true) }
    val websiteConnectors = connectors.filter { it.kind.equals("Website", ignoreCase = true) }
    val otherConnectors = connectors.filter {
        !it.kind.equals("Browser", ignoreCase = true) && !it.kind.equals("Website", ignoreCase = true)
    }
    val connectedPackages = remember(connectors) { connectors.map { it.originOrPackage }.toSet() }

    val filteredApps = remember(uiState.discoveredApps, appQuery) {
        if (appQuery.isBlank()) uiState.discoveredApps.take(30)
        else uiState.discoveredApps.filter {
            it.appName.contains(appQuery, ignoreCase = true) ||
                it.packageName.contains(appQuery, ignoreCase = true)
        }.take(40)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("approvals_screen_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 0: Phase 6 Governance Hub (Multi-CEO Arbitration + Agent Factory v2)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpatialGlassCard(
                    accentColor = glass.neonAmber,
                    onClick = {
                        governanceInitialTab = 0
                        showGovernanceStudio = true
                    },
                    modifier = Modifier.weight(1f).testTag("open_multi_ceo_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Gavel, null, tint = glass.neonAmber, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Multi-CEO", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "${uiState.activeProjectCeos.size} CEO(s) • ${uiState.activeProjectCeoConflicts.count { it.resolvedDecision == null }} open conflict(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SpatialGlassCard(
                    accentColor = glass.neonCyan,
                    onClick = {
                        governanceInitialTab = 1
                        showGovernanceStudio = true
                    },
                    modifier = Modifier.weight(1f).testTag("open_agent_factory_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = glass.neonCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Factory v2", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "${uiState.activeProjectFactoryProposals.count { it.status == "DRY_RUN" }} dry-run blueprint(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Section 1: Unified Approval Center Pro (Blueprint §18 & §22)
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.GppGood,
                title = strings.approvalsTitle,
                subtitle = "Risk meters, selectable 12-capability scopes & all 5 Blueprint §22 choices.",
                tint = glass.neonAmber,
                trailing = {
                    LiveStatusBeacon(
                        label = "${uiState.pendingApprovalCount} PENDING",
                        tint = if (uiState.pendingApprovalCount > 0) glass.neonAmber else glass.neonMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ALL" to "All (${allApprovals.size})",
                    "PENDING" to "Pending (${uiState.pendingApprovalCount})",
                    "RESOLVED" to "History (${allApprovals.count { it.resolvedChoice != null }})"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = approvalFilter == key,
                        onClick = { approvalFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (filteredApprovals.isEmpty()) {
            item {
                SpatialGlassCard(accentColor = glass.neonMint, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = glass.neonMint)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("All Zero-Trust approval boundaries satisfied.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(filteredApprovals, key = { it.id }) { req ->
                ProMaxApprovalCard(
                    req = req,
                    reducedMotion = uiState.settings.reducedMotion,
                    onResolve = { choice, caps -> viewModel.resolveApproval(req.id, choice, caps) }
                )
            }
        }

        // Section 2: Browser -> Website Origin Visual Tree & 12-Capability Matrix (Blueprint §20-§23)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            ProMaxSectionHeader(
                icon = Icons.Default.Language,
                title = strings.connectorsTitle,
                subtitle = "Browser → Website Origin Tree • Toggle all 12 capabilities per origin & run live diagnostics.",
                tint = glass.neonCyan
            )
        }

        browserConnectors.forEach { browser ->
            item(key = browser.id) {
                ConnectorMatrixCard(
                    conn = browser,
                    isChildWebsiteOrigin = false,
                    reducedMotion = uiState.settings.reducedMotion,
                    onToggleCapability = { cap -> viewModel.toggleConnectorCapability(browser.id, cap) },
                    onRunDiagnostic = { viewModel.runConnectorDiagnostic(browser.id) },
                    onRevoke = { viewModel.revokeConnector(browser.id) },
                    onRestore = { viewModel.restoreConnector(browser.id) },
                    onAddChildSite = { addSiteForBrowser = browser }
                )
            }
            val childSites = websiteConnectors.filter { it.parentBrowserId == browser.id || it.parentBrowserId == null }
            items(childSites, key = { "site_${browser.id}_${it.id}" }) { site ->
                ConnectorMatrixCard(
                    conn = site,
                    isChildWebsiteOrigin = true,
                    reducedMotion = uiState.settings.reducedMotion,
                    onToggleCapability = { cap -> viewModel.toggleConnectorCapability(site.id, cap) },
                    onRunDiagnostic = { viewModel.runConnectorDiagnostic(site.id) },
                    onRevoke = { viewModel.revokeConnector(site.id) },
                    onRestore = { viewModel.restoreConnector(site.id) }
                )
            }
        }

        if (browserConnectors.isEmpty()) {
            items(websiteConnectors, key = { it.id }) { site ->
                ConnectorMatrixCard(
                    conn = site,
                    isChildWebsiteOrigin = false,
                    reducedMotion = uiState.settings.reducedMotion,
                    onToggleCapability = { cap -> viewModel.toggleConnectorCapability(site.id, cap) },
                    onRunDiagnostic = { viewModel.runConnectorDiagnostic(site.id) },
                    onRevoke = { viewModel.revokeConnector(site.id) },
                    onRestore = { viewModel.restoreConnector(site.id) }
                )
            }
        }

        items(otherConnectors, key = { it.id }) { conn ->
            ConnectorMatrixCard(
                conn = conn,
                isChildWebsiteOrigin = false,
                reducedMotion = uiState.settings.reducedMotion,
                onToggleCapability = { cap -> viewModel.toggleConnectorCapability(conn.id, cap) },
                onRunDiagnostic = { viewModel.runConnectorDiagnostic(conn.id) },
                onRevoke = { viewModel.revokeConnector(conn.id) },
                onRestore = { viewModel.restoreConnector(conn.id) }
            )
        }

        // Section 2.5: Multi-OS Full Device Control (Windows, macOS, Linux, iOS)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            MultiOsRemoteControlSection(
                devices = uiState.workspace.remoteDevices,
                reducedMotion = uiState.settings.reducedMotion,
                onAddDevice = { name, platform, url, token ->
                    viewModel.addRemoteDeviceBridge(name, platform, url, token)
                },
                onRemoveDevice = { viewModel.removeRemoteDeviceBridge(it) },
                onPingDevice = { viewModel.pingRemoteDevice(it) },
                onExecuteAction = { id, action, target ->
                    viewModel.executeRemoteDeviceAction(id, action, target)
                },
                pendingFileEditPreview = uiState.pendingRemoteFileEditPreview,
                pendingInkscapeSvgEdit = uiState.pendingInkscapeSvgEdit,
                onApplyInkscapeSvgEdit = { viewModel.applyRemoteInkscapeSvgEdit() },
                onRollbackInkscapeSvgEdit = { viewModel.rollbackRemoteInkscapeSvgEdit() },
                onDismissInkscapeSvgEdit = { viewModel.dismissRemoteInkscapeSvgEdit() },
                onReopenInkscapeSvgEdit = { viewModel.reopenRemoteInkscapeSvgEdit() },
                onPreviewFileEdit = { id, target ->
                    viewModel.previewRemoteProjectFileEdit(id, target)
                },
                onPreviewFilePatch = { id, target ->
                    viewModel.previewRemoteProjectFilePatch(id, target)
                },
                onApplyFileEdit = { viewModel.applyRemoteProjectFileEdit() },
                onRollbackFileEdit = { viewModel.rollbackRemoteProjectFileEdit() },
                onDismissFileEditPreview = { viewModel.dismissRemoteFileEditPreview() },
                remoteFileBackups = uiState.remoteFileBackups,
                backupRecoveryDeviceId = uiState.backupRecoveryDeviceId,
                backupRecoveryProjectPath = uiState.backupRecoveryProjectPath,
                isLoadingRemoteFileBackups = uiState.isLoadingRemoteFileBackups,
                pendingRemoteFileBackupRestore = uiState.pendingRemoteFileBackupRestore,
                isRestoringRemoteFileBackup = uiState.isRestoringRemoteFileBackup,
                onLoadRemoteFileBackups = { id, projectPath -> viewModel.loadRemoteProjectFileBackups(id, projectPath) },
                onLoadAllFileBackups = { id -> viewModel.loadRemoteApprovedProjectFileBackups(id) },
                onRequestBackupRestore = { viewModel.requestRemoteFileBackupRestore(it) },
                onConfirmBackupRestore = { viewModel.confirmRemoteFileBackupRestore() },
                onDismissBackupRestore = { viewModel.dismissRemoteFileBackupRestore() },
                pendingRemoteFileBackupDelete = uiState.pendingRemoteFileBackupDelete,
                isDeletingRemoteFileBackup = uiState.isDeletingRemoteFileBackup,
                pendingRemoteFileBackupExport = uiState.pendingRemoteFileBackupExport,
                isExportingRemoteFileBackup = uiState.isExportingRemoteFileBackup,
                readyRemoteFileBackupExport = uiState.readyRemoteFileBackupExport,
                onRequestBackupDelete = { viewModel.requestRemoteFileBackupDelete(it) },
                onConfirmBackupDelete = { viewModel.confirmRemoteFileBackupDelete() },
                onDismissBackupDelete = { viewModel.dismissRemoteFileBackupDelete() },
                onRequestBackupExport = { viewModel.requestRemoteFileBackupExport(it) },
                onConfirmBackupExport = { viewModel.confirmRemoteFileBackupExport() },
                onDismissBackupExport = { viewModel.dismissRemoteFileBackupExport() },
                onBackupExportSaved = { viewModel.finishRemoteFileBackupExport(it) },
                onOpenPersonalHostStudio = { showPersonalHostDialog = true }
            )
        }

        // Section 3: Honest Android App Discovery Pro (Real App Icons + Multi-Select Batch Connect + Direct Launch)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            ProMaxSectionHeader(
                icon = Icons.Default.Apps,
                title = "OS-visible Mobile Apps (${uiState.discoveredApps.size})",
                subtitle = "Launch Android apps exposed through launcher visibility or connect them to your project (e.g. 'open YouTube').",
                tint = glass.neonMint,
                trailing = {
                    OutlinedButton(
                        onClick = { viewModel.refreshDiscoveredApps() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rescan", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = appQuery,
                onValueChange = { appQuery = it },
                placeholder = { Text("Search OS-visible Android apps (WhatsApp, Chrome, YouTube)...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("app_discovery_search")
            )
            if (selectedAppPkgs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val chosen = uiState.discoveredApps.filter { it.packageName in selectedAppPkgs }
                        viewModel.connectMultipleDiscoveredApps(chosen)
                        selectedAppPkgs = emptySet()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("batch_connect_apps_btn")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Connect Selected Apps (${selectedAppPkgs.size})")
                }
            }
        }

        items(filteredApps, key = { it.packageName }) { app ->
            RealAndroidAppRow(
                app = app,
                isChecked = app.packageName in selectedAppPkgs,
                isAlreadyConnected = app.packageName in connectedPackages,
                onToggleCheck = {
                    selectedAppPkgs = if (app.packageName in selectedAppPkgs) {
                        selectedAppPkgs - app.packageName
                    } else {
                        selectedAppPkgs + app.packageName
                    }
                },
                onQuickConnect = { viewModel.connectDiscoveredApp(app) },
                onLaunchApp = { viewModel.launchAndroidAppNow(app.packageName, app.appName) }
            )
        }

        // Section 4: Interactive Computer-Use 8-Step Live Verifier & Phase 7 Browser/Coding Sandbox
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                onClick = { showCodingSandboxDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("open_coding_sandbox_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = glass.neonCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Browser DOM & Coding Sandbox",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uiState.activeProjectBrowserLogs.size} browser log(s) • ${uiState.activeProjectDiffProposals.count { it.status == "PENDING_REVIEW" }} pending diff(s) • ${uiState.activeProjectGitCommits.size} commit(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showCodingSandboxDialog = true },
                        modifier = Modifier.testTag("open_coding_sandbox_btn")
                    ) {
                        Text("Open Studio")
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ComputerUseVerifierCard(
                state = uiState.computerUseState,
                reducedMotion = uiState.settings.reducedMotion,
                onRunNormal = { viewModel.runComputerUseVerification("Active Scoped Workspace", simulateUiShift = false) },
                onRunUiShiftAbort = { viewModel.runComputerUseVerification("External Window Surface", simulateUiShift = true) }
            )
        }
    }

    if (showGovernanceStudio) {
        GovernanceStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            initialTab = governanceInitialTab,
            onDismiss = { showGovernanceStudio = false }
        )
    }

    addSiteForBrowser?.let { browser ->
        AddScopedWebsiteDialog(
            browserName = browser.name,
            availableAgents = uiState.workspace.agents.filter { it.projectId == uiState.activeProject?.id },
            onAdd = { name, url, caps, agentIds ->
                viewModel.addWebsiteOriginUnderBrowser(browser.id, name, url, caps, agentIds)
                addSiteForBrowser = null
            },
            onDismiss = { addSiteForBrowser = null }
        )
    }

    if (showPersonalHostDialog) {
        val identity = uiState.workspace.localDeviceIdentity
            ?: remember { PersonalHostEngine.createLocalDeviceIdentity() }
        PersonalHostHubDialog(
            controllerIdentity = identity,
            devices = uiState.workspace.remoteDevices,
            taskLogs = uiState.workspace.remoteTaskLogs,
            onPairFromQrUri = { uri -> viewModel.pairHostFromQrUri(uri) },
            onPairManualHost = { name, os, lan, vpn, relay, tok, mode ->
                viewModel.addPersonalHostMultiTransport(name, os, lan, vpn, relay, tok, mode)
            },
            onUpdateTransportMode = { id, mode -> viewModel.updateRemoteHostTransportMode(id, mode) },
            onToggleHostCapability = { id, cap -> viewModel.toggleRemoteHostCapability(id, cap) },
            onToggleHostRevocation = { id, rev -> viewModel.setRemoteHostRevoked(id, rev) },
            onProbeHost = { id -> viewModel.pingRemoteDevice(id) },
            onDispatchTask = { id, act, tgt -> viewModel.executeRemoteDeviceAction(id, act, tgt) },
            onRemoveHost = { id -> viewModel.removeRemoteDeviceBridge(id) },
            onDismiss = { showPersonalHostDialog = false }
        )
    }

    if (showCodingSandboxDialog) {
        ComputerUseAndCodingStudioDialog(
            projectName = uiState.activeProject?.name ?: strings.appTitle,
            isLocalOnlyProject = uiState.activeProject?.isLocalOnly ?: true,
            artifacts = uiState.activeProjectArtifacts,
            pairedHosts = uiState.workspace.remoteDevices,
            websiteConnectors = websiteConnectors.filter { it.status == ConnectorStatus.CONNECTED },
            availableAgents = uiState.workspace.agents.filter { it.projectId == uiState.activeProject?.id },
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
}
