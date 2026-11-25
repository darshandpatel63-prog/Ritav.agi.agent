package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.ScopedTeamSecretRecord
import ai.ritav.agiagent.domain.SelfHostedServerNode
import ai.ritav.agiagent.domain.TeamApprovalAndAuditRecord
import ai.ritav.agiagent.domain.TeamMemberRole
import ai.ritav.agiagent.domain.TeamPermissionAction
import ai.ritav.agiagent.domain.TeamWorkspaceMember
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

data class RbacDecision(
    val allowed: Boolean,
    val reason: String,
    val decisionCode: String // ALLOWED, DENIED_REVOKED, DENIED_EXPIRED, DENIED_ROLE, DENIED_PROJECT_SCOPE, DENIED_SERVER_SCOPE, DENIED_HOST_OWNER_POLICY
)

data class WorkerRoutingResult(
    val selectedServer: SelfHostedServerNode?,
    val status: String, // ROUTED, DENIED_POLICY, NO_ELIGIBLE_WORKER
    val reason: String
)

data class ServerHealthProbeResult(
    val status: String, // ONLINE, OFFLINE, BLOCKED_POLICY
    val latencyMs: Long,
    val detail: String
)

/**
 * Phase 8: Team Workspaces, RBAC, User-Owned Self-Hosted Control Plane,
 * Worker Pool Routing, Host-Owner Sovereignty & Per-Project Secret Isolation.
 *
 * Key Guarantees (Blueprint §7, §8, §10 Phase 8):
 * - Zero cross-project leakage: members and secrets are strictly bound to their assigned projects.
 * - Host-owner sovereignty: Team admins CANNOT silently bypass host-owner capability limits.
 * - Expiring & revocable team memberships with full audit trail.
 * - Honest health probing for self-hosted control planes (never fakes ONLINE status).
 */
object TeamAndSelfHostedEngine {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    fun defaultOwnerMember(displayName: String = "Workspace Owner", email: String = ""): TeamWorkspaceMember {
        return TeamWorkspaceMember(
            id = "member_owner",
            displayName = displayName.ifBlank { "Workspace Owner" },
            email = email,
            role = TeamMemberRole.OWNER,
            allowedProjectIds = listOf("*"),
            allowedServerIds = listOf("*"),
            invitedBy = "Local Root",
            expiresAtMs = null,
            revoked = false,
            createdAtMs = System.currentTimeMillis()
        )
    }

    /**
     * Strict Zero-Trust RBAC + Project Isolation + Host-Owner Sovereignty Evaluator.
     */
    fun evaluateMemberAccess(
        member: TeamWorkspaceMember,
        action: TeamPermissionAction,
        projectId: String,
        server: SelfHostedServerNode? = null,
        requiredCapability: HostCapabilityScope? = null,
        nowMs: Long = System.currentTimeMillis()
    ): RbacDecision {
        if (member.revoked) {
            return RbacDecision(
                allowed = false,
                reason = "Access denied: member '${member.displayName}' has been revoked.",
                decisionCode = "DENIED_REVOKED"
            )
        }
        if (member.expiresAtMs != null && nowMs > member.expiresAtMs) {
            return RbacDecision(
                allowed = false,
                reason = "Access denied: membership for '${member.displayName}' has expired.",
                decisionCode = "DENIED_EXPIRED"
            )
        }

        // 1. Role capability matrix check
        val rolePermitted = when (action) {
            TeamPermissionAction.MANAGE_MEMBERS -> member.role.canManageMembers
            TeamPermissionAction.MANAGE_SERVERS -> member.role.canManageServers
            TeamPermissionAction.APPROVE_ACTIONS -> member.role.canApproveTeamActions
            TeamPermissionAction.DISPATCH_JOB -> member.role.canDispatchWorkerJobs
            TeamPermissionAction.MANAGE_SECRETS -> member.role.canManageScopedSecrets
            TeamPermissionAction.READ_PROJECT_SECRET -> true // evaluated further against secret.allowedRoles
            TeamPermissionAction.VIEW_AUDIT -> true
        }
        if (!rolePermitted) {
            return RbacDecision(
                allowed = false,
                reason = "Role '${member.role.label}' is not permitted to perform '${action.label}'.",
                decisionCode = "DENIED_ROLE"
            )
        }

        // 2. Per-project boundary isolation
        val hasProjectAccess = (member.role == TeamMemberRole.OWNER && "*" in member.allowedProjectIds) ||
            projectId in member.allowedProjectIds
        if (!hasProjectAccess) {
            return RbacDecision(
                allowed = false,
                reason = "Project isolation boundary: '${member.displayName}' is not authorized for project '$projectId'.",
                decisionCode = "DENIED_PROJECT_SCOPE"
            )
        }

        // 3. Server/worker boundary & Host-Owner Sovereignty (Admin cannot bypass host-owner capabilities!)
        if (server != null) {
            if (server.status == "REVOKED") {
                return RbacDecision(
                    allowed = false,
                    reason = "Server '${server.name}' has been revoked.",
                    decisionCode = "DENIED_SERVER_SCOPE"
                )
            }
            if (server.allowedProjectIds.isNotEmpty() && projectId !in server.allowedProjectIds && "*" !in server.allowedProjectIds) {
                return RbacDecision(
                    allowed = false,
                    reason = "Server '${server.name}' is isolated from project '$projectId'.",
                    decisionCode = "DENIED_SERVER_SCOPE"
                )
            }
            val hasServerAccess = (member.role == TeamMemberRole.OWNER && "*" in member.allowedServerIds) ||
                server.id in member.allowedServerIds ||
                "*" in member.allowedServerIds
            if (!hasServerAccess) {
                return RbacDecision(
                    allowed = false,
                    reason = "Workspace server boundary: '${member.displayName}' cannot access host '${server.name}'.",
                    decisionCode = "DENIED_SERVER_SCOPE"
                )
            }
            if (requiredCapability != null && requiredCapability !in server.ownerApprovedCapabilities) {
                return RbacDecision(
                    allowed = false,
                    reason = "Host-owner sovereignty enforced: capability '${requiredCapability.label}' is disabled on '${server.name}' and cannot be bypassed by ${member.role.label}.",
                    decisionCode = "DENIED_HOST_OWNER_POLICY"
                )
            }
        }

        return RbacDecision(
            allowed = true,
            reason = "Authorized (${member.role.label} • project '$projectId').",
            decisionCode = "ALLOWED"
        )
    }

