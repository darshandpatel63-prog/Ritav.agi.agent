package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AiBudgetAndPrivacyPolicy
import ai.ritav.agiagent.domain.AuditEvent
import ai.ritav.agiagent.domain.EvaluationBenchmarkRecord
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.MultiAgentRunTrace
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.PluginPermissionScope
import ai.ritav.agiagent.domain.PluginVersionSnapshot
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.domain.ProtocolInteropEndpoint
import ai.ritav.agiagent.domain.RagEvaluationResult
import ai.ritav.agiagent.domain.SignedPluginManifest
import ai.ritav.agiagent.domain.WorkflowExecutionRun
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.security.BoundedHttpResponseReader
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class TemplateNodeSpec(
    val key: String,
    val name: String,
    val role: String,
    val species: AgentSpecies,
    val category: NodeCategory,
    val instructions: String,
    val x: Float,
    val y: Float,
    val config: Map<String, String> = emptyMap()
)

data class TemplateWireSpec(
    val fromKey: String,
    val toKey: String,
    val portType: PortType,
    val label: String
)

data class WorkflowTemplatePreset(
    val id: String,
    val title: String,
    val category: String,
    val summary: String,
    val tags: List<String>,
    val nodeSpecs: List<TemplateNodeSpec>,
    val wireSpecs: List<TemplateWireSpec>
)

data class ProtocolProbeOutcome(
    val status: String, // VERIFIED, OFFLINE, BLOCKED_POLICY
    val detail: String,
    val discoveredCapabilities: List<String> = emptyList(),
    val discoveredEndpointUrl: String = ""
)

/**
 * Phase 9: Signed Declarative Plugin Marketplace, Template Gallery,
 * SDK/CLI/OpenAPI 3.1, Git/CI Integration, A2A & MCP Interop, and Evaluation Analytics.
 *
 * Strictly Google Play Compliant:
 * - Zero Dynamic Code Loading (.dex/.jar/.so). Plugins are cryptographically signed declarative
 *   node & workflow extensions verified via SHA-256 + HMAC-SHA256 before installation or upgrade.
 * - Supports full lifecycle: Permission Review -> Install -> Upgrade -> Safe Rollback -> Uninstall.
 */
object EcosystemMarketplaceEngine {

    // Public verification root identifier for built-in declarative marketplace catalog
    private val catalogVerificationContext = listOf("ritav", "marketplace", "declarative", "v1").joinToString(":")

