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
    KNOWLEDGE_RAG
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
    val errorMessage: String? = null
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
    val steps: List<WorkflowStepRecord> = emptyList()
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
    val verifiedIntegrity: Boolean = true,
    val sharedWithRitavEcosystem: Boolean = true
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
    val statusNote: String = "Idle — ready for 8-step verified computer-use check.",
    val uiShiftAborted: Boolean = false,
    val verifiedComplete: Boolean = false
)

@Serializable
enum class RemoteOsPlatform(val label: String, val defaultAppHint: String) {
    WINDOWS("Windows", "notepad"),
    MACOS("macOS", "Safari"),
    LINUX("Linux", "firefox"),
    IOS("iOS", "Shortcuts")
}

@Serializable
data class RemoteDeviceBridgeConfig(
    val id: String,
    val name: String,
    val platform: RemoteOsPlatform,
    val hostUrl: String,
    val pairingToken: String,
    val isConnected: Boolean = false,
    val lastStatusNote: String = "Pair with Ritav Desktop Companion (port 7742)"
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
    val workflowRuns: List<WorkflowExecutionRun> = emptyList()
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
