package ai.ritav.agiagent.domain

import kotlinx.serialization.Serializable

@Serializable
enum class AgentSpecies(
    val displayName: String,
    val tagline: String,
    val accentHex: Long
) {
    AURELIA_ORB("Aurelia Orb", "Halo Coordinator Spirit", 0xFFFFB547),
    PIXEL_SPROUT("Pixel Sprout", "Hologram Code Spirit", 0xFF00E5CC),
    PRISM_FOX("Prism Fox", "Creative Prism Spirit", 0xFFFF6EC7),
    AEGIS_CUB("Aegis Cub", "Shield Guardian Spirit", 0xFF38BDF8),
    LUMA_OWL("Luma Owl", "Research Optics Spirit", 0xFFA78BFA),
    ECHO_JELLY("Echo Jelly", "Media Wave Spirit", 0xFF2CEAA3),
    BOT_PUFF("Bot-Puff", "QA Verifier Spirit", 0xFFFDE047),
    TURBO_CAT("Turbo Cat", "Automation Dash Spirit", 0xFFFF7A59),
    ARCADE_SPRITE("Arcade Sprite", "Co-Play Game Spirit", 0xFF60A5FA),
    NOVA_SEED("Nova Seed", "Generalist Lotus Spirit", 0xFF34D399)
}

@Serializable
enum class AgentStatus(val label: String) {
    READY("Ready"),
    WORKING("Working"),
    WAITING_PERMISSION("Waiting Permission"),
    WAITING_DEPENDENCY("Waiting Dependency"),
    PAUSED("Paused"),
    SLEEPING("Sleeping"),
    RECOVERING("Recovering"),
    COMPLETED("Completed"),
    ERROR("Error"),
    OFFLINE("Offline")
}

@Serializable
enum class PortType(val label: String, val colorHex: Long) {
    TASK("Task", 0xFF00E5CC),
    MESSAGE("Message", 0xFF38BDF8),
    DATA("Data", 0xFFA78BFA),
    FILE("File", 0xFFFFB547),
    IMAGE("Image", 0xFFFF6EC7),
    AUDIO("Audio", 0xFF2CEAA3),
    VIDEO("Video", 0xFFF97316),
    EVENT("Event", 0xFFFDE047),
    APPROVAL("Approval", 0xFFFF5C8A),
    STATUS("Status", 0xFF94A3B8),
    OUTPUT("Output", 0xFF10B981)
}

@Serializable
enum class NodeCategory {
    AGENT,
    GROUP_FRAME,
    APP_CONNECTOR,
    BROWSER_CONNECTOR,
    WEBSITE_ORIGIN,
    INPUT,
    OUTPUT,
    APPROVAL_GATE,
    SCHEDULE_TRIGGER,
    HTTP_REQUEST,
    DATA_TRANSFORM,
    CONDITION_IF,
    KNOWLEDGE_RAG,
    SWITCH_ROUTER,
    LOOP_ITERATOR,
    MERGE_JOIN,
    DELAY_TIMER,
    NOTIFICATION,
    ERROR_HANDLER,
    SUB_WORKFLOW
}