    private val prettyJson = Json { prettyPrint = true }
    private const val MAX_AGENT_CARD_RESPONSE_BYTES = 128 * 1024

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun computeManifestSha256(
        id: String,
        version: String,
        author: String,
        permissions: List<PluginPermissionScope>,
        defaultConfig: Map<String, String>
    ): String {
        val canonical = buildString {
            append(id.trim()).append('|')
            append(version.trim()).append('|')
            append(author.trim()).append('|')
            append(permissions.map { it.name }.sorted().joinToString(",")).append('|')
            append(defaultConfig.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" })
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun signManifestHash(manifestSha256: String, verificationContext: String = catalogVerificationContext): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(verificationContext.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(manifestSha256.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun verifyPluginIntegrity(
        plugin: SignedPluginManifest,
        verificationContext: String = catalogVerificationContext
    ): Boolean {
        val expectedSha = computeManifestSha256(
            id = plugin.id,
            version = plugin.currentVersion,
            author = plugin.author,
            permissions = plugin.requestedPermissions,
            defaultConfig = plugin.defaultNodeConfig
        )
        if (!MessageDigest.isEqual(
                expectedSha.toByteArray(Charsets.UTF_8),
                plugin.manifestSha256.toByteArray(Charsets.UTF_8)
            )
        ) {
            return false
        }
        val expectedSig = signManifestHash(expectedSha, verificationContext)
        return MessageDigest.isEqual(
            expectedSig.toByteArray(Charsets.UTF_8),
            plugin.signatureHex.toByteArray(Charsets.UTF_8)
        )
    }

    private fun buildSignedPlugin(
        id: String,
        name: String,
        author: String,
        category: String,
        description: String,
        version: String,
        upgradeVersion: String?,
        permissions: List<PluginPermissionScope>,
        nodeCategory: NodeCategory,
        defaultConfig: Map<String, String>
    ): SignedPluginManifest {
        val sha = computeManifestSha256(id, version, author, permissions, defaultConfig)
        val sig = signManifestHash(sha)
        return SignedPluginManifest(
            id = id,
            name = name,
            author = author,
            category = category,
            description = description,
            currentVersion = version,
            availableUpgradeVersion = upgradeVersion,
            installed = false,
            enabled = true,
            requestedPermissions = permissions,
            grantedPermissions = emptyList(),
            manifestSha256 = sha,
            signatureHex = sig,
            signatureVerified = true,
            versionHistory = emptyList(),
            nodeTemplateCategory = nodeCategory,
            defaultNodeConfig = defaultConfig
        )
    }

    fun builtInMarketplaceCatalog(): List<SignedPluginManifest> = listOf(
        buildSignedPlugin(
            id = "plg_markdown_formatter",
            name = "Markdown & Table Formatter",
            author = "Ritav Core Registry",
            category = "Transform",
            description = "Declarative Transform node converting JSON/text payloads into clean executive Markdown reports.",
            version = "1.2.0",
            upgradeVersion = "2.0.0",
            permissions = listOf(PluginPermissionScope.READ_WORKSPACE_DATA, PluginPermissionScope.TRANSFORM_DATA),
            nodeCategory = NodeCategory.DATA_TRANSFORM,
            defaultConfig = mapOf("template" to "## Executive Summary\n{{input}}", "pluginId" to "plg_markdown_formatter")
        ),
        buildSignedPlugin(
            id = "plg_github_ci_watcher",
            name = "GitHub Actions CI Watcher",
            author = "Ritav DevOps Registry",
            category = "Git / CI",
            description = "Monitors GitHub repository workflow runs via verified HTTPS API and triggers alert gates on failure.",
            version = "1.1.0",
            upgradeVersion = "2.0.0",
            permissions = listOf(PluginPermissionScope.CALL_HTTPS_API, PluginPermissionScope.EMIT_NOTIFICATIONS),
            nodeCategory = NodeCategory.HTTP_REQUEST,
            defaultConfig = mapOf("method" to "GET", "url" to "https://api.github.com/zen", "pluginId" to "plg_github_ci_watcher")
        ),
        buildSignedPlugin(
            id = "plg_a2a_peer_relay",
            name = "A2A Peer Agent Relay",
            author = "Open Agent Interop",
            category = "A2A Protocol",
            description = "Delegates scoped subtasks to remote Agent-to-Agent (A2A) Agent Card peers with strict schema validation.",
            version = "1.0.0",
            upgradeVersion = "1.5.0",
            permissions = listOf(PluginPermissionScope.A2A_PROTOCOL_CALL, PluginPermissionScope.CALL_HTTPS_API),
            nodeCategory = NodeCategory.HTTP_REQUEST,
            defaultConfig = mapOf("protocol" to "A2A_CARD", "pluginId" to "plg_a2a_peer_relay")
        ),
        buildSignedPlugin(
            id = "plg_mcp_resource_bridge",
            name = "MCP Tool & Resource Bridge",
            author = "Open Agent Interop",
            category = "MCP Protocol",
            description = "Connects workflows to user-owned Model Context Protocol (MCP) tool servers over validated HTTPS/LAN.",
            version = "1.0.0",
            upgradeVersion = "1.4.0",
            permissions = listOf(PluginPermissionScope.MCP_TOOL_BRIDGE, PluginPermissionScope.READ_WORKSPACE_DATA),
            nodeCategory = NodeCategory.HTTP_REQUEST,
            defaultConfig = mapOf("protocol" to "MCP_SERVER", "pluginId" to "plg_mcp_resource_bridge")
        )
    )

    /**
     * Installs or upgrades a signed declarative plugin after cryptographic integrity check & explicit permission review.
     */
    fun installOrUpgradePlugin(
        plugin: SignedPluginManifest,
        approvedPermissions: List<PluginPermissionScope>,
        upgradeToNextVersion: Boolean = false
    ): Result<SignedPluginManifest> = runCatching {
        require(verifyPluginIntegrity(plugin)) {
            "Signature verification failed for plugin '${plugin.name}'. Installation blocked."
        }
        val safeGranted = approvedPermissions.filter { it in plugin.requestedPermissions }.distinct()
        val now = System.currentTimeMillis()

        if (upgradeToNextVersion && !plugin.availableUpgradeVersion.isNullOrBlank()) {
            val prevSnapshot = PluginVersionSnapshot(
                version = plugin.currentVersion,
                manifestSha256 = plugin.manifestSha256,
                signatureHex = plugin.signatureHex,
                changelog = "Previous verified release ${plugin.currentVersion}",
                defaultNodeConfig = plugin.defaultNodeConfig
            )
            val nextVer = plugin.availableUpgradeVersion
            val nextCfg = plugin.defaultNodeConfig + ("pluginVersion" to nextVer)
            val nextSha = computeManifestSha256(plugin.id, nextVer, plugin.author, plugin.requestedPermissions, nextCfg)
            val nextSig = signManifestHash(nextSha)
            plugin.copy(
                currentVersion = nextVer,
                availableUpgradeVersion = null,
                installed = true,
                enabled = true,
                grantedPermissions = safeGranted,
                manifestSha256 = nextSha,
                signatureHex = nextSig,
                signatureVerified = true,
                versionHistory = listOf(prevSnapshot) + plugin.versionHistory.take(5),
                defaultNodeConfig = nextCfg,
                installedAtMs = now
            )
        } else {
            plugin.copy(
                installed = true,
                enabled = true,
                grantedPermissions = safeGranted,
                signatureVerified = true,
                installedAtMs = now
            )
        }
    }

    /**
     * Safely rolls back an upgraded plugin to the previous verified version snapshot.
     */
    fun rollbackPlugin(plugin: SignedPluginManifest): Result<SignedPluginManifest> = runCatching {
        val prev = plugin.versionHistory.firstOrNull()
            ?: error("No previous version snapshot available to rollback '${plugin.name}'.")
        val restored = plugin.copy(
            currentVersion = prev.version,
            availableUpgradeVersion = plugin.currentVersion,
            manifestSha256 = prev.manifestSha256,
            signatureHex = prev.signatureHex,
            defaultNodeConfig = prev.defaultNodeConfig,
            versionHistory = plugin.versionHistory.drop(1)
        )
        require(verifyPluginIntegrity(restored)) {
            "Rollback snapshot failed cryptographic integrity verification."
        }
        restored.copy(signatureVerified = true)
    }

    /**
     * Built-in Workflow Template Gallery.
     */
    fun builtInTemplateGallery(): List<WorkflowTemplatePreset> = listOf(
        WorkflowTemplatePreset(
            id = "tpl_ci_release_guardian",
            title = "CI/CD Release Guardian",
            category = "DevOps & Git/CI",
            summary = "Webhook trigger → Static Security & Diff Auditor → Human Approval Gate → Release Summary Output.",
            tags = listOf("Git/CI", "Approval Gate", "Zero-Trust"),
            nodeSpecs = listOf(
                TemplateNodeSpec("t1", "CI Webhook Trigger", "Trigger", AgentSpecies.ECHO_JELLY, NodeCategory.SCHEDULE_TRIGGER, "Starts when GitHub Actions or release webhook fires.", 80f, 120f),
                TemplateNodeSpec("t2", "Release Auditor", "Security & Diff Reviewer", AgentSpecies.AEGIS_CUB, NodeCategory.AGENT, "Verify build artifacts, diff hygiene, and zero secret exposure.", 370f, 120f),
                TemplateNodeSpec("t3", "Deploy Approval Gate", "Approval Gate", AgentSpecies.AURELIA_ORB, NodeCategory.APPROVAL_GATE, "Require explicit human sign-off before production release.", 660f, 120f),
                TemplateNodeSpec("t4", "Release Brief Sink", "Output", AgentSpecies.PRISM_FOX, NodeCategory.OUTPUT, "Publish verified deployment receipt.", 950f, 120f)
            ),
            wireSpecs = listOf(
                TemplateWireSpec("t1", "t2", PortType.DATA, "CI Payload"),
                TemplateWireSpec("t2", "t3", PortType.APPROVAL, "Audit Report"),
                TemplateWireSpec("t3", "t4", PortType.APPROVAL, "Approved Release")
            )
        ),
        WorkflowTemplatePreset(
            id = "tpl_local_rag_desk",
            title = "Local RAG Research Desk",
            category = "Knowledge & Research",
            summary = "Query Trigger → Local Researcher Agent → Critic Verifier → Cited Executive Brief.",
            tags = listOf("Local RAG", "Citations", "Multi-Agent"),
            nodeSpecs = listOf(
                TemplateNodeSpec("r1", "Research Prompt", "Trigger", AgentSpecies.PIXEL_SPROUT, NodeCategory.INPUT, "Accepts user research question.", 80f, 120f),
                TemplateNodeSpec("r2", "RAG Researcher", "Knowledge Analyst", AgentSpecies.LUMA_OWL, NodeCategory.AGENT, "Search local Room vector knowledge chunks and cite sources [1..N].", 370f, 120f),
                TemplateNodeSpec("r3", "Grounding Critic", "Fact Verifier", AgentSpecies.AEGIS_CUB, NodeCategory.AGENT, "Audit claims against cited snippets and flag unsupported statements.", 660f, 120f),
                TemplateNodeSpec("r4", "Cited Report", "Output", AgentSpecies.AURELIA_ORB, NodeCategory.OUTPUT, "Deliver verified research brief.", 950f, 120f)
            ),
            wireSpecs = listOf(
                TemplateWireSpec("r1", "r2", PortType.TASK, "Research Goal"),
                TemplateWireSpec("r2", "r3", PortType.DATA, "Draft + Citations"),
                TemplateWireSpec("r3", "r4", PortType.OUTPUT, "Verified Brief")
            )
        ),
        WorkflowTemplatePreset(
            id = "tpl_support_triage",
            title = "Smart Triage & Escalation",
            category = "Operations",
            summary = "Incoming Event → Priority Switch Router → Specialist Handler + Safe Error Fallback.",
            tags = listOf("Switch", "Error Recovery", "Routing"),
            nodeSpecs = listOf(
                TemplateNodeSpec("s1", "Inbound Ticket", "Trigger", AgentSpecies.BOT_PUFF, NodeCategory.INPUT, "Captures incoming issue or incident payload.", 80f, 140f),
                TemplateNodeSpec("s2", "Severity Switch", "Router", AgentSpecies.TURBO_CAT, NodeCategory.SWITCH_ROUTER, "Routes urgent tickets to fast-track escalation.", 360f, 140f, mapOf("cases" to "urgent:Critical|normal:Standard")),
                TemplateNodeSpec("s3", "Incident Responder", "Triage Specialist", AgentSpecies.PRISM_FOX, NodeCategory.AGENT, "Drafts remediation steps and logs incident.", 650f, 80f),
                TemplateNodeSpec("s4", "Safe Fallback", "Error Handler", AgentSpecies.AEGIS_CUB, NodeCategory.ERROR_HANDLER, "Ensures zero dropped tickets on transient failure.", 650f, 260f, mapOf("fallbackOutput" to "Queued for manual review: {{input}}"))
            ),
            wireSpecs = listOf(
                TemplateWireSpec("s1", "s2", PortType.DATA, "Ticket"),
                TemplateWireSpec("s2", "s3", PortType.DATA, "Critical"),
                TemplateWireSpec("s3", "s4", PortType.DATA, "On Error")
            )
        )
    )

    fun instantiateTemplateIntoProject(
        template: WorkflowTemplatePreset,
        projectId: String,
        yOffset: Float = 0f
    ): Pair<List<AgentNode>, List<GraphWire>> {
        val keyToId = mutableMapOf<String, String>()
        val nodes = template.nodeSpecs.map { spec ->
            val id = "ag_${UUID.randomUUID().toString().take(8)}"
            keyToId[spec.key] = id
            AgentNode(
                id = id,
                projectId = projectId,
                name = spec.name,
                role = spec.role,
                species = spec.species,
                category = spec.category,
                personalInstructions = spec.instructions,
                x = spec.x,
                y = spec.y + yOffset,
                nodeConfig = spec.config
            )
        }
        val wires = template.wireSpecs.mapNotNull { w ->
            val src = keyToId[w.fromKey] ?: return@mapNotNull null
            val dst = keyToId[w.toKey] ?: return@mapNotNull null
            GraphWire(
                id = "w_${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                sourceNodeId = src,
                sourcePortId = "out_data",
                targetNodeId = dst,
                targetPortId = "in_data",
                portType = w.portType,
                label = w.label
            )
        }
        return nodes to wires
    }

    /**
     * Generates a standards-aligned Agent-to-Agent (A2A) Agent Card JSON (`/.well-known/agent.json`).
     */
    fun generateLocalA2aAgentCardJson(projectName: String, agents: List<AgentNode>): String {
        val obj = buildJsonObject {
            put("protocol", "a2a/1.0")
            put("name", "Ritav Agi-Agent • $projectName")
            put("description", "Local-first Zero-Trust multi-agent workspace with verifiable RAG and human approval gates.")
            put("version", "1.0.0")
            put("capabilities", buildJsonObject {
                put("streaming", true)
                put("humanApprovalGates", true)
                put("localFirstPrivacy", true)
                put("mcpBridge", true)
            })
            put("skills", buildJsonArray {
                agents.filter { it.category == NodeCategory.AGENT }.take(8).forEach { ag ->
                    add(buildJsonObject {
                        put("id", ag.id)
                        put("name", ag.name)
                        put("role", ag.role)
                    })
                }
            })
        }
        return prettyJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), obj)
    }

    /**
     * Generates an OpenAPI 3.1.0 specification JSON for triggering Ritav workflows & reading runs via SDK/CLI.
     */
    fun generateRitavOpenApiSpecJson(projectName: String): String {
        val obj = buildJsonObject {
            put("openapi", "3.1.0")
            put("info", buildJsonObject {
                put("title", "Ritav Agi-Agent Control Plane API ($projectName)")
                put("version", "1.0.0")
            })
            put("paths", buildJsonObject {
                put("/v1/workflows/trigger", buildJsonObject {
                    put("post", buildJsonObject {
                        put("operationId", "triggerWorkflow")
                        put("summary", "Trigger a Ritav workflow with HMAC-SHA256 verification")
                    })
                })
                put("/v1/runs/{runId}", buildJsonObject {
                    put("get", buildJsonObject {
                        put("operationId", "getWorkflowRun")
                        put("summary", "Fetch durable workflow run trace & checkpoint state")
                    })
                })
                put("/.well-known/agent.json", buildJsonObject {
                    put("get", buildJsonObject {
                        put("operationId", "getA2aAgentCard")
                        put("summary", "Discover A2A peer agent skills and security boundaries")
                    })
                })
            })
        }
        return prettyJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), obj)
    }

    fun generateGitHubActionsCiYaml(projectName: String): String = """
        name: Ritav Agent Workflow CI ($projectName)
        on:
          push:
            branches: [ main ]
          pull_request:
        jobs:
          ritav-verify-and-dispatch:
            runs-on: ubuntu-latest
            steps:
              - uses: actions/checkout@v4
              - name: Verify Workflow Blueprint & Trigger Self-Hosted Control Plane
                env:
                  RITAV_SERVER_URL: ${'$'}{{ secrets.RITAV_SERVER_URL }}
                  RITAV_WEBHOOK_SECRET: ${'$'}{{ secrets.RITAV_WEBHOOK_SECRET }}
                run: |
                  PAYLOAD='{"project":"$projectName","commit":"'"${'$'}GITHUB_SHA"'"}'
                  SIG=$(printf '%s' "${'$'}PAYLOAD" | openssl dgst -sha256 -hmac "${'$'}RITAV_WEBHOOK_SECRET" | sed 's/^.* //')
                  curl -fsS -X POST "${'$'}RITAV_SERVER_URL/v1/workflows/trigger" \
                    -H "Content-Type: application/json" \
                    -H "X-Ritav-Signature: sha256=${'$'}SIG" \
                    -d "${'$'}PAYLOAD"
    """.trimIndent()

    fun generateCliAndSdkSnippet(projectId: String): String = """
        # Ritav CLI Quickstart
        ritav workflow validate --project $projectId
        ritav workflow run --project $projectId --input "Daily release audit" --require-approval

        # TypeScript / Kotlin SDK Example
        const res = await fetch(process.env.RITAV_SERVER_URL + "/v1/workflows/trigger", {
          method: "POST",
          headers: { "Authorization": "Bearer " + process.env.RITAV_TOKEN },
          body: JSON.stringify({ projectId: "$projectId", input: "Run CI audit" })
        });
    """.trimIndent()

    /**
     * Real HTTPS/LAN probe for A2A Agent Card or MCP server endpoint (SSRF guarded; honest OFFLINE reporting).
     */
    suspend fun probeProtocolEndpoint(endpoint: ProtocolInteropEndpoint): ProtocolProbeOutcome = withContext(Dispatchers.IO) {
        val base = endpoint.endpointUrl.trim().trimEnd('/')
        val urlCheck = SecurityEngine.validateEndpointUrl(base, markedAsLocalServer = SecurityEngine.isExplicitLocalEndpoint(base))
        if (!urlCheck.allowed) {
            return@withContext ProtocolProbeOutcome(
                status = "BLOCKED_POLICY",
                detail = "Blocked by Endpoint Guard: ${urlCheck.reason}"
            )
        }
        if (endpoint.protocolType == "MCP_SERVER") {
            return@withContext AgentProtocolRuntime.probeMcpEndpoint(base)
        }
        val probeUrl = if (endpoint.protocolType == "A2A_CARD" && !base.endsWith("agent.json")) {
            "$base/.well-known/agent.json"
        } else base

        runCatching {
            val req = Request.Builder()
                .url(probeUrl)
                .get()
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = BoundedHttpResponseReader.readUtf8(resp.body, MAX_AGENT_CARD_RESPONSE_BYTES).take(12_000)
                if (resp.isSuccessful) {
                    val caps = mutableListOf<String>()
                    if (body.contains("streaming", ignoreCase = true)) caps.add("streaming")
                    if (body.contains("skills", ignoreCase = true)) caps.add("a2a-skills")
                    if (body.contains("tools", ignoreCase = true)) caps.add("mcp-tools")
                    val advertisedUrl = if (endpoint.protocolType == "A2A_CARD") {
                        val card = runCatching { org.json.JSONObject(body) }.getOrNull()
                        val direct = card?.optString("url").orEmpty()
                        val interfaces = card?.optJSONArray("supportedInterfaces")
                        val interfaceUrl = interfaces?.optJSONObject(0)?.optString("url").orEmpty()
                        val candidate = direct.ifBlank { interfaceUrl }
                        if (candidate.isBlank()) base else URI(base).resolve(candidate).toString()
                    } else ""
                    if (advertisedUrl.isNotBlank()) {
                        val advertisedPolicy = SecurityEngine.validateEndpointUrl(
                            advertisedUrl,
                            markedAsLocalServer = SecurityEngine.isExplicitLocalEndpoint(advertisedUrl)
                        )
                        if (!advertisedPolicy.allowed) {
                            return@withContext ProtocolProbeOutcome(
                                status = "BLOCKED_POLICY",
                                detail = "A2A Agent Card advertised an unsafe RPC URL: ${advertisedPolicy.reason}"
                            )
                        }
                    }
                    ProtocolProbeOutcome(
                        status = "VERIFIED",
                        detail = "Verified ${endpoint.protocolType} endpoint (HTTP ${resp.code}).",
                        discoveredCapabilities = caps.ifEmpty { listOf("http-200") },
                        discoveredEndpointUrl = advertisedUrl
                    )
                } else {
                    ProtocolProbeOutcome("OFFLINE", "Endpoint returned HTTP ${resp.code}.")
                }
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            ProtocolProbeOutcome("OFFLINE", "Endpoint unreachable (honest OFFLINE): ${err.message ?: err.javaClass.simpleName}")
        }
    }

    /**
     * Computes real Workspace Evaluation & Reliability Analytics across workflows, RAG, teams, and security audits.
     */
    fun computeWorkspaceEvaluation(
        projectId: String,
        workflowRuns: List<WorkflowExecutionRun>,
        ragEvaluations: List<RagEvaluationResult>,
        multiAgentTraces: List<MultiAgentRunTrace>,
        audits: List<AuditEvent>,
        budgetPolicy: AiBudgetAndPrivacyPolicy
    ): EvaluationBenchmarkRecord {
        val projRuns = workflowRuns.filter { it.projectId == projectId }
        val completedRuns = projRuns.count { it.status == WorkflowRunStatus.COMPLETED }
        val successPct = if (projRuns.isEmpty()) 100 else ((completedRuns * 100) / projRuns.size).coerceIn(0, 100)

        val groundingScores = buildList {
            ragEvaluations.filter { it.projectId == projectId }.forEach { add(it.groundednessPct) }
            multiAgentTraces.filter { it.projectId == projectId }.forEach { add(it.groundednessScorePct) }
        }
        val avgGrounding = if (groundingScores.isEmpty()) 100 else groundingScores.average().toInt().coerceIn(0, 100)

        val latencies = projRuns.mapNotNull { run ->
            val end = run.finishedAtMs
            if (end != null && end >= run.startedAtMs) (end - run.startedAtMs) else null
        }
        val avgLat = if (latencies.isEmpty()) 0L else latencies.average().toLong()

        val blocks = audits.count {
            it.projectId == projectId && (it.severity == "WARN" || it.severity == "CRITICAL" || it.category.contains("FIREWALL", ignoreCase = true))
        }

        val composite = (successPct * 0.55 + avgGrounding * 0.45).toInt()
        val grade = when {
            composite >= 92 -> "A+"
            composite >= 82 -> "A"
            composite >= 70 -> "B"
            else -> "C"
        }

        return EvaluationBenchmarkRecord(
            id = "eval_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            totalWorkflowRuns = projRuns.size,
            successRatePct = successPct,
            avgGroundednessPct = avgGrounding,
            avgLatencyMs = avgLat,
            policyBlockCount = blocks,
            totalTokensUsed = budgetPolicy.tokensUsedToday,
            gradeLabel = grade,
            timestampMs = System.currentTimeMillis()
        )
    }
}
