package ai.ritav.agiagent.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.data.TeamAndSelfHostedEngine
import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.ScopedTeamSecretRecord
import ai.ritav.agiagent.domain.SelfHostedServerNode
import ai.ritav.agiagent.domain.TeamApprovalAndAuditRecord
import ai.ritav.agiagent.domain.TeamMemberRole
import ai.ritav.agiagent.domain.TeamWorkspaceMember
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.launch

@Composable
fun TeamAndSelfHostedStudioDialog(
    projectId: String,
    projectName: String,
    members: List<TeamWorkspaceMember>,
    servers: List<SelfHostedServerNode>,
    scopedSecrets: List<ScopedTeamSecretRecord>,
    auditRecords: List<TeamApprovalAndAuditRecord>,
    onInviteMember: (
        displayName: String,
        email: String,
        role: TeamMemberRole,
        ttlDays: Int?,
        scopedToCurrentProjectOnly: Boolean,
        allowedServerIds: List<String>
    ) -> Unit,
    onSetMemberRevoked: (memberId: String, revoked: Boolean) -> Unit,
    onRegisterServer: (
        name: String,
        controlPlaneUrl: String,
        poolTag: String,
        maxJobs: Int,
        authToken: String,
        ownerMemberId: String
    ) -> Unit,
    onToggleServerOwnerCapability: (serverId: String, cap: HostCapabilityScope, actingMemberId: String) -> Unit,
    onProbeServer: suspend (serverId: String) -> Unit,
    onSetServerStatus: (serverId: String, status: String) -> Unit,
    onDispatchTestPoolJob: (actingMemberId: String, requiredCap: HostCapabilityScope, poolTag: String) -> String,
    onAddScopedSecret: (name: String, rawSecret: String, allowedRoles: List<TeamMemberRole>, actingMemberId: String) -> Unit,
    onVerifySecretAccess: (secretId: String, actingMemberId: String) -> String,
    onRevokeSecret: (secretId: String, actingMemberId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) }

    val effectiveMembers = remember(members) {
        members.ifEmpty { listOf(TeamAndSelfHostedEngine.defaultOwnerMember()) }
    }
    var actingMemberId by remember(effectiveMembers) {
        mutableStateOf(effectiveMembers.first().id)
    }
    val actingMember = effectiveMembers.firstOrNull { it.id == actingMemberId } ?: effectiveMembers.first()

    // Invite form state
    var inviteName by remember { mutableStateOf("") }
    var inviteEmail by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(TeamMemberRole.OPERATOR) }
    var inviteTtlDays by remember { mutableStateOf("30") }
    var scopeCurrentProjectOnly by remember { mutableStateOf(true) }

    // Server registration form state
    var srvName by remember { mutableStateOf("") }
    var srvUrl by remember { mutableStateOf("https://") }
    var srvPool by remember { mutableStateOf("gpu-pool") }
    var srvMaxJobs by remember { mutableStateOf("4") }
    var srvToken by remember { mutableStateOf("") }
    var probingServerId by remember { mutableStateOf<String?>(null) }
    var lastRouteResult by remember { mutableStateOf<String?>(null) }

    // Scoped secret form state
    var secName by remember { mutableStateOf("") }
    var secValue by remember { mutableStateOf("") }
    var secRoles by remember { mutableStateOf(setOf(TeamMemberRole.OWNER, TeamMemberRole.ADMIN)) }
    var lastSecretResult by remember { mutableStateOf<String?>(null) }

    // Ops guide
    val opsGuideText = remember(projectName, servers) {
        TeamAndSelfHostedEngine.generateSelfHostedOpsGuide(projectName, servers)
    }
    var copiedOps by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.91f)
                .testTag("team_self_hosted_studio_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = glass.canvasDeep,
            border = BorderStroke(1.dp, glass.dockBorder),
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Team and Self-Hosted Control Plane",
                            tint = glass.neonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Team RBAC & Self-Hosted Server",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$projectName • Acting as: ${actingMember.displayName} (${actingMember.role.label})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_team_studio_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Team Studio")
                    }
                }

                // Acting Member Identity Bar (lets Owner/Admin verify real RBAC enforcement live)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Persona:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    effectiveMembers.forEach { m ->
                        FilterChip(
                            selected = m.id == actingMember.id,
                            onClick = { actingMemberId = m.id },
                            label = {
                                Text(
                                    "${m.displayName} (${m.role.label})${if (m.revoked) " [REVOKED]" else ""}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("acting_member_${m.id}")
                        )
                    }
                }

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = glass.glassTop,
                    contentColor = glass.neonCyan
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("RBAC", maxLines = 1) },
                        icon = { Icon(Icons.Default.GroupAdd, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("team_tab_rbac")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Servers", maxLines = 1) },
                        icon = { Icon(Icons.Default.Dns, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("team_tab_servers")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { Text("Secrets", maxLines = 1) },
                        icon = { Icon(Icons.Default.Key, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("team_tab_secrets")
                    )
                    Tab(
                        selected = activeTab == 3,
                        onClick = { activeTab = 3 },
                        text = { Text("Ops/Audit", maxLines = 1) },
                        icon = { Icon(Icons.Default.Policy, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("team_tab_ops")
                    )
                }

                when (activeTab) {
                    // TAB 0: MULTI-USER WORKSPACE & RBAC
                    0 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("team_rbac_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, glass.dockBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Invite Workspace Member (Scoped RBAC)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedTextField(
                                        value = inviteName,
                                        onValueChange = { inviteName = it },
                                        label = { Text("Member Display Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("invite_name_input")
                                    )
                                    OutlinedTextField(
                                        value = inviteEmail,
                                        onValueChange = { inviteEmail = it },
                                        label = { Text("Member Email") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("invite_email_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TeamMemberRole.entries.forEach { role ->
                                            FilterChip(
                                                selected = inviteRole == role,
                                                onClick = { inviteRole = role },
                                                label = { Text(role.label, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = inviteTtlDays,
                                            onValueChange = { inviteTtlDays = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Expiry (Days)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.42f).testTag("invite_ttl_input")
                                        )
                                        FilterChip(
                                            selected = scopeCurrentProjectOnly,
                                            onClick = { scopeCurrentProjectOnly = !scopeCurrentProjectOnly },
                                            label = {
                                                Text(
                                                    if (scopeCurrentProjectOnly) "This Project Only" else "All Projects",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.weight(0.58f)
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val ttl = inviteTtlDays.toIntOrNull()?.coerceIn(1, 365)
                                            val defaultServers = servers.filter {
                                                projectId in it.allowedProjectIds || "*" in it.allowedProjectIds
                                            }.map { it.id }
                                            onInviteMember(
                                                inviteName,
                                                inviteEmail,
                                                inviteRole,
                                                ttl,
                                                scopeCurrentProjectOnly,
                                                defaultServers
                                            )
                                            inviteName = ""
                                            inviteEmail = ""
                                        },
                                        enabled = inviteName.isNotBlank() && actingMember.role.canManageMembers && !actingMember.revoked,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("invite_member_btn")
                                    ) {
                                        Icon(Icons.Default.GroupAdd, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Member with Scoped Access")
                                    }
                                }
                            }
                        }

                        items(effectiveMembers, key = { it.id }) { m ->
                            val statusColor = if (m.revoked) BiolumCoral else VerifiedMint
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${m.displayName} • ${m.role.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${m.email.ifBlank { "Local identity" }} • Projects: ${m.allowedProjectIds.size} • ${if (m.revoked) "REVOKED" else "ACTIVE"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (m.role != TeamMemberRole.OWNER) {
                                        OutlinedButton(
                                            onClick = { onSetMemberRevoked(m.id, !m.revoked) },
                                            enabled = actingMember.role.canManageMembers && !actingMember.revoked,
                                            modifier = Modifier.testTag("revoke_member_${m.id}")
                                        ) {
                                            Text(
                                                if (m.revoked) "Restore" else "Revoke",
                                                color = if (m.revoked) VerifiedMint else BiolumCoral
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 1: SELF-HOSTED CONTROL PLANE & WORKER POOLS
                    1 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("team_servers_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, glass.dockBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Register User-Owned Self-Hosted Server",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedTextField(
                                        value = srvName,
                                        onValueChange = { srvName = it },
                                        label = { Text("Server Name (e.g. Lab GPU Node 1)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("server_name_input")
                                    )
                                    OutlinedTextField(
                                        value = srvUrl,
                                        onValueChange = { srvUrl = it },
                                        label = { Text("Control Plane URL (HTTPS or LAN)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("server_url_input")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = srvPool,
                                            onValueChange = { srvPool = it },
                                            label = { Text("Worker Pool Tag") },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.6f).testTag("server_pool_input")
                                        )
                                        OutlinedTextField(
                                            value = srvMaxJobs,
                                            onValueChange = { srvMaxJobs = it.filter { c -> c.isDigit() } },
                                            label = { Text("Max Jobs") },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.4f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = srvToken,
                                        onValueChange = { srvToken = it },
                                        label = { Text("Control Plane Bearer Token (Keystore Vault)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth().testTag("server_token_input")
                                    )
                                    Button(
                                        onClick = {
                                            onRegisterServer(
                                                srvName,
                                                srvUrl,
                                                srvPool.ifBlank { "default-pool" },
                                                srvMaxJobs.toIntOrNull()?.coerceIn(1, 64) ?: 4,
                                                srvToken,
                                                actingMember.id
                                            )
                                            srvName = ""
                                            srvToken = ""
                                        },
                                        enabled = srvName.isNotBlank() && srvUrl.isNotBlank() && actingMember.role.canManageServers && !actingMember.revoked,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("register_server_btn")
                                    ) {
                                        Icon(Icons.Default.Dns, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Register Server Node")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            lastRouteResult = onDispatchTestPoolJob(
                                                actingMember.id,
                                                HostCapabilityScope.SYSTEM_TELEMETRY,
                                                ""
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("test_worker_pool_route_btn")
                                    ) {
                                        Text("Simulate Pool Job Dispatch as ${actingMember.displayName}")
                                    }
                                    lastRouteResult?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.startsWith("ROUTED")) VerifiedMint else SolarAmber
                                        )
                                    }
                                }
                            }
                        }

                        if (servers.isEmpty()) {
                            item {
                                Text(
                                    text = "No self-hosted control-plane servers registered yet. Add a LAN or HTTPS server above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(servers, key = { it.id }) { srv ->
                                val stColor = when (srv.status) {
                                    "ONLINE" -> VerifiedMint
                                    "DRAINING" -> SolarAmber
                                    else -> BiolumCoral
                                }
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, stColor.copy(alpha = 0.45f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${srv.name} [${srv.poolTag}]",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${srv.controlPlaneUrl} • ${srv.activeJobs}/${srv.maxConcurrentJobs} jobs",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = srv.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = stColor
                                            )
                                        }
                                        Text(
                                            text = srv.lastStatusNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Host-Owner Sovereignty Caps (Admin cannot override):",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            HostCapabilityScope.entries.filterNot { it == HostCapabilityScope.STEAM_LIBRARY_READ }.forEach { cap ->
                                                val granted = cap in srv.ownerApprovedCapabilities
                                                FilterChip(
                                                    selected = granted,
                                                    onClick = { onToggleServerOwnerCapability(srv.id, cap, actingMember.id) },
                                                    label = { Text(cap.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        probingServerId = srv.id
                                                        try {
                                                            onProbeServer(srv.id)
                                                        } finally {
                                                            probingServerId = null
                                                        }
                                                    }
                                                },
                                                enabled = probingServerId != srv.id,
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                if (probingServerId == srv.id) {
                                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                                } else {
                                                    Text("Probe /health")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val next = if (srv.status == "DRAINING") "OFFLINE" else "DRAINING"
                                                    onSetServerStatus(srv.id, next)
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text(if (srv.status == "DRAINING") "Undrain" else "Drain Pool")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 2: SCOPED TEAM SECRETS (PER-PROJECT ISOLATION)
                    2 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("team_secrets_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, glass.dockBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Add Per-Project Scoped Secret (Keystore Vault)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Secrets are isolated to '$projectName', stored encrypted in Android Keystore, and never exported in backups.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = secName,
                                        onValueChange = { secName = it },
                                        label = { Text("Secret Name (e.g. DEPLOY_WEBHOOK_SECRET)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("scoped_secret_name_input")
                                    )
                                    OutlinedTextField(
                                        value = secValue,
                                        onValueChange = { secValue = it },
                                        label = { Text("Secret Value") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth().testTag("scoped_secret_value_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TeamMemberRole.entries.forEach { role ->
                                            val sel = role in secRoles
                                            FilterChip(
                                                selected = sel,
                                                onClick = {
                                                    secRoles = if (sel && secRoles.size > 1) secRoles - role else secRoles + role
                                                },
                                                label = { Text(role.label, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            onAddScopedSecret(secName, secValue, secRoles.toList(), actingMember.id)
                                            secName = ""
                                            secValue = ""
                                        },
                                        enabled = secName.isNotBlank() && secValue.isNotBlank() && actingMember.role.canManageScopedSecrets && !actingMember.revoked,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("add_scoped_secret_btn")
                                    ) {
                                        Icon(Icons.Default.Key, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Store Scoped Secret")
                                    }
                                    lastSecretResult?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.startsWith("ALLOWED")) VerifiedMint else BiolumCoral
                                        )
                                    }
                                }
                            }
                        }

                        if (scopedSecrets.isEmpty()) {
                            item {
                                Text(
                                    text = "No scoped secrets created for '$projectName' yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(scopedSecrets, key = { it.id }) { sec ->
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, (if (sec.revoked) BiolumCoral else VerifiedMint).copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${sec.name} (${sec.maskedTail})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (sec.revoked) "REVOKED" else "${sec.accessCount} read(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (sec.revoked) BiolumCoral else VerifiedMint
                                            )
                                        }
                                        Text(
                                            text = "Allowed Roles: ${sec.allowedRoles.joinToString(", ") { it.label }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { lastSecretResult = onVerifySecretAccess(sec.id, actingMember.id) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text("Verify Access")
                                            }
                                            if (!sec.revoked) {
                                                Button(
                                                    onClick = { onRevokeSecret(sec.id, actingMember.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = BiolumCoral, contentColor = Color.White),
                                                    enabled = actingMember.role.canManageScopedSecrets && !actingMember.revoked,
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                                ) {
                                                    Text("Revoke")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 3: SELF-HOSTED OPS RUNBOOK & TEAM AUDIT TRAIL
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("team_ops_audit_list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = glass.glassTop,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.VerifiedUser, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Self-Hosted Control Plane & Recovery Guide",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(opsGuideText))
                                                copiedOps = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("copy_ops_guide_btn")
                                        ) {
                                            Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (copiedOps) "Copied!" else "Copy", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0A101D), RoundedCornerShape(10.dp))
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = opsGuideText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFFE2E8F0)
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "Team RBAC & Approval Audit Trail (${auditRecords.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (auditRecords.isEmpty()) {
                            item {
                                Text(
                                    text = "No team audit events logged yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(auditRecords.take(25), key = { it.id }) { rec ->
                                val decColor = when (rec.decision) {
                                    "ALLOWED", "APPROVED", "PROBED" -> VerifiedMint
                                    else -> BiolumCoral
                                }
                                Surface(
                                    color = glass.glassTop,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, decColor.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${rec.actionLabel} • ${rec.actorName} (${rec.actorRole.label})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = rec.decision,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = decColor
                                            )
                                        }
                                        Text(
                                            text = rec.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
}