@Serializable
enum class TaskLifecycleState(val label: String) {
    CREATED("Created"),
    UNDERSTANDING("Understanding"),
    PLANNING("Planning"),
    WAITING_PERMISSION("Waiting Permission"),
    WAITING_DEPENDENCY("Waiting Dependency"),
    EXECUTING("Executing"),
    VERIFYING("Verifying"),
    DELIVERING("Delivering"),
    LEARNING("Learning"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    SLEEPING("Sleeping"),
    RECOVERING("Recovering"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@Serializable
enum class ConnectorStatus(val label: String) {
    CONNECTED("Connected"),
    LIMITED("Limited"),
    PENDING_CONSENT("Pending Consent"),
    UNAVAILABLE("Unavailable"),
    REVOKED("Revoked"),
    ERROR("Error")
}

@Serializable
enum class WebsitePermissionChoice(val label: String) {
    ALWAYS_ALLOW_ACTION("Always allow this action"),
    ONLY_THIS_TIME("Only this time"),
    DENY("Deny"),
    ALLOW_SELECTED_ONCE("Allow selected permissions for this site once"),
    ALWAYS_ALLOW_SELECTED("Always allow selected permissions for this site")
}

@Serializable
enum class WebsiteCapability(val label: String, val highRisk: Boolean = false) {
    READ("Read"),
    SEARCH("Search"),
    NAVIGATE("Navigate"),
    DRAFT("Draft"),
    ADD("Add"),
    EDIT("Edit"),
    UPLOAD("Upload", true),
    DOWNLOAD("Download"),
    DELETE("Delete", true),
    SEND_POST("Send / Post", true),
    ACCOUNT_SETTINGS("Account Settings", true),
    SENSITIVE_ACTION("Sensitive Action", true)
}

@Serializable
enum class MemoryClass(val label: String) {
    EPISODIC("Episodic"),
    SEMANTIC("Semantic"),
    PROCEDURAL("Procedural")
}

@Serializable
enum class TrustZone(val label: String) {
    RAW_SOURCE("Raw Source"),
    OBSERVED("Observed"),
    CANDIDATE("Candidate"),
    VALIDATED("Validated"),
    VERIFIED("Verified"),
    ACTIVE("Active")
}

@Serializable
enum class GovernorMode(val label: String, val maxConcurrentAgents: Int, val description: String) {
    CONSERVATIVE("Conservative", 2, "Minimal battery & heat, 1-2 active workers"),
    BALANCED("Balanced", 4, "Adaptive CPU/GPU/NPU scheduling with thermal guard"),
    PERFORMANCE("Performance", 8, "High throughput local multi-agent parallelism"),
    INTERACTIVE_PRIORITY("Interactive Priority", 3, "Prioritizes 120Hz UI & active chat responsiveness"),
    EMERGENCY("Emergency", 0, "All non-critical execution halted, checkpoints saved")
}

@Serializable
enum class ProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val requiresKey: Boolean,
    val modelsPageUrl: String = "",
    val apiKeyPageUrl: String = "",
    val suggestedModels: List<String> = emptyList()
) {
    ON_DEVICE_LOCAL(
        displayName = "On-Device CPU/GPU/NPU",
        defaultBaseUrl = "local://on-device-runtime",
        requiresKey = false
    ),
    LOCAL_SERVER(
        displayName = "Local LLM Server (Ollama/llama.cpp)",
        defaultBaseUrl = "http://127.0.0.1:11434/v1",
        requiresKey = false,
        modelsPageUrl = "https://ollama.com/library",
        apiKeyPageUrl = "https://ollama.com/download",
        suggestedModels = listOf("llama3.2", "qwen2.5-coder", "deepseek-r1:8b")
    ),
    GEMINI(
        displayName = "Google Gemini API",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        requiresKey = true,
        modelsPageUrl = "https://ai.google.dev/gemini-api/docs/models",
        apiKeyPageUrl = "https://aistudio.google.com/apikey",
        suggestedModels = listOf(
            "gemini-3-flash-preview",
            "gemini-3.1-pro-preview",
            "gemini-3.1-flash-lite",
            "gemini-3-pro-preview",
            "gemini-4-neon"
        )
    ),
    OPENAI_COMPAT(
        displayName = "OpenAI Compatible",
        defaultBaseUrl = "https://api.openai.com/v1",
        requiresKey = true,
        modelsPageUrl = "https://platform.openai.com/docs/models",
        apiKeyPageUrl = "https://platform.openai.com/api-keys",
        suggestedModels = listOf("gpt-4o-mini", "gpt-4o", "o3-mini")
    ),
    ANTHROPIC(
        displayName = "Anthropic (Claude)",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        requiresKey = true,
        modelsPageUrl = "https://docs.anthropic.com/en/docs/about-claude/models/overview",
        apiKeyPageUrl = "https://console.anthropic.com/settings/keys",
        suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-7-sonnet-latest", "claude-3-5-haiku-latest")
    ),
    GROQ(
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        requiresKey = true,
        modelsPageUrl = "https://console.groq.com/docs/models",
        apiKeyPageUrl = "https://console.groq.com/keys",
        suggestedModels = listOf("llama-3.3-70b-versatile", "qwen-2.5-coder-32b", "deepseek-r1-distill-llama-70b")
    ),
    MISTRAL(
        displayName = "Mistral",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        requiresKey = true,
        modelsPageUrl = "https://docs.mistral.ai/getting-started/models/models_overview/",
        apiKeyPageUrl = "https://console.mistral.ai/api-keys",
        suggestedModels = listOf("mistral-small-latest", "codestral-latest", "mistral-large-latest")
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        requiresKey = true,
        modelsPageUrl = "https://openrouter.ai/models",
        apiKeyPageUrl = "https://openrouter.ai/keys",
        suggestedModels = listOf("google/gemini-3-flash-preview", "anthropic/claude-sonnet-4", "deepseek/deepseek-chat-v3-0324")
    ),
    CUSTOM_HTTPS(
        displayName = "Custom HTTPS Endpoint",
        defaultBaseUrl = "https://",
        requiresKey = true,
        modelsPageUrl = "https://platform.openai.com/docs/api-reference/models",
        apiKeyPageUrl = "https://openrouter.ai/keys",
        suggestedModels = listOf("default-model")
    )
}

@Serializable
enum class KeyState(val label: String) {
    ACTIVE("Active"),
    COOLING("Cooling"),
    EXHAUSTED("Exhausted"),
    INVALID("Invalid"),
    DISABLED("Disabled")
}

@Serializable
data class AgentPort(
    val id: String,
    val label: String,
    val type: PortType,
    val isInput: Boolean
)

@Serializable
data class AgentNode(
    val id: String,
    val projectId: String,
    val name: String,
    val role: String,
    val species: AgentSpecies,
    val category: NodeCategory = NodeCategory.AGENT,
    val personalInstructions: String,
    val status: AgentStatus = AgentStatus.READY,
    val currentTaskSummary: String = "Standby",
    val progress: Float = 0f,
    val x: Float,
    val y: Float,
    val modelLabel: String = "On-Device Ritav Core (CPU/NPU)",
    val providerType: ProviderType = ProviderType.ON_DEVICE_LOCAL,
    val assignedKeyId: String? = null,
    val memoryScope: String = "Private Agent Mind",
    val resourceCpuPct: Int = 4,
    val canSpawnAgents: Boolean = false,
    val canCreateProjects: Boolean = false,
    val hasPendingApproval: Boolean = false,
    val inputPorts: List<AgentPort> = defaultInputPorts(),
    val outputPorts: List<AgentPort> = defaultOutputPorts(),
    val capabilities: List<WebsiteCapability> = listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT),
    val sleepMinutesRemaining: Int? = null,
    /** Persisted absolute wake deadline; null is an untimed/manual sleep. */
    val sleepUntilMs: Long? = null,
    val autoResumeEnabled: Boolean = true,
    val isCeo: Boolean = false,
    val ceoScopeDomain: String = "",
    val nodeConfig: Map<String, String> = emptyMap()
)

fun defaultInputPorts(): List<AgentPort> = listOf(
    AgentPort("in_task", "Task", PortType.TASK, true),
    AgentPort("in_msg", "Message", PortType.MESSAGE, true),
    AgentPort("in_data", "Data", PortType.DATA, true)
)

fun defaultOutputPorts(): List<AgentPort> = listOf(
    AgentPort("out_task", "Task", PortType.TASK, false),
    AgentPort("out_msg", "Message", PortType.MESSAGE, false),
    AgentPort("out_out", "Output", PortType.OUTPUT, false)
)

@Serializable
data class GraphWire(
    val id: String,
    val projectId: String,
    val sourceNodeId: String,
    val sourcePortId: String,
    val targetNodeId: String,
    val targetPortId: String,
    val portType: PortType,
    val label: String = "",
    val filterRule: String = "All verified messages",
    val isActivePulse: Boolean = false,
    val isBidirectional: Boolean = true,
    val bridgeId: String? = null
)

@Serializable
enum class WireFlowDirection {
    FORWARD, // source -> target (delegating task/data/message)
    REVERSE  // target -> source (returning completed result / review back up to parent/supervisor)
}

data class ActiveWirePacket(
    val wireId: String,
    val direction: WireFlowDirection,
    val label: String,
    val progress: Float, // 0f..1f along travel direction
    val portType: PortType,
    val startedAtMs: Long = System.currentTimeMillis()
)

@Serializable
enum class WorkflowRunStatus(val label: String) {
    RUNNING("Running"),
    PAUSED_APPROVAL("Waiting Approval"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@Serializable
data class WorkflowStepRecord(
    val stepIndex: Int,
    val nodeId: String,
    val nodeName: String,
    val categoryLabel: String,
    val direction: String = "FORWARD", // FORWARD | REVERSE_REVIEW
    val status: String, // OK | WAITING_APPROVAL | SKIPPED | ERROR
    val inputPreview: String,
    val outputPreview: String,
    val executionLocation: String,
    val durationMs: Long,
    val errorMessage: String? = null,
    val attempts: Int = 1
)

@Serializable
data class WorkflowCheckpoint(
    val runId: String,
    val projectId: String,
    val triggerInput: String,
    val nextNodeIds: List<String> = emptyList(),
    val nextPayloadsByNodeId: Map<String, String> = emptyMap(),
    val completedSteps: List<WorkflowStepRecord> = emptyList(),
    val pausedAtNodeId: String? = null,
    val waitingApprovalId: String? = null,
    val reason: String = "Checkpoint saved",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class WorkflowExecutionRun(
    val id: String,
    val projectId: String,
    val triggerLabel: String,
    val status: WorkflowRunStatus,
    val startedAtMs: Long,
    val finishedAtMs: Long? = null,
    val executionLocationSummary: String = "This Device (Local)",
    val steps: List<WorkflowStepRecord> = emptyList(),
    val checkpointId: String? = null
)

@Serializable
data class GroupFrame(
    val id: String,
    val projectId: String,
    val title: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val accentHex: Long = 0xFF00E5CC
)

@Serializable
data class ChatGroup(
    val id: String,
    val projectId: String,
    val name: String,
    val instructions: String,
    val memberAgentIds: List<String>,
    val canPostAgentIds: List<String>,
    val linkedGroupIds: List<String> = emptyList()
)

@Serializable
data class ChatMessage(
    val id: String,
    val projectId: String,
    val threadId: String, // agentId or groupId
    val isGroupThread: Boolean,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val senderSpecies: AgentSpecies? = null,
    val isUser: Boolean,
    val isSystemNotice: Boolean = false,
    val content: String,
    val timestampMs: Long,
    val provenanceTag: String = "Local Runtime",
    val untrustedExternalData: Boolean = false,
    val citedMemories: List<String> = emptyList(),
    val reroutePayload: String? = null,
    val suggestedAgentId: String? = null,
    val suggestedAgentName: String? = null,
    val rerouteReason: String? = null,
    val reroutedDone: Boolean = false
)

@Serializable
data class TaskItem(
    val id: String,
    val projectId: String,
    val assignedAgentId: String,
    val title: String,
    val expectedRole: String,
    val state: TaskLifecycleState,
    val checkpoint: String,
    val nextStep: String,
    val progress: Float = 0f,
    val createdAtMs: Long,
    val dependsOnTaskId: String? = null,
    val blockedReason: String? = null,
    val checkpointHistory: List<String> = emptyList(),
    val lastUpdatedMs: Long = 0L
)

@Serializable
data class ApprovalRequest(
    val id: String,
    val projectId: String,
    val projectName: String,
    val agentId: String,
    val agentName: String,
    val taskTitle: String,
    val targetName: String,
    val requestedAction: String,
    val reason: String,
    val riskLevel: String,
    val requestedCapabilities: List<WebsiteCapability>,
    val timestampMs: Long,
    val resolvedChoice: WebsitePermissionChoice? = null
)

@Serializable
data class ConnectorEntry(
    val id: String,
    val projectId: String,
    val name: String,
    val kind: String, // "App", "Browser", "Website", "Tool"
    val originOrPackage: String,
    val status: ConnectorStatus,
    val capabilities: List<WebsiteCapability>,
    val assignedAgentIds: List<String>,
    val parentBrowserId: String? = null,
    val lastDiagnosticNote: String = ""
)

@Serializable
data class MemoryRecord(
    val id: String,
    val projectId: String,
    val agentId: String,
    val memoryClass: MemoryClass,
    val trustZone: TrustZone,
    val title: String,
    val mechanism: String,
    val confidence: Float,
    val evidenceCount: Int,
    val updatedAtMs: Long
)

@Serializable
data class ProjectBridge(
    val id: String,
    val sourceProjectId: String,
    val sourceAgentId: String,
    val targetProjectId: String,
    val targetAgentId: String,
    val allowedType: PortType,
    val purpose: String,
    val expiresLabel: String,
    val active: Boolean = true
)

@Serializable
data class AuditEvent(
    val id: String,
    val projectId: String,
    val category: String,
    val summary: String,
    val provenance: String,
    val timestampMs: Long,
    val severity: String = "INFO"
)

@Serializable
data class ApiKeyRecord(
    val id: String,
    val providerType: ProviderType,
    val label: String,
    val maskedTail: String,
    val customBaseUrl: String = "",
    val modelId: String,
    val state: KeyState = KeyState.ACTIVE,
    val priority: Int = 1,
    val dailyRequestLimit: Int = 200,
    val requestsToday: Int = 0,
    val isLocalServer: Boolean = false,
    val assignedRoleTags: List<String> = emptyList(),
    val lastVerifiedModelMatch: Boolean? = null
)

@Serializable
data class ProjectArtifactFile(
    val id: String,
    val projectId: String,
    val relativePath: String,
    val language: String,
    val content: String,
    val createdByAgent: String,
    val updatedAtMs: Long,
    val isPreviewableWeb: Boolean = false
)

@Serializable
data class LocalModelManifest(
    val id: String,
    val name: String,
    val version: String,
    val runtime: String,
    val accelerator: String,
    val sizeMb: Int,
    val sha256Short: String,
    val isLatest: Boolean,
    val isInstalledLocally: Boolean,
    val channelTag: String = "stable",
    val rollbackVersion: String? = null,
    val verifiedIntegrity: Boolean = false,
    val sharedWithRitavEcosystem: Boolean = false,
    /** SHA-256 file ID returned by the private GGUF importer; null means catalogue-only metadata. */
    val localFileId: String? = null
)

@Serializable
data class UserAccountProfile(
    val isSignedIn: Boolean = false,
    val displayName: String = "Local Owner",
    val email: String = "",
    val tier: String = "Community Local (Free Forever)",
    val storageMode: String = "100% On-Device Storage & Compute"
)

@Serializable
data class Project(
    val id: String,
    val name: String,
    val description: String,
    val instructions: String,
    val isLocalOnly: Boolean = true,
    val autoSwitchOnLimit: Boolean = false,
    val createdAtMs: Long
)

@Serializable
data class CeoConflictProposal(
    val id: String,
    val projectId: String,
    val title: String,
    val scopeDomain: String,
    val proposingCeoIds: List<String>,
    val proposingCeoNames: List<String>,
    val optionA: String,
    val optionB: String,
    val ruleUsed: String = "Pending Arbitration",
    val resolvedDecision: String? = null,
    val timestampMs: Long
)

@Serializable
data class ProposedFactoryAgent(
    val name: String,
    val role: String,
    val species: AgentSpecies,
    val instructions: String,
    val capabilities: List<WebsiteCapability> = listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT)
)

@Serializable
data class FactoryBlueprintProposal(
    val id: String,
    val projectId: String,
    val ceoName: String,
    val goal: String,
    val proposedAgents: List<ProposedFactoryAgent>,
    val proposedWires: List<String>,
    val safetyBoundaryNote: String,
    val status: String = "DRY_RUN", // "DRY_RUN", "APPROVED", "DISCARDED"
    val timestampMs: Long
)

data class ComputerUseRunState(
    val isRunning: Boolean = false,
    val activeStepIndex: Int = -1, // 0..7
    val targetLabel: String = "Local Scoped Surface",
    val statusNote: String = "Idle — ready for a policy-flow simulation (not live computer control).",
    val uiShiftAborted: Boolean = false,
    val simulationComplete: Boolean = false
)

@Serializable
enum class RemoteOsPlatform(val label: String, val defaultAppHint: String) {
    WINDOWS("Windows", "notepad"),
    MACOS("macOS", "Safari"),
    LINUX("Linux", "firefox"),
    IOS("iOS", "Shortcuts")
}

@Serializable
enum class RemoteTransportMode(val label: String) {
    AUTO_FAILOVER("Auto (LAN → VPN)"),
    LAN_DIRECT("LAN Direct"),
    VPN_MESH("VPN / Tailscale Mesh"),
    ENCRYPTED_RELAY("E2EE Relay (external service required)")
}

@Serializable
enum class HostCapabilityScope(val label: String) {
    OPEN_APP("Launch Apps"),
    STEAM_LIBRARY_READ("Read Steam Library"),
    OPEN_URL("Open URLs"),
    RUN_TERMINAL("Read-only diagnostics"),
    SYSTEM_TELEMETRY("System Telemetry"),
    FILE_WORKSPACE("Workspace Files"),
    FILE_CONTENT_READ("Read Project File Contents"),
    FILE_CONTENT_WRITE("Edit Project Files"),
    BROWSER_CONTROL("Browser Actions")
}

@Serializable
enum class RemoteHostStatus(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    WAITING_HOST("Waiting for Host"),
    REVOKED("Revoked")
}

@Serializable
data class LocalDeviceIdentity(
    val deviceId: String,
    val deviceName: String,
    val publicFingerprintSha256: String,
    val createdAtMs: Long = 0L
)

@Serializable
data class RemoteTaskDispatchLog(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val action: String,
    val target: String,
    val transportUsed: String,
    val status: String, // EXECUTED, WAITING_OFFLINE, DENIED_PERMISSION, REVOKED, ERROR
    val outputPreview: String,
    val encryptedEnvelopeUsed: Boolean = false,
    val latencyMs: Long = 0L,
    val timestampMs: Long = 0L,
    val websiteConnectorId: String? = null,
    val websiteAgentId: String? = null
)

@Serializable
data class RemoteHostAdapterInfo(
    val id: String,
    val displayName: String,
    val version: String
)

@Serializable
data class RemoteDeviceBridgeConfig(
    val id: String,
    val name: String,
    val platform: RemoteOsPlatform,
    val hostUrl: String,
    val pairingToken: String = "",
    val isConnected: Boolean = false,
    val lastStatusNote: String = "Pair with Ritav Personal Host (port 7742)",
    val transportMode: RemoteTransportMode = RemoteTransportMode.AUTO_FAILOVER,
    val vpnMeshUrl: String = "",
    val relayUrl: String = "",
    val hostPublicFingerprint: String = "",
    val allowedCapabilities: List<HostCapabilityScope> = listOf(
        HostCapabilityScope.OPEN_APP,
        HostCapabilityScope.OPEN_URL,
        HostCapabilityScope.SYSTEM_TELEMETRY
    ),
    /** Null until a successful /api/health probe reports the desktop host's own allowlist. */
    val hostGrantedCapabilities: List<HostCapabilityScope>? = null,
    /** Optional, authenticated metadata about dedicated desktop application adapters. */
    val hostAdapters: List<RemoteHostAdapterInfo>? = null,
    val hostStatus: RemoteHostStatus = RemoteHostStatus.OFFLINE,
    val revoked: Boolean = false,
    val lastSeenAtMs: Long = 0L,
    val hasVaultSecret: Boolean = false
)

@Serializable
enum class ConnectorAuthType(val label: String) {
    NONE("No Auth"),
    BEARER_TOKEN("Bearer Token"),
    API_KEY_HEADER("API Key Header"),
    BASIC_AUTH("Basic Auth (user:pass)"),
    QUERY_PARAM_KEY("Query Param Key"),
    URL_PATH_TOKEN("URL Path Token (Keystore)")
}

@Serializable
enum class BuiltInConnectorPreset(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultAuthType: ConnectorAuthType,
    val defaultAuthHeaderName: String,
    val defaultHeaders: Map<String, String>,
    val testPath: String,
    val defaultMethod: String = "GET",
    val sampleBody: String = ""
) {
    GITHUB(
        displayName = "GitHub REST API",
        defaultBaseUrl = "https://api.github.com",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2026-03-10"),
        testPath = "/user"
    ),
    TELEGRAM_BOT(
        displayName = "Telegram Bot API",
        defaultBaseUrl = "https://api.telegram.org/bot__RITAV_SECRET_PATH__",
        defaultAuthType = ConnectorAuthType.URL_PATH_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "getMe"
    ),
    SLACK_WEBHOOK(
        displayName = "Slack Incoming Webhook",
        defaultBaseUrl = "https://hooks.slack.com/services/__RITAV_SECRET_PATH__",
        defaultAuthType = ConnectorAuthType.URL_PATH_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "",
        defaultMethod = "POST",
        sampleBody = """{"text": "{{input}}"}"""
    ),
    DISCORD_WEBHOOK(
        displayName = "Discord Webhook",
        defaultBaseUrl = "https://discord.com/api/webhooks/__RITAV_SECRET_PATH__",
        defaultAuthType = ConnectorAuthType.URL_PATH_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "",
        defaultMethod = "POST",
        sampleBody = """{"content": "{{input}}"}"""
    ),
    GITLAB(
        displayName = "GitLab REST API",
        defaultBaseUrl = "https://gitlab.com/api/v4",
        defaultAuthType = ConnectorAuthType.API_KEY_HEADER,
        defaultAuthHeaderName = "PRIVATE-TOKEN",
        defaultHeaders = mapOf("Accept" to "application/json"),
        testPath = "/user"
    ),
    FIGMA(
        displayName = "Figma REST API",
        defaultBaseUrl = "https://api.figma.com/v1",
        defaultAuthType = ConnectorAuthType.API_KEY_HEADER,
        defaultAuthHeaderName = "X-Figma-Token",
        defaultHeaders = mapOf("Accept" to "application/json"),
        testPath = "/me"
    ),
    SLACK_WEB_API(
        displayName = "Slack Web API",
        defaultBaseUrl = "https://slack.com/api",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "/auth.test",
        defaultMethod = "POST"
    ),
    MICROSOFT_GRAPH(
        displayName = "Microsoft Graph",
        defaultBaseUrl = "https://graph.microsoft.com/v1.0",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Accept" to "application/json"),
        testPath = "/me"
    ),
    LINEAR_GRAPHQL(
        displayName = "Linear GraphQL API",
        defaultBaseUrl = "https://api.linear.app/graphql",
        defaultAuthType = ConnectorAuthType.API_KEY_HEADER,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "",
        defaultMethod = "GRAPHQL",
        sampleBody = """query RitavViewer { viewer { id name email } }"""
    ),
    NOTION(
        displayName = "Notion API",
        defaultBaseUrl = "https://api.notion.com/v1",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Notion-Version" to "2022-06-28", "Content-Type" to "application/json"),
        testPath = "/users/me"
    ),
    GRAPHQL(
        displayName = "GraphQL Endpoint",
        defaultBaseUrl = "https://",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Content-Type" to "application/json"),
        testPath = "",
        defaultMethod = "GRAPHQL",
        sampleBody = """query { __typename }"""
    ),
    CUSTOM_REST(
        displayName = "Custom REST API",
        defaultBaseUrl = "https://",
        defaultAuthType = ConnectorAuthType.BEARER_TOKEN,
        defaultAuthHeaderName = "Authorization",
        defaultHeaders = mapOf("Accept" to "application/json"),
        testPath = ""
    )
}

@Serializable
data class SavedIntegrationConnector(
    val id: String,
    val projectId: String,
    val name: String,
    val preset: BuiltInConnectorPreset = BuiltInConnectorPreset.CUSTOM_REST,
    val baseUrl: String,
    val authType: ConnectorAuthType = ConnectorAuthType.NONE,
    val authHeaderName: String = "Authorization",
    val authQueryParamName: String = "api_key",
    val maskedSecretTail: String = "",
    val defaultHeaders: Map<String, String> = emptyMap(),
    val defaultQueryParams: Map<String, String> = emptyMap(),
    val isLocalServer: Boolean = false,
    val lastTestStatus: String = "Untested",
    val lastTestedAtMs: Long = 0L,
    val enabled: Boolean = true,
    /** OAuth credentials are Keystore-only; only non-secret metadata is stored here. */
    val usesOAuthTokens: Boolean = false,
    val oauthClientId: String = "",
    val oauthExpiresAtEpochMs: Long? = null,
    val oauthRefreshExpiresAtEpochMs: Long? = null,
    val oauthGrantedScopes: List<String> = emptyList(),
    val oauthHasRefreshToken: Boolean = false,
    /** Versioned SHA-256 fingerprint of the authenticated provider account; raw IDs are never stored. */
    val oauthAccountFingerprint: String? = null
)

@Serializable
enum class LocalLlmBackend(
    val displayName: String,
    val defaultBaseUrl: String,
    val discoveryPath: String,
    val openAiCompatSuffix: String
) {
    OLLAMA(
        displayName = "Ollama (Local / LAN)",
        defaultBaseUrl = "http://127.0.0.1:11434",
        discoveryPath = "/api/tags",
        openAiCompatSuffix = "/v1"
    ),
    LM_STUDIO(
        displayName = "LM Studio",
        defaultBaseUrl = "http://127.0.0.1:1234/v1",
        discoveryPath = "/models",
        openAiCompatSuffix = ""
    ),
    LLAMA_CPP(
        displayName = "llama.cpp Server",
        defaultBaseUrl = "http://127.0.0.1:8080/v1",
        discoveryPath = "/models",
        openAiCompatSuffix = ""
    ),
    VLLM_OPENAI(
        displayName = "vLLM / Local OpenAI",
        defaultBaseUrl = "http://127.0.0.1:8000/v1",
        discoveryPath = "/models",
        openAiCompatSuffix = ""
    )
}

@Serializable
data class ModelRegistryEntry(
    val id: String,
    val modelId: String,
    val displayName: String,
    val providerType: ProviderType,
    val isLocal: Boolean = false,
    val localBackend: LocalLlmBackend? = null,
    val endpointUrl: String = "",
    val contextWindowTokens: Int = 32768,
    val supportsToolCalling: Boolean = true,
    val supportsStructuredJson: Boolean = true,
    val inputCostPer1MTokensUsd: Double = 0.0,
    val outputCostPer1MTokensUsd: Double = 0.0,
    val sizeLabel: String = "",
    val familyLabel: String = "",
    val discoveredAtMs: Long = 0L
)

@Serializable
data class AiBudgetAndPrivacyPolicy(
    val dailyTokenLimit: Int = 250_000,
    val dailyCostLimitUsd: Double = 5.0,
    val requestTimeoutSeconds: Int = 45,
    val maxToolCallSteps: Int = 4,
    val dataMinimizationEnabled: Boolean = true,
    val redactBeforeLocalServer: Boolean = false,
    val fallbackToLocalOnBudgetExceeded: Boolean = true,
    val tokensUsedToday: Int = 0,
    val estimatedCostUsdToday: Double = 0.0,
    val requestsCountToday: Int = 0,
    val lastResetDayKey: String = ""
)

@Serializable
enum class KnowledgeScope(val label: String) {
    PROJECT_SHARED("Project Shared"),
    AGENT_PRIVATE("Agent Private"),
    GLOBAL_VERIFIED("Global Verified")
}

@Serializable
data class KnowledgeDocumentRecord(
    val id: String,
    val projectId: String,
    val agentId: String? = null,
    val title: String,
    val fileName: String,
    val mimeType: String = "text/plain",
    val scope: KnowledgeScope = KnowledgeScope.PROJECT_SHARED,
    val sizeBytes: Long = 0L,
    val chunkCount: Int = 0,
    val quarantinedChunkCount: Int = 0,
    val vectorIds: List<String> = emptyList(),
    val sha256Short: String = "",
    val indexedAtMs: Long = 0L,
    val previewExcerpt: String = ""
)

@Serializable
enum class MultiAgentTeamMode(val displayName: String, val summary: String) {
    SUPERVISOR_DELEGATION(
        displayName = "Supervisor Delegation",
        summary = "Lead decomposes goal, assigns bounded subtasks to specialists, and synthesizes a cited report."
    ),
    PARALLEL_CREW(
        displayName = "Parallel Crew",
        summary = "Specialists analyze independently against local RAG docs, then lead merges verified outputs."
    ),
    CRITIC_REVIEW_LOOP(
        displayName = "Critic-Review Loop",
        summary = "Builder drafts solution, Critic verifies citations & safety, and Builder refines within bounds."
    )
}

@Serializable
data class MultiAgentHandoffStep(
    val stepIndex: Int,
    val fromAgentName: String,
    val toAgentName: String,
    val roleLabel: String,
    val objective: String,
    val outputPreview: String,
    val provenance: String,
    val citations: List<String> = emptyList(),
    val latencyMs: Long = 0L,
    val tokensUsed: Int = 0,
    val blockedOrQuarantined: Boolean = false
)

@Serializable
data class MultiAgentRunTrace(
    val id: String,
    val projectId: String,
    val mode: MultiAgentTeamMode,
    val goal: String,
    val maxHandoffs: Int = 3,
    val startedAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val steps: List<MultiAgentHandoffStep> = emptyList(),
    val finalSynthesis: String = "",
    val citations: List<String> = emptyList(),
    val groundednessScorePct: Int = 0,
    val totalTokens: Int = 0,
    val status: String = "COMPLETED",
    /** Deterministic execution telemetry, not a claim about semantic answer quality. */
    val successfulSteps: Int = 0,
    val failedSteps: Int = 0,
    val executionSuccessPct: Int = 0,
    val evaluationSummary: String = ""
)

@Serializable
data class RagEvaluationResult(
    val id: String,
    val projectId: String,
    val query: String,
    val timestampMs: Long,
    val retrievedChunks: Int,
    val topScorePct: Int,
    val groundednessPct: Int,
    val citationCount: Int,
    val latencyMs: Float,
    val firewallPassed: Boolean,
    val injectionSafe: Boolean,
    val summaryNote: String
)

@Serializable
enum class BrowserActionType(val label: String, val isMutating: Boolean) {
    NAVIGATE_INSPECT("Inspect Page", false),
    EXTRACT_DOM("Extract DOM Tree", false),
    CLICK_SELECTOR("Click Element", true),
    FILL_INPUT("Fill Input", true),
    SUBMIT_FORM("Submit Form", true)
}

@Serializable
data class BrowserDomActionRecord(
    val id: String,
    val projectId: String,
    val url: String,
    val actionType: BrowserActionType,
    val selector: String = "",
    val inputValuePreview: String = "",
    val requiresApproval: Boolean = false,
    val approved: Boolean = false,
    val status: String = "EXECUTED", // EXECUTED, PENDING_APPROVAL, BLOCKED_POLICY, WAITING_OFFLINE, ERROR
    val extractedDomSummary: String = "",
    val extractedElements: List<String> = emptyList(),
    val latencyMs: Long = 0L,
    val timestampMs: Long = 0L,
    // Persist the exact connector and optional agent scope used for this browser action.
    // Defaults keep previously stored workspace records backward-compatible.
    val websiteConnectorId: String? = null,
    val websiteAgentId: String? = null
)

@Serializable
enum class SandboxExecutionMode(val label: String) {
    LOCAL_WORKSPACE_SANDBOX("Workspace Sandbox"),
    PAIRED_HOST_TERMINAL("Paired Host Terminal")
}

@Serializable
data class CodingDiffProposal(
    val id: String,
    val projectId: String,
    val relativePath: String,
    val summary: String,
    val originalContent: String,
    val proposedContent: String,
    val unifiedDiff: String,
    val linesAdded: Int = 0,
    val linesRemoved: Int = 0,
    val riskLevel: String = "MEDIUM", // LOW, MEDIUM, HIGH
    val status: String = "PENDING_REVIEW", // PENDING_REVIEW, APPROVED_APPLIED, REJECTED
    val testReportSummary: String = "",
    val testsPassed: Boolean = false,
    val createdAtMs: Long = 0L
)

@Serializable
data class GitSandboxCommit(
    val id: String,
    val projectId: String,
    val shortHash: String,
    val branch: String = "main",
    val message: String,
    val changedFiles: List<String> = emptyList(),
    val authorAgent: String = "Ritav Coding Agent",
    val timestampMs: Long = 0L
)

@Serializable
data class SandboxCommandAuditLog(
    val id: String,
    val projectId: String,
    val command: String,
    val mode: SandboxExecutionMode,
    val requiresApproval: Boolean = false,
    val status: String = "EXECUTED", // EXECUTED, PENDING_APPROVAL, BLOCKED_UNSAFE, WAITING_OFFLINE, ERROR
    val stdoutPreview: String = "",
    val exitCode: Int = 0,
    val latencyMs: Long = 0L,
    val timestampMs: Long = 0L
)

@Serializable
enum class TeamMemberRole(
    val label: String,
    val canManageMembers: Boolean,
    val canManageServers: Boolean,
    val canApproveTeamActions: Boolean,
    val canDispatchWorkerJobs: Boolean,
    val canManageScopedSecrets: Boolean
) {
    OWNER("Owner", true, true, true, true, true),
    ADMIN("Admin", true, true, true, true, true),
    OPERATOR("Operator", false, false, false, true, false),
    VIEWER("Viewer", false, false, false, false, false)
}

@Serializable
enum class TeamPermissionAction(val label: String) {
    MANAGE_MEMBERS("Manage Team Members"),
    MANAGE_SERVERS("Manage Server Pools"),
    APPROVE_ACTIONS("Approve Team Actions"),
    DISPATCH_JOB("Dispatch Worker Job"),
    READ_PROJECT_SECRET("Access Scoped Secret"),
    MANAGE_SECRETS("Manage Project Secrets"),
    VIEW_AUDIT("View Audit Trail")
}

@Serializable
data class TeamWorkspaceMember(
    val id: String,
    val displayName: String,
    val email: String,
    val role: TeamMemberRole,
    val allowedProjectIds: List<String> = emptyList(),
    val allowedServerIds: List<String> = emptyList(),
    val invitedBy: String = "Workspace Owner",
    val expiresAtMs: Long? = null,
    val revoked: Boolean = false,
    val createdAtMs: Long = 0L
)

@Serializable
data class SelfHostedServerNode(
    val id: String,
    val name: String,
    val controlPlaneUrl: String,
    val poolTag: String = "default-pool",
    val ownerMemberId: String = "member_owner",
    val allowedProjectIds: List<String> = emptyList(),
    val maxConcurrentJobs: Int = 4,
    val activeJobs: Int = 0,
    val ownerApprovedCapabilities: List<HostCapabilityScope> = listOf(
        HostCapabilityScope.SYSTEM_TELEMETRY,
        HostCapabilityScope.FILE_WORKSPACE
    ),
    val status: String = "OFFLINE", // ONLINE, OFFLINE, DRAINING, REVOKED
    val hasVaultAuthToken: Boolean = false,
    val lastHealthLatencyMs: Long = 0L,
    val lastCheckedAtMs: Long = 0L,
    val lastStatusNote: String = "Not probed yet"
)

@Serializable
data class ScopedTeamSecretRecord(
    val id: String,
    val projectId: String,
    val name: String,
    val maskedTail: String,
    val allowedRoles: List<TeamMemberRole> = listOf(TeamMemberRole.OWNER, TeamMemberRole.ADMIN),
    val createdByMemberId: String = "member_owner",
    val accessCount: Int = 0,
    val lastAccessedAtMs: Long = 0L,
    val revoked: Boolean = false,
    val createdAtMs: Long = 0L
)

@Serializable
data class TeamApprovalAndAuditRecord(
    val id: String,
    val projectId: String,
    val actorMemberId: String,
    val actorName: String,
    val actorRole: TeamMemberRole,
    val actionLabel: String,
    val targetSummary: String,
    val decision: String, // ALLOWED, DENIED, APPROVED, REVOKED, PROBED
    val reason: String,
    val timestampMs: Long = 0L
)

@Serializable
enum class PluginPermissionScope(val label: String) {
    READ_WORKSPACE_DATA("Read Workspace Data"),
    TRANSFORM_DATA("Transform Payload"),
    CALL_HTTPS_API("Outbound HTTPS API"),
    EMIT_NOTIFICATIONS("Emit Notifications"),
    A2A_PROTOCOL_CALL("A2A Peer Protocol"),
    MCP_TOOL_BRIDGE("MCP Tool Bridge")
}

@Serializable
data class PluginVersionSnapshot(
    val version: String,
    val manifestSha256: String,
    val signatureHex: String,
    val changelog: String,
    val defaultNodeConfig: Map<String, String> = emptyMap()
)

@Serializable
data class SignedPluginManifest(
    val id: String,
    val name: String,
    val author: String,
    val category: String,
    val description: String,
    val currentVersion: String,
    val availableUpgradeVersion: String? = null,
    val installed: Boolean = false,
    val enabled: Boolean = true,
    val requestedPermissions: List<PluginPermissionScope> = emptyList(),
    val grantedPermissions: List<PluginPermissionScope> = emptyList(),
    val manifestSha256: String = "",
    val signatureHex: String = "",
    val signatureVerified: Boolean = false,
    val versionHistory: List<PluginVersionSnapshot> = emptyList(),
    val nodeTemplateCategory: NodeCategory = NodeCategory.DATA_TRANSFORM,
    val defaultNodeConfig: Map<String, String> = emptyMap(),
    val installedAtMs: Long = 0L
)

@Serializable
data class ProtocolInteropEndpoint(
    val id: String,
    val name: String,
    val protocolType: String = "A2A_CARD", // A2A_CARD, MCP_SERVER
    val endpointUrl: String,
    val capabilities: List<String> = emptyList(),
    /** RPC URL advertised by a verified A2A Agent Card; blank until discovered. */
    val rpcEndpointUrl: String = "",
    val verifiedStatus: String = "UNVERIFIED", // VERIFIED, OFFLINE, BLOCKED_POLICY
    val lastCheckedAtMs: Long = 0L,
    val lastDetail: String = "Not probed yet"
)

@Serializable
data class EvaluationBenchmarkRecord(
    val id: String,
    val projectId: String,
    val suiteName: String = "Workspace Reliability & Safety Suite",
    val totalWorkflowRuns: Int = 0,
    val successRatePct: Int = 100,
    val avgGroundednessPct: Int = 0,
    val avgLatencyMs: Long = 0L,
    val policyBlockCount: Int = 0,
    val totalTokensUsed: Int = 0,
    val gradeLabel: String = "A",
    val timestampMs: Long = 0L
)

@Serializable
data class WorkspaceSnapshot(
    val schemaVersion: Int = 1,
    val projects: List<Project> = emptyList(),
    val activeProjectId: String = "",
    val agents: List<AgentNode> = emptyList(),
    val wires: List<GraphWire> = emptyList(),
    val frames: List<GroupFrame> = emptyList(),
    val groups: List<ChatGroup> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val approvals: List<ApprovalRequest> = emptyList(),
    val connectors: List<ConnectorEntry> = emptyList(),
    val memories: List<MemoryRecord> = emptyList(),
    val bridges: List<ProjectBridge> = emptyList(),
    val audits: List<AuditEvent> = emptyList(),
    val apiKeys: List<ApiKeyRecord> = emptyList(),
    val localModels: List<LocalModelManifest> = emptyList(),
    val accountProfile: UserAccountProfile = UserAccountProfile(),
    val ceoConflicts: List<CeoConflictProposal> = emptyList(),
    val factoryProposals: List<FactoryBlueprintProposal> = emptyList(),
    val artifacts: List<ProjectArtifactFile> = emptyList(),
    val remoteDevices: List<RemoteDeviceBridgeConfig> = emptyList(),
    val workflowRuns: List<WorkflowExecutionRun> = emptyList(),
    val workflowCheckpoints: List<WorkflowCheckpoint> = emptyList(),
    val savedIntegrations: List<SavedIntegrationConnector> = emptyList(),
    val modelRegistry: List<ModelRegistryEntry> = emptyList(),
    val aiBudgetPolicy: AiBudgetAndPrivacyPolicy = AiBudgetAndPrivacyPolicy(),
    val knowledgeDocuments: List<KnowledgeDocumentRecord> = emptyList(),
    val multiAgentTraces: List<MultiAgentRunTrace> = emptyList(),
    val ragEvaluations: List<RagEvaluationResult> = emptyList(),
    val localDeviceIdentity: LocalDeviceIdentity? = null,
    val remoteTaskLogs: List<RemoteTaskDispatchLog> = emptyList(),
    val browserActionLogs: List<BrowserDomActionRecord> = emptyList(),
    val codingDiffProposals: List<CodingDiffProposal> = emptyList(),
    val gitCommits: List<GitSandboxCommit> = emptyList(),
    val sandboxCommandLogs: List<SandboxCommandAuditLog> = emptyList(),
    val teamMembers: List<TeamWorkspaceMember> = emptyList(),
    val selfHostedServers: List<SelfHostedServerNode> = emptyList(),
    val scopedTeamSecrets: List<ScopedTeamSecretRecord> = emptyList(),
    val teamAuditRecords: List<TeamApprovalAndAuditRecord> = emptyList(),
    val installedPlugins: List<SignedPluginManifest> = emptyList(),
    val protocolEndpoints: List<ProtocolInteropEndpoint> = emptyList(),
    val evaluationBenchmarks: List<EvaluationBenchmarkRecord> = emptyList()
)

data class DeviceCapabilityProfile(
    val deviceModel: String,
    val osVersion: String,
    val cpuCores: Int,
    val primaryAbi: String,
    val totalRamMb: Long,
    val availRamMb: Long,
    val totalStorageGb: Long,
    val freeStorageGb: Long,
    val batteryPct: Int,
    val batteryTempC: Float,
    val thermalStatusLabel: String,
    val thermalSeverity: Int, // 0..5
    val acceleratorHint: String,
    val isLowRam: Boolean
)

data class DiscoveredAndroidApp(
    val appName: String,
    val packageName: String,
    val controlMode: String
)

data class TelemetrySample(
    val timestampMs: Long,
    val ramUsedPct: Float,
    val batteryTempC: Float,
    val thermalSeverity: Int,
    val activeConcurrency: Int
)

data class HysteresisGovernorState(
    val customMaxConcurrency: Int = 4,
    val highTempPauseC: Float = 42.0f,
    val lowTempResumeC: Float = 38.5f,
    val cooldownSecondsRemaining: Int = 0,
    val isThrottledByHysteresis: Boolean = false,
    val lastTransitionReason: String = "Nominal — hysteresis guard armed",
    val projectPriorityWeights: Map<String, Int> = emptyMap()
)

data class AutoResumeChecklistState(
    val isRunning: Boolean = false,
    val activeStepIndex: Int = -1,
    val scopeLabel: String = "Workspace",
    val statusNote: String = "Idle — atomic checkpoint resume ready (§34).",
    val completed: Boolean = false
)