    /**
     * Evaluates scoped secret access under strict project + role + revocation isolation.
     */
    fun checkScopedSecretAccess(
        member: TeamWorkspaceMember,
        secret: ScopedTeamSecretRecord,
        requestedProjectId: String,
        nowMs: Long = System.currentTimeMillis()
    ): RbacDecision {
        val base = evaluateMemberAccess(
            member = member,
            action = TeamPermissionAction.READ_PROJECT_SECRET,
            projectId = requestedProjectId,
            nowMs = nowMs
        )
        if (!base.allowed) return base

        if (secret.revoked) {
            return RbacDecision(false, "Secret '${secret.name}' has been revoked.", "DENIED_REVOKED")
        }
        if (secret.projectId != requestedProjectId) {
            return RbacDecision(
                false,
                "Per-project secret isolation: '${secret.name}' belongs to project '${secret.projectId}', not '$requestedProjectId'.",
                "DENIED_PROJECT_SCOPE"
            )
        }
        if (member.role !in secret.allowedRoles) {
            return RbacDecision(
                false,
                "Role '${member.role.label}' is not in the allowed scope for secret '${secret.name}'.",
                "DENIED_ROLE"
            )
        }
        return RbacDecision(true, "Scoped secret '${secret.name}' authorized for ${member.displayName}.", "ALLOWED")
    }

    /**
     * Selects the best eligible ONLINE worker server in the requested pool while enforcing
     * member RBAC, project isolation, host-owner capabilities, and concurrency capacity.
     */
    fun selectWorkerServerForProject(
        member: TeamWorkspaceMember,
        projectId: String,
        servers: List<SelfHostedServerNode>,
        requiredCapability: HostCapabilityScope,
        preferredPoolTag: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): WorkerRoutingResult {
        val baseAuth = evaluateMemberAccess(
            member = member,
            action = TeamPermissionAction.DISPATCH_JOB,
            projectId = projectId,
            nowMs = nowMs
        )
        if (!baseAuth.allowed) {
            return WorkerRoutingResult(null, "DENIED_POLICY", baseAuth.reason)
        }

        val poolCandidates = servers.filter { srv ->
            preferredPoolTag.isBlank() || srv.poolTag.equals(preferredPoolTag, ignoreCase = true)
        }
        if (poolCandidates.isEmpty()) {
            return WorkerRoutingResult(null, "NO_ELIGIBLE_WORKER", "No servers registered in pool '${preferredPoolTag.ifBlank { "all" }}'.")
        }

        var lastDenialReason: String? = null
        val permittedOnline = mutableListOf<SelfHostedServerNode>()
        for (srv in poolCandidates) {
            val check = evaluateMemberAccess(
                member = member,
                action = TeamPermissionAction.DISPATCH_JOB,
                projectId = projectId,
                server = srv,
                requiredCapability = requiredCapability,
                nowMs = nowMs
            )
            if (!check.allowed) {
                lastDenialReason = check.reason
                continue
            }
            if (srv.status != "ONLINE") {
                lastDenialReason = "Server '${srv.name}' is currently ${srv.status}."
                continue
            }
            if (srv.activeJobs >= srv.maxConcurrentJobs) {
                lastDenialReason = "Server '${srv.name}' is at max capacity (${srv.activeJobs}/${srv.maxConcurrentJobs})."
                continue
            }
            permittedOnline.add(srv)
        }

        val best = permittedOnline.minByOrNull { srv ->
            srv.activeJobs.toFloat() / srv.maxConcurrentJobs.coerceAtLeast(1).toFloat()
        }
        return if (best != null) {
            WorkerRoutingResult(
                selectedServer = best,
                status = "ROUTED",
                reason = "Routed job to '${best.name}' [${best.poolTag}] (${best.activeJobs}/${best.maxConcurrentJobs} active)."
            )
        } else {
            WorkerRoutingResult(
                selectedServer = null,
                status = "NO_ELIGIBLE_WORKER",
                reason = lastDenialReason ?: "No ONLINE permitted worker available for project '$projectId'."
            )
        }
    }

    /**
     * Real HTTP health probe against a user-owned self-hosted control plane (`/health`).
     * Validates URL against SSRF metadata endpoints and NEVER fakes ONLINE status.
     */
    suspend fun probeSelfHostedServer(
        server: SelfHostedServerNode,
        vault: KeystoreSecretVault? = null
    ): ServerHealthProbeResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val base = server.controlPlaneUrl.trim().trimEnd('/')
        val urlCheck = SecurityEngine.validateEndpointUrl(base, markedAsLocalServer = true)
        if (!urlCheck.allowed) {
            return@withContext ServerHealthProbeResult(
                status = "BLOCKED_POLICY",
                latencyMs = 1L,
                detail = "Blocked by Endpoint Guard: ${urlCheck.reason}"
            )
        }
        val token = vault?.readSecret("srv_tok_${server.id}").orEmpty()
        runCatching {
            val reqBuilder = Request.Builder()
                .url("$base/health")
                .get()
                .header("Accept", "application/json")
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                if (resp.isSuccessful) {
                    ServerHealthProbeResult(
                        status = "ONLINE",
                        latencyMs = dt,
                        detail = "Self-hosted control plane healthy (HTTP ${resp.code} in ${dt}ms)."
                    )
                } else {
                    ServerHealthProbeResult(
                        status = "OFFLINE",
                        latencyMs = dt,
                        detail = "Control plane returned HTTP ${resp.code}."
                    )
                }
            }
        }.getOrElse { err ->
            ServerHealthProbeResult(
                status = "OFFLINE",
                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                detail = "Control plane unreachable (honest OFFLINE): ${err.message ?: err.javaClass.simpleName}"
            )
        }
    }

    fun buildAuditRecord(
        projectId: String,
        actor: TeamWorkspaceMember,
        actionLabel: String,
        targetSummary: String,
        decision: String,
        reason: String
    ): TeamApprovalAndAuditRecord = TeamApprovalAndAuditRecord(
        id = "taud_${UUID.randomUUID().toString().take(8)}",
        projectId = projectId,
        actorMemberId = actor.id,
        actorName = actor.displayName,
        actorRole = actor.role,
        actionLabel = actionLabel,
        targetSummary = targetSummary,
        decision = decision,
        reason = reason,
        timestampMs = System.currentTimeMillis()
    )

    /**
     * Generates a self-hosted control-plane Docker Compose + Backup/Recovery Operations Guide.
     */
    fun generateSelfHostedOpsGuide(
        projectName: String,
        servers: List<SelfHostedServerNode>
    ): String {
        val poolSummary = if (servers.isEmpty()) "default-pool"
        else servers.map { it.poolTag }.distinct().joinToString(", ")

        return """
            # Ritav Self-Hosted Team Control Plane & Recovery Runbook
            # Project: $projectName | Active Pools: $poolSummary

            ## 1. Self-Hosted Control Plane (docker-compose.yml)
            services:
              ritav-control-plane:
                image: ghcr.io/ritav-agent/control-plane:latest
                restart: unless-stopped
                ports:
                  - "127.0.0.1:8443:8443"
                environment:
                  RITAV_BIND: "0.0.0.0:8443"
                  RITAV_DB_PATH: "/data/ritav_control_plane.db"
                  RITAV_REQUIRE_MTLS: "true"
                  RITAV_POOLS: "$poolSummary"
                volumes:
                  - ritav_data:/data
            volumes:
              ritav_data:

            ## 2. Zero-Trust Backup & Disaster Recovery
            1. Export encrypted workspace envelope (AES-256-GCM + PBKDF2) from Settings -> Encrypted Backup.
            2. Backup control plane SQLite WAL safely:
               sqlite3 /data/ritav_control_plane.db ".backup '/backups/ritav-$(date +%F).db'"
            3. Recovery: Restore DB file, re-register worker host tokens via Keystore Vault, and verify /health.
            4. Emergency Revocation: Revoke compromised member or server in Team Studio -> immediate RBAC block.
        """.trimIndent()
    }
}
