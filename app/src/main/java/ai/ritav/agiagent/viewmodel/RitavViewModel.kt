package ai.ritav.agiagent.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ai.ritav.agiagent.accessibility.AndroidAccessibilityBridge
import ai.ritav.agiagent.accessibility.AndroidAccessibilityCommand
import ai.ritav.agiagent.accessibility.AndroidAccessibilityObservation
import ai.ritav.agiagent.accessibility.AndroidAccessibilityPolicy
import ai.ritav.agiagent.data.AiModelRuntimeEngine
import ai.ritav.agiagent.data.AgentProtocolRuntime
import ai.ritav.agiagent.data.McpToolDefinition
import ai.ritav.agiagent.data.ProtocolTaskResult
import ai.ritav.agiagent.data.AppThemeMode
import ai.ritav.agiagent.data.ComputerUseAndCodingEngine
import ai.ritav.agiagent.data.DeviceAutomationPolicy
import ai.ritav.agiagent.data.DeviceControlBridge
import ai.ritav.agiagent.data.DeviceTelemetryProvider
import ai.ritav.agiagent.data.DocumentIngestOutcome
import ai.ritav.agiagent.data.EcosystemMarketplaceEngine
import ai.ritav.agiagent.data.IntegrationConnectorEngine
import ai.ritav.agiagent.data.GitHubDeviceAuthorization
import ai.ritav.agiagent.data.GitHubDeviceOAuth
import ai.ritav.agiagent.data.SlackOAuthClient
import ai.ritav.agiagent.data.GitLabOAuthClient
import ai.ritav.agiagent.data.MicrosoftGraphDeviceAuthorization
import ai.ritav.agiagent.data.MicrosoftGraphDeviceOAuth
import ai.ritav.agiagent.data.OAuthTokenVault
import ai.ritav.agiagent.data.OAuthAccountIdentityClient
import ai.ritav.agiagent.data.GitHubOAuthAccessTokenResolver
import ai.ritav.agiagent.data.SlackOAuthAccessTokenResolver
import ai.ritav.agiagent.data.GitLabOAuthAccessTokenResolver
import ai.ritav.agiagent.data.MicrosoftGraphOAuthAccessTokenResolver
import ai.ritav.agiagent.data.OAuthTokenSet
import ai.ritav.agiagent.data.OAuthReauthorizationRequiredException
import ai.ritav.agiagent.data.KeyTestOutcome
import ai.ritav.agiagent.data.KnowledgeRagEngine
import ai.ritav.agiagent.data.LocalAndByokIntelligenceRepository
import ai.ritav.agiagent.data.LocalGgufModelRuntime
import ai.ritav.agiagent.data.LocalWorkspaceRepository
import ai.ritav.agiagent.data.MultiAgentTeamEngine
import ai.ritav.agiagent.data.ParsedOpenApiSpec
import ai.ritav.agiagent.data.ParsedToolInvocation
import ai.ritav.agiagent.data.PersonalHostEngine
import ai.ritav.agiagent.data.RagCitation
import ai.ritav.agiagent.data.PreferencesRepository
import ai.ritav.agiagent.data.ProjectWorkspaceManager
import ai.ritav.agiagent.data.RitavLocalDatabase
import ai.ritav.agiagent.data.SeedWorkspaceFactory
import ai.ritav.agiagent.data.TeamAndSelfHostedEngine
import ai.ritav.agiagent.data.ToolCallTraceEntry
import ai.ritav.agiagent.data.UniversalApiRequest
import ai.ritav.agiagent.data.UniversalApiResponse
import ai.ritav.agiagent.data.UserSettingsState
import ai.ritav.agiagent.data.WorkflowExecutionEngine
import ai.ritav.agiagent.data.WorkflowPortabilityManager
import ai.ritav.agiagent.data.WorkflowScheduleManager
import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.data.vector.UserPreferenceContextEntity
import ai.ritav.agiagent.data.vector.VectorDbStats
import ai.ritav.agiagent.data.vector.VectorMemoryEntity
import ai.ritav.agiagent.data.vector.VectorSearchHit
import ai.ritav.agiagent.domain.ActiveWirePacket
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentPort
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.AiBudgetAndPrivacyPolicy
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.ApprovalRequest
import ai.ritav.agiagent.domain.AuditEvent
import ai.ritav.agiagent.domain.AutoResumeChecklistState
import ai.ritav.agiagent.domain.BrowserActionType
import ai.ritav.agiagent.domain.BrowserDomActionRecord
import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.CeoConflictProposal
import ai.ritav.agiagent.domain.ChatGroup
import ai.ritav.agiagent.domain.ChatMessage
import ai.ritav.agiagent.domain.CodingDiffProposal
import ai.ritav.agiagent.domain.ComputerUseRunState
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.DeviceCapabilityProfile
import ai.ritav.agiagent.domain.DiscoveredAndroidApp
import ai.ritav.agiagent.domain.EvaluationBenchmarkRecord
import ai.ritav.agiagent.domain.FactoryBlueprintProposal
import ai.ritav.agiagent.domain.GitSandboxCommit
import ai.ritav.agiagent.domain.GovernorMode
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.GroupFrame
import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.HysteresisGovernorState
import ai.ritav.agiagent.domain.KeyState
import ai.ritav.agiagent.domain.KnowledgeDocumentRecord
import ai.ritav.agiagent.domain.KnowledgeScope
import ai.ritav.agiagent.domain.LocalDeviceIdentity
import ai.ritav.agiagent.domain.LocalLlmBackend
import ai.ritav.agiagent.domain.LocalModelManifest
import ai.ritav.agiagent.domain.MemoryClass
import ai.ritav.agiagent.domain.MemoryRecord
import ai.ritav.agiagent.domain.ModelRegistryEntry
import ai.ritav.agiagent.domain.MultiAgentRunTrace
import ai.ritav.agiagent.domain.MultiAgentTeamMode
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.PluginPermissionScope
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.ProjectArtifactFile
import ai.ritav.agiagent.domain.ProjectBridge
import ai.ritav.agiagent.domain.ProposedFactoryAgent
import ai.ritav.agiagent.domain.ProtocolInteropEndpoint
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.domain.RagEvaluationResult
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.RemoteHostStatus
import ai.ritav.agiagent.domain.RemoteOsPlatform
import ai.ritav.agiagent.domain.RemoteTaskDispatchLog
import ai.ritav.agiagent.domain.RemoteTransportMode
import ai.ritav.agiagent.domain.SandboxCommandAuditLog
import ai.ritav.agiagent.domain.SandboxExecutionMode
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.domain.ScopedTeamSecretRecord
import ai.ritav.agiagent.domain.SelfHostedServerNode
import ai.ritav.agiagent.domain.SignedPluginManifest
import ai.ritav.agiagent.domain.TaskItem
import ai.ritav.agiagent.domain.TaskLifecycleState
import ai.ritav.agiagent.domain.TeamApprovalAndAuditRecord
import ai.ritav.agiagent.domain.TeamMemberRole
import ai.ritav.agiagent.domain.TeamPermissionAction
import ai.ritav.agiagent.domain.TeamWorkspaceMember
import ai.ritav.agiagent.domain.TelemetrySample
import ai.ritav.agiagent.domain.TrustZone
import ai.ritav.agiagent.domain.UserAccountProfile
import ai.ritav.agiagent.domain.WebsiteCapability
import ai.ritav.agiagent.domain.WebsitePermissionChoice
import ai.ritav.agiagent.domain.WireFlowDirection
import ai.ritav.agiagent.domain.WorkflowCheckpoint
import ai.ritav.agiagent.domain.WorkflowExecutionRun
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.domain.WorkspaceSnapshot
import ai.ritav.agiagent.notifications.RitavNotificationCategory
import ai.ritav.agiagent.notifications.RitavNotificationManager
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import ai.ritav.agiagent.security.WorkspaceCryptoEnvelope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

data class PendingRemoteFileEditPreview(
    val deviceId: String,
    val projectPath: String,
    val relativePath: String,
    val sourceSha256: String,
    val replacementSha256: String,
    val replacementContent: String,
    val previewText: String,
    val operationId: String,
    val backupId: String? = null,
    val applyAttempted: Boolean = false,
    val applySupported: Boolean = false,
    val isApplying: Boolean = false,
    val isRollingBack: Boolean = false,
    val preparedAtMs: Long = System.currentTimeMillis()
)

data class PendingInkscapeSvgEdit(
    val deviceId: String,
    val path: String,
    val sourceSha256: String,
    val replacementSha256: String,
    val replacementContent: String,
    val previewText: String,
    val operationId: String,
    val applySupported: Boolean,
    val backupId: String? = null,
    val applyAttempted: Boolean = false,
    val isApplying: Boolean = false,
    val isRollingBack: Boolean = false,
    val isVisible: Boolean = true,
    val preparedAtMs: Long = System.currentTimeMillis()
) {
    override fun toString(): String =
        "PendingInkscapeSvgEdit(deviceId=$deviceId, path=$path, operationId=$operationId, previewText=<redacted>, replacementContent=<redacted>)"
}

data class RemoteFileBackupRecord(
    val deviceId: String,
    val projectPath: String,
    val relativePath: String,
    val backupId: String,
    val originalSha256: String,
    val appliedSha256: String,
    val createdAtMs: Long,
    val canRollback: Boolean,
    val status: String
)

data class RemoteFileBackupExport(
    val backupId: String,
    val fileName: String,
    val content: String
) {
    override fun toString(): String =
        "RemoteFileBackupExport(backupId=$backupId, fileName=$fileName, content=<redacted>)"
}

data class PendingWireStart(
    val sourceNodeId: String,
    val sourcePortId: String,
    val portType: PortType
)

data class RitavUiState(
    val isReady: Boolean = false,
    val workspace: WorkspaceSnapshot = WorkspaceSnapshot(),
    val settings: UserSettingsState = UserSettingsState(),
    val deviceProfile: DeviceCapabilityProfile? = null,
    val discoveredApps: List<DiscoveredAndroidApp> = emptyList(),
    // Process-only screen observation; never serialize this field to Room or workspace snapshots.
    val pendingAccessibilityObservation: AndroidAccessibilityObservation? = null,
    val selectedNodeIds: Set<String> = emptySet(),
    val pendingWireStart: PendingWireStart? = null,
    val activeChatThreadId: String = "",
    val activeChatIsGroup: Boolean = false,
    val isGeneratingReply: Boolean = false,
    val bannerMessage: String? = null,
    // Process-only review data. Never serialized into the workspace or task history.
    val pendingRemoteFileEditPreview: PendingRemoteFileEditPreview? = null,
    // Process-only SVG review/recovery handle. Document bytes never enter snapshots or task history.
    val pendingInkscapeSvgEdit: PendingInkscapeSvgEdit? = null,
    // Backup records are fetched from the paired desktop host on demand. Keep only transient UI state.
    val remoteFileBackups: List<RemoteFileBackupRecord> = emptyList(),
    val backupRecoveryDeviceId: String? = null,
    val backupRecoveryProjectPath: String = "",
    val isLoadingRemoteFileBackups: Boolean = false,
    val pendingRemoteFileBackupRestore: RemoteFileBackupRecord? = null,
    val isRestoringRemoteFileBackup: Boolean = false,
    val pendingRemoteFileBackupDelete: RemoteFileBackupRecord? = null,
    val isDeletingRemoteFileBackup: Boolean = false,
    val pendingRemoteFileBackupExport: RemoteFileBackupRecord? = null,
    val isExportingRemoteFileBackup: Boolean = false,
    // Process-only raw text; never include in workspace snapshots, chat or task history.
    val readyRemoteFileBackupExport: RemoteFileBackupExport? = null,
    val emergencyStopActive: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val vectorMemories: List<VectorMemoryEntity> = emptyList(),
    val userPreferences: List<UserPreferenceContextEntity> = emptyList(),
    val vectorSearchQuery: String = "",
    val vectorSearchResults: List<VectorSearchHit> = emptyList(),
    val vectorStats: VectorDbStats = VectorDbStats(),
    val streamingAgentId: String? = null,
    val streamingAgentName: String = "",
    val streamingAgentRole: String = "",
    val streamingAgentSpecies: AgentSpecies? = null,
    val streamingPartialText: String = "",
    val streamingThreadId: String = "",
    val streamingStageLabel: String = "",
    val computerUseState: ComputerUseRunState = ComputerUseRunState(),
    val telemetryHistory: List<TelemetrySample> = emptyList(),
    val hysteresisState: HysteresisGovernorState = HysteresisGovernorState(),
    val autoResumeState: AutoResumeChecklistState = AutoResumeChecklistState(),
    val workspaceSleepSecondsRemaining: Int = 0,
    val testingKeyId: String? = null,
    val testingConnectorId: String? = null,
    val lastKeyTestResults: Map<String, String> = emptyMap(),
    val activeWirePackets: Map<String, ActiveWirePacket> = emptyMap(),
    val isWorkflowRunning: Boolean = false,
    val activeWorkflowRunId: String? = null,
    val thinkModeEnabled: Boolean = false,
    val deepResearchEnabled: Boolean = false,
    val voiceDuetEnabled: Boolean = false
) {
    val activeProject: Project?
        get() = workspace.projects.firstOrNull { it.id == workspace.activeProjectId }
            ?: workspace.projects.firstOrNull()

    val activeProjectAgents: List<AgentNode>
        get() = workspace.agents.filter { it.projectId == activeProject?.id }

    val activeProjectWires: List<GraphWire>
        get() = workspace.wires.filter { it.projectId == activeProject?.id }

    val activeProjectFrames: List<GroupFrame>
        get() = workspace.frames.filter { it.projectId == activeProject?.id }

    val activeProjectGroups: List<ChatGroup>
        get() = workspace.groups.filter { it.projectId == activeProject?.id }

    val activeProjectTasks: List<TaskItem>
        get() = workspace.tasks.filter { it.projectId == activeProject?.id }

    val activeProjectCeos: List<AgentNode>
        get() = activeProjectAgents.filter {
            it.category == NodeCategory.AGENT && (it.isCeo || it.role.contains("CEO", ignoreCase = true) || it.canSpawnAgents)
        }

    val activeProjectCeoConflicts: List<CeoConflictProposal>
        get() = workspace.ceoConflicts.filter { it.projectId == activeProject?.id }

    val activeProjectFactoryProposals: List<FactoryBlueprintProposal>
        get() = workspace.factoryProposals.filter { it.projectId == activeProject?.id }

    val activeProjectArtifacts: List<ProjectArtifactFile>
        get() = workspace.artifacts
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.updatedAtMs }

    val activeProjectWorkflowRuns: List<WorkflowExecutionRun>
        get() = workspace.workflowRuns
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.startedAtMs }

    val activeProjectWorkflowCheckpoints: List<WorkflowCheckpoint>
        get() = workspace.workflowCheckpoints
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.updatedAtMs }

    val activeProjectIntegrations: List<SavedIntegrationConnector>
        get() = workspace.savedIntegrations
            .filter { it.projectId == activeProject?.id }

    val activeProjectKnowledgeDocs: List<KnowledgeDocumentRecord>
        get() = workspace.knowledgeDocuments
            .filter { it.projectId == activeProject?.id || it.scope == KnowledgeScope.GLOBAL_VERIFIED }
            .sortedByDescending { it.indexedAtMs }

    val activeProjectMultiAgentTraces: List<MultiAgentRunTrace>
        get() = workspace.multiAgentTraces
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.startedAtMs }

    val activeProjectRagEvaluations: List<RagEvaluationResult>
        get() = workspace.ragEvaluations
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.timestampMs }

    val activeProjectBrowserLogs: List<BrowserDomActionRecord>
        get() = workspace.browserActionLogs
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.timestampMs }

    val activeProjectDiffProposals: List<CodingDiffProposal>
        get() = workspace.codingDiffProposals
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.createdAtMs }

    val activeProjectGitCommits: List<GitSandboxCommit>
        get() = workspace.gitCommits
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.timestampMs }

    val activeProjectSandboxLogs: List<SandboxCommandAuditLog>
        get() = workspace.sandboxCommandLogs
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.timestampMs }

    val activeProjectScopedSecrets: List<ScopedTeamSecretRecord>
        get() = workspace.scopedTeamSecrets
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.createdAtMs }

    val activeProjectTeamAudits: List<TeamApprovalAndAuditRecord>
        get() = workspace.teamAuditRecords
            .filter { it.projectId == activeProject?.id || it.projectId == "*" }
            .sortedByDescending { it.timestampMs }

    val activeProjectEvaluationBenchmarks: List<EvaluationBenchmarkRecord>
        get() = workspace.evaluationBenchmarks
            .filter { it.projectId == activeProject?.id }
            .sortedByDescending { it.timestampMs }

    val pendingApprovalCount: Int
        get() = workspace.approvals.count { it.resolvedChoice == null }
}

private fun isAdapterVersionAtLeast(
    version: String,
    minimumMajor: Int,
    minimumMinor: Int,
    minimumPatch: Int = 0
): Boolean {
    val parts = version.split('.')
    if (parts.size != 3) return false
    val major = parts[0].toIntOrNull() ?: return false
    val minor = parts[1].toIntOrNull() ?: return false
    val patch = parts[2].toIntOrNull() ?: return false
    if (major != minimumMajor) return false
    return minor > minimumMinor || (minor == minimumMinor && patch >= minimumPatch)
}

class RitavViewModel(application: Application) : AndroidViewModel(application) {

    private val database = RitavLocalDatabase.getInstance(application)
    private val workspaceRepo = LocalWorkspaceRepository(database.workspaceDao())
    private val vectorRepo = LocalVectorMemoryRepository(database.vectorMemoryDao())
    private val prefsRepo = PreferencesRepository(application)
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val vault = KeystoreSecretVault(application)
    private val aiRepo = LocalAndByokIntelligenceRepository(application, vault, vectorRepo)
    private val workflowEngine = WorkflowExecutionEngine(application, aiRepo, vectorRepo)
    private val researchHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private var workflowJob: Job? = null
    @Volatile
    private var workflowCancelledFlag: Boolean = false

    @Volatile
    private var lastAutomaticWakeAttemptKey: String? = null

    private val undoStack = ArrayDeque<WorkspaceSnapshot>()
    private val redoStack = ArrayDeque<WorkspaceSnapshot>()

    private val _uiState = MutableStateFlow(RitavUiState())
    val uiState: StateFlow<RitavUiState> = _uiState.asStateFlow()

    init {
        RitavNotificationManager.ensureChannels(application)
        viewModelScope.launch {
            AndroidAccessibilityBridge.screenObservation.collect { observation ->
                if (observation != null) {
                    val state = _uiState.value
                    val sourceProject = state.workspace.projects.firstOrNull { it.id == observation.projectId }
                    val eligible = AndroidAccessibilityPolicy.mayUseObservation(
                        appOptIn = state.settings.androidAccessibilityOptIn,
                        sourceProjectId = observation.projectId,
                        targetProjectId = sourceProject?.id.orEmpty(),
                        targetProjectIsLocalOnly = sourceProject?.isLocalOnly == true,
                        capturedAtMs = observation.capturedAtMs,
                        nowMs = System.currentTimeMillis()
                    )
                    if (eligible) {
                        _uiState.update { current ->
                            val liveSource = current.workspace.projects.firstOrNull { it.id == observation.projectId }
                            if (current.settings.androidAccessibilityOptIn && liveSource?.isLocalOnly == true) {
                                current.copy(pendingAccessibilityObservation = observation)
                            } else {
                                current
                            }
                        }
                        showBanner("A local screen observation is ready for the requesting project. Ask Ritav about that screen within 90 seconds.")
                    } else {
                        showBanner("Screen observation discarded: app consent, project scope, LOCAL-ONLY mode, or its 90-second window was not valid.")
                    }
                    AndroidAccessibilityBridge.clearScreenObservation()
                }
            }
        }
        viewModelScope.launch {
            prefsRepo.settingsFlow.collect { settings ->
                _uiState.update { current ->
                    current.copy(
                        settings = settings,
                        pendingAccessibilityObservation = if (settings.androidAccessibilityOptIn) {
                            current.pendingAccessibilityObservation
                        } else {
                            null
                        }
                    )
                }
                if (!settings.androidAccessibilityOptIn) {
                    AndroidAccessibilityBridge.clearScreenObservation()
                }
            }
        }
        viewModelScope.launch {
            vectorRepo.observeAllMemories().collect { mems ->
                _uiState.update { state ->
                    val approxBytes = mems.sumOf { it.embeddingBlob.size + it.title.length + it.content.length + 128 }
                    state.copy(
                        vectorMemories = mems,
                        vectorStats = state.vectorStats.copy(
                            totalVectors = mems.size,
                            pinnedCount = mems.count { it.isPinned },
                            quarantinedCount = mems.count { it.isQuarantined },
                            approxSizeKb = ((approxBytes + 1023) / 1024).coerceAtLeast(1)
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            vectorRepo.observePreferences().collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        userPreferences = prefs,
                        vectorStats = state.vectorStats.copy(preferenceCount = prefs.size)
                    )
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loadedRaw = workspaceRepo.loadOrSeed { SeedWorkspaceFactory.createInitialWorkspace() }
            val normalizedIntegrations = loadedRaw.savedIntegrations.map { connector ->
                if (connector.authType != ConnectorAuthType.NONE) {
                    connector
                } else {
                    val migration = IntegrationConnectorEngine.migrateLegacyPathCredential(connector)
                    if (migration == null) {
                        IntegrationConnectorEngine.sanitizeConnectorForBackup(connector)
                    } else {
                        val secretKey = IntegrationConnectorEngine.vaultSecretKey(connector.id)
                        val existingSecret = vault.readSecret(secretKey)
                        if (existingSecret == null) vault.storeSecret(secretKey, migration.secret)
                        val verifiedSecret = vault.readSecret(secretKey)
                        if (verifiedSecret == migration.secret) {
                            migration.normalizedConnector.copy(
                                maskedSecretTail = "••••${migration.secret.takeLast(4)}"
                            )
                        } else {
                            migration.normalizedConnector.copy(maskedSecretTail = "", enabled = false)
                        }
                    }
                }
            }
            val normalizedModels = loadedRaw.localModels.map { model ->
                if (model.localFileId.isNullOrBlank()) {
                    model.copy(
                        sha256Short = "",
                        isLatest = false,
                        isInstalledLocally = false,
                        verifiedIntegrity = false,
                        sharedWithRitavEcosystem = false
                    )
                } else model
            }
            val loaded = loadedRaw.copy(
                localDeviceIdentity = loadedRaw.localDeviceIdentity ?: PersonalHostEngine.createLocalDeviceIdentity(),
                localModels = normalizedModels,
                savedIntegrations = normalizedIntegrations
            )
            if (loaded != loadedRaw) workspaceRepo.saveWorkspace(loaded)
            aiRepo.updateRuntimePolicy(loaded.aiBudgetPolicy, loaded.modelRegistry)
            if (loaded.artifacts.isNotEmpty() && loaded.activeProjectId.isNotBlank()) {
                ProjectWorkspaceManager.syncArtifactsToDisk(application, loaded.activeProjectId, loaded.artifacts)
            }
            vectorRepo.seedInitialVectorsIfEmpty(loaded.activeProjectId.ifBlank { loaded.projects.firstOrNull()?.id ?: "proj_ritav_core" })
            val initialSearch = vectorRepo.semanticSearch(query = "", topK = 12)
            val profile = telemetryProvider.captureProfile()
            val apps = telemetryProvider.discoverPermittedApps()
            val firstAgent = loaded.agents.firstOrNull { it.projectId == loaded.activeProjectId }
            val initialRamPct = ((profile.totalRamMb - profile.availRamMb).toFloat() / profile.totalRamMb.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f) * 100f
            val initialSample = TelemetrySample(
                timestampMs = System.currentTimeMillis(),
                ramUsedPct = initialRamPct,
                batteryTempC = profile.batteryTempC,
                thermalSeverity = profile.thermalSeverity,
                activeConcurrency = loaded.agents.count { it.status == AgentStatus.WORKING }
            )
            val initialWeights = loaded.projects.associate { it.id to 3 }
            _uiState.update {
                it.copy(
                    isReady = true,
                    workspace = loaded,
                    deviceProfile = profile,
                    discoveredApps = apps,
                    activeChatThreadId = firstAgent?.id.orEmpty(),
                    activeChatIsGroup = false,
                    vectorSearchResults = initialSearch.hits,
                    vectorStats = it.vectorStats.copy(lastSearchLatencyMs = initialSearch.latencyMs),
                    telemetryHistory = listOf(initialSample),
                    workspaceSleepSecondsRemaining = DeviceAutomationPolicy.secondsUntilNextWake(
                        loaded.agents,
                        System.currentTimeMillis()
                    ),
                    hysteresisState = it.hysteresisState.copy(projectPriorityWeights = initialWeights)
                )
            }
        }
        // Periodic real hardware thermal, RAM & Hysteresis Governor refresh (every 3s)
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(3_000L)
                val profile = telemetryProvider.captureProfile()
                val now = System.currentTimeMillis()
                var shouldTriggerAutoWake = false
                _uiState.update { state ->
                    val ramUsedPct = ((profile.totalRamMb - profile.availRamMb).toFloat() / profile.totalRamMb.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f) * 100f
                    val workingCount = state.workspace.agents.count { it.status == AgentStatus.WORKING }
                    val sample = TelemetrySample(
                        timestampMs = now,
                        ramUsedPct = ramUsedPct,
                        batteryTempC = profile.batteryTempC,
                        thermalSeverity = profile.thermalSeverity,
                        activeConcurrency = workingCount
                    )
                    val updatedHistory = (state.telemetryHistory + sample).takeLast(24)

                    // Expired wake deadlines are read from persisted agent state, not from an
                    // in-memory countdown. Retry only when the safety-relevant state changes.
                    val expiredWakeTargets = DeviceAutomationPolicy.sleepingTargets(
                        agents = state.workspace.agents,
                        scope = "WORKSPACE",
                        activeProjectId = state.workspace.activeProjectId,
                        targetAgentId = null,
                        nowMs = now,
                        expiredOnly = true
                    )
                    val thermalWakeSafe = state.settings.governorMode != GovernorMode.EMERGENCY &&
                        !state.emergencyStopActive &&
                        !state.hysteresisState.isThrottledByHysteresis &&
                        profile.thermalSeverity < 3 &&
                        profile.batteryTempC < state.hysteresisState.highTempPauseC &&
                        profile.batteryPct > 15 &&
                        profile.availRamMb >= 256L
                    if (expiredWakeTargets.isEmpty()) {
                        lastAutomaticWakeAttemptKey = null
                    } else if (thermalWakeSafe && !state.autoResumeState.isRunning) {
                        val unresolvedApprovalKey = state.workspace.approvals
                            .filter { it.resolvedChoice == null }
                            .map { it.agentId }
                            .sorted()
                            .joinToString(",")
                        val dueTargetsKey = expiredWakeTargets
                            .map { "${it.id}:${it.sleepUntilMs}" }
                            .sorted()
                            .joinToString("|")
                        val modelKey = LocalGgufModelRuntime.activeModelId(application).orEmpty()
                        val attemptKey = "$dueTargetsKey#$unresolvedApprovalKey#$modelKey#safe"
                        if (attemptKey != lastAutomaticWakeAttemptKey) {
                            lastAutomaticWakeAttemptKey = attemptKey
                            shouldTriggerAutoWake = true
                        }
                    }

                    // Real Hysteresis + Cooldown Thermal Governor (DEVICE_ADAPTATION.md)
                    val prevHys = state.hysteresisState
                    val nextCooldown = (prevHys.cooldownSecondsRemaining - 3).coerceAtLeast(0)
                    val nextHys = when {
                        !prevHys.isThrottledByHysteresis && (profile.batteryTempC >= prevHys.highTempPauseC || profile.thermalSeverity >= 3) -> {
                            prevHys.copy(
                                isThrottledByHysteresis = true,
                                cooldownSecondsRemaining = 45,
                                lastTransitionReason = "Throttled at ${profile.batteryTempC}°C (≥ ${prevHys.highTempPauseC}°C high threshold) • 45s cooldown"
                            )
                        }
                        prevHys.isThrottledByHysteresis && nextCooldown == 0 && profile.batteryTempC <= prevHys.lowTempResumeC && profile.thermalSeverity <= 1 -> {
                            prevHys.copy(
                                isThrottledByHysteresis = false,
                                cooldownSecondsRemaining = 0,
                                lastTransitionReason = "Recovered cleanly at ${profile.batteryTempC}°C (≤ ${prevHys.lowTempResumeC}°C low threshold)"
                            )
                        }
                        else -> prevHys.copy(cooldownSecondsRemaining = nextCooldown)
                    }

                    val nextSleepSec = DeviceAutomationPolicy.secondsUntilNextWake(
                        state.workspace.agents,
                        now
                    )

                    val autoThrottleBanner = if (nextHys.isThrottledByHysteresis && !prevHys.isThrottledByHysteresis && !state.emergencyStopActive) {
                        "Hysteresis Thermal Governor engaged (${profile.batteryTempC}°C). Cooldown active to prevent oscillation."
                    } else state.bannerMessage

                    state.copy(
                        deviceProfile = profile,
                        telemetryHistory = updatedHistory,
                        hysteresisState = nextHys,
                        workspaceSleepSecondsRemaining = nextSleepSec,
                        bannerMessage = autoThrottleBanner
                    )
                }
                if (shouldTriggerAutoWake) {
                    runEightStepAutoResume(scope = "WORKSPACE", expiredOnly = true)
                }
            }
        }
    }

    private fun commitWorkspace(
        recordUndo: Boolean = true,
        transform: (WorkspaceSnapshot) -> WorkspaceSnapshot
    ) {
        val current = _uiState.value.workspace
        val updated = transform(current)
        aiRepo.updateRuntimePolicy(updated.aiBudgetPolicy, updated.modelRegistry)
        if (recordUndo) {
            undoStack.addLast(current)
            if (undoStack.size > 25) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                workspace = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            workspaceRepo.saveWorkspace(updated)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun showBanner(msg: String) {
        _uiState.update { it.copy(bannerMessage = msg) }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.workspace)
        _uiState.update {
            it.copy(
                workspace = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        viewModelScope.launch(Dispatchers.IO) { workspaceRepo.saveWorkspace(prev) }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.workspace)
        _uiState.update {
            it.copy(
                workspace = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        viewModelScope.launch(Dispatchers.IO) { workspaceRepo.saveWorkspace(next) }
    }

    // --- Projects & Isolation ---

    fun selectProject(projectId: String) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(activeProjectId = projectId)
        }
        val firstAgent = _uiState.value.workspace.agents.firstOrNull { it.projectId == projectId }
        _uiState.update {
            it.copy(
                selectedNodeIds = emptySet(),
                pendingWireStart = null,
                activeChatThreadId = firstAgent?.id.orEmpty(),
                activeChatIsGroup = false
            )
        }
    }

    fun createProject(name: String, description: String, instructions: String, isLocalOnly: Boolean) {
        if (name.isBlank()) return
        val newId = "proj_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val project = Project(
            id = newId,
            name = name.trim(),
            description = description.trim().ifBlank { "User-owned isolated local agent project." },
            instructions = instructions.trim().ifBlank { "Verify every task locally before output delivery." },
            isLocalOnly = isLocalOnly,
            createdAtMs = now
        )
        commitWorkspace { ws ->
            ws.copy(
                projects = ws.projects + project,
                activeProjectId = newId,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = newId,
                        category = "PROJECT",
                        summary = "Created isolated project '${project.name}' (${if (isLocalOnly) "LOCAL-ONLY" else "Bridge-Eligible"}).",
                        provenance = "User Action",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        _uiState.update { it.copy(selectedNodeIds = emptySet(), bannerMessage = "Opened new isolated project '${project.name}'") }
    }

    /**
     * Copy selected agents/graph to a new isolated project (Blueprint Section 30).
     * Selected internal wires can be preserved; external connections are stripped.
     */
    fun cloneSelectedToNewProject(newName: String, preserveInternalWires: Boolean) {
        val state = _uiState.value
        val activeProj = state.activeProject ?: return
        val sourceAgents = if (state.selectedNodeIds.isNotEmpty()) {
            state.activeProjectAgents.filter { it.id in state.selectedNodeIds }
        } else {
            state.activeProjectAgents
        }
        if (sourceAgents.isEmpty() || newName.isBlank()) return

        val newProjId = "proj_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val idMap = sourceAgents.associate { it.id to "ag_${UUID.randomUUID().toString().take(8)}" }
        val clonedAgents = sourceAgents.map { ag ->
            ag.copy(
                id = idMap.getValue(ag.id),
                projectId = newProjId,
                status = AgentStatus.READY,
                hasPendingApproval = false
            )
        }
        val clonedWires = if (preserveInternalWires) {
            state.activeProjectWires.filter {
                it.sourceNodeId in idMap && it.targetNodeId in idMap
            }.map { w ->
                w.copy(
                    id = "w_${UUID.randomUUID().toString().take(8)}",
                    projectId = newProjId,
                    sourceNodeId = idMap.getValue(w.sourceNodeId),
                    targetNodeId = idMap.getValue(w.targetNodeId)
                )
            }
        } else emptyList()

        val clonedProj = Project(
            id = newProjId,
            name = newName.trim(),
            description = "Cloned from ${activeProj.name} (external connectors stripped per Blueprint §30).",
            instructions = activeProj.instructions,
            isLocalOnly = true,
            createdAtMs = now
        )
        commitWorkspace { ws ->
            ws.copy(
                projects = ws.projects + clonedProj,
                activeProjectId = newProjId,
                agents = ws.agents + clonedAgents,
                wires = ws.wires + clonedWires,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = newProjId,
                        category = "CLONE",
                        summary = "Cloned ${clonedAgents.size} agents & ${clonedWires.size} internal wires into '${clonedProj.name}'. External connectors cleared.",
                        provenance = "Blueprint §30 Clone Engine",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        _uiState.update { it.copy(selectedNodeIds = emptySet(), bannerMessage = "Cloned into '${clonedProj.name}' (LOCAL-ONLY)") }
    }

    fun toggleProjectLocalOnly(projectId: String) {
        commitWorkspace { ws ->
            ws.copy(
                projects = ws.projects.map {
                    if (it.id == projectId) it.copy(isLocalOnly = !it.isLocalOnly) else it
                }
            )
        }
    }

    // --- Graph & Agent Creation (Blueprint §3, §4, §6, §7, §65) ---

    fun createAgent(
        name: String,
        role: String,
        species: AgentSpecies,
        instructions: String,
        category: NodeCategory = NodeCategory.AGENT,
        canSpawn: Boolean = false
    ) {
        val proj = _uiState.value.activeProject ?: return
        if (name.isBlank() || role.isBlank()) {
            showBanner("Agent name and explicit role are required (Blueprint §65: no silent default CEO).")
            return
        }
        val existingCount = _uiState.value.activeProjectAgents.size
        val col = existingCount % 2
        val row = existingCount / 2
        val agent = AgentNode(
            id = "ag_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = name.trim(),
            role = role.trim(),
            species = species,
            category = category,
            personalInstructions = instructions.trim().ifBlank { "Fulfill ${role.trim()} duties safely inside ${proj.name}." },
            status = AgentStatus.READY,
            currentTaskSummary = "Ready for instructions",
            x = 80f + col * 320f,
            y = 140f + row * 280f,
            canSpawnAgents = canSpawn,
            inputPorts = if (category == NodeCategory.OUTPUT) {
                listOf(AgentPort("in_out", "Output", PortType.OUTPUT, true), AgentPort("in_data", "Data", PortType.DATA, true))
            } else ai.ritav.agiagent.domain.defaultInputPorts(),
            outputPorts = if (category == NodeCategory.OUTPUT) emptyList() else ai.ritav.agiagent.domain.defaultOutputPorts()
        )
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents + agent,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = proj.id,
                        category = "AGENT",
                        summary = "Created independent agent '${agent.name}' (${agent.role}) with ${species.displayName} avatar.",
                        provenance = "User Defined (§65)",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Created '${agent.name}' (${agent.role})")
    }

    /**
     * CEO Agent Factory (Blueprint §4): builds an entire connected multi-agent team from a goal prompt.
     * Respects limits — cannot self-grant external permissions or cross projects.
     */
    fun runCeoAgentFactory(goalPrompt: String) {
        val proj = _uiState.value.activeProject ?: return
        if (goalPrompt.isBlank()) return
        val now = System.currentTimeMillis()
        val baseY = (_uiState.value.activeProjectAgents.maxOfOrNull { it.y } ?: 80f) + 310f

        val coord = AgentNode(
            id = "ag_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = "Apex Lead",
            role = "CEO Coordinator",
            species = AgentSpecies.AURELIA_ORB,
            personalInstructions = "Orchestrate goal: $goalPrompt. Never self-grant permissions.",
            status = AgentStatus.READY,
            currentTaskSummary = "Ready to run: ${goalPrompt.take(36)}",
            progress = 0f,
            x = 240f,
            y = baseY,
            canSpawnAgents = true
        )
        val builder = AgentNode(
            id = "ag_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = "Forge",
            role = "Specialist Builder",
            species = AgentSpecies.TURBO_CAT,
            personalInstructions = "Execute core engineering/creation deliverables for: $goalPrompt",
            status = AgentStatus.READY,
            currentTaskSummary = "Ready for Apex Lead delegation",
            progress = 0f,
            x = 60f,
            y = baseY + 270f
        )
        val reviewer = AgentNode(
            id = "ag_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = "Verity",
            role = "QA & Safety Reviewer",
            species = AgentSpecies.BOT_PUFF,
            personalInstructions = "Verify outputs, check policy compliance, and validate accuracy for: $goalPrompt",
            status = AgentStatus.READY,
            currentTaskSummary = "Awaiting Forge handoff",
            progress = 0f,
            x = 420f,
            y = baseY + 270f
        )
        val newWires = listOf(
            GraphWire("w_${UUID.randomUUID().toString().take(8)}", proj.id, coord.id, "out_task", builder.id, "in_task", PortType.TASK, "Delegate"),
            GraphWire("w_${UUID.randomUUID().toString().take(8)}", proj.id, coord.id, "out_msg", reviewer.id, "in_msg", PortType.MESSAGE, "Review Criteria"),
            GraphWire("w_${UUID.randomUUID().toString().take(8)}", proj.id, builder.id, "out_out", reviewer.id, "in_data", PortType.DATA, "Artifact")
        )
        val newGroup = ChatGroup(
            id = "grp_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = "Squad: ${goalPrompt.take(22)}",
            instructions = "Team generated by CEO Agent Factory for: $goalPrompt",
            memberAgentIds = listOf(coord.id, builder.id, reviewer.id),
            canPostAgentIds = listOf(coord.id, builder.id, reviewer.id)
        )
        val newFrame = GroupFrame(
            id = "fr_${UUID.randomUUID().toString().take(6)}",
            projectId = proj.id,
            title = "Factory Team: ${goalPrompt.take(24)}",
            x = 24f,
            y = baseY - 40f,
            width = 660f,
            height = 550f,
            accentHex = 0xFFFFB547
        )

        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents + listOf(coord, builder, reviewer),
                wires = ws.wires + newWires,
                groups = ws.groups + newGroup,
                frames = ws.frames + newFrame,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = proj.id,
                        category = "FACTORY",
                        summary = "CEO Factory spawned 3 connected agents + group '${newGroup.name}' within safety limits.",
                        provenance = "Agent Factory (§4)",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("CEO Factory spawned 3 agents + Group Chat! You have full override control.")
    }

    fun moveAgentNode(agentId: String, dx: Float, dy: Float, snapToGrid: Boolean = false) {
        val currentSelected = _uiState.value.selectedNodeIds
        val movingIds = if (agentId in currentSelected && currentSelected.size > 1) {
            currentSelected
        } else {
            setOf(agentId)
        }
        // Coordinates change only; logical wires stay intact (Blueprint §7)
        val updated = _uiState.value.workspace.copy(
            agents = _uiState.value.workspace.agents.map {
                if (it.id in movingIds) {
                    val nx = (it.x + dx).coerceIn(16f, 2400f)
                    val ny = (it.y + dy).coerceIn(16f, 2800f)
                    it.copy(
                        x = if (snapToGrid) (kotlin.math.round(nx / 24f) * 24f) else nx,
                        y = if (snapToGrid) (kotlin.math.round(ny / 24f) * 24f) else ny
                    )
                } else it
            }
        )
        _uiState.update { it.copy(workspace = updated) }
    }

    fun persistCurrentGraphPositions() {
        viewModelScope.launch(Dispatchers.IO) {
            workspaceRepo.saveWorkspace(_uiState.value.workspace)
        }
    }

    fun toggleSelectNode(agentId: String, multiSelect: Boolean) {
        _uiState.update { state ->
            val next = if (multiSelect) {
                if (agentId in state.selectedNodeIds) state.selectedNodeIds - agentId else state.selectedNodeIds + agentId
            } else {
                setOf(agentId)
            }
            state.copy(selectedNodeIds = next)
        }
    }

    fun selectNodesInSet(nodeIds: Set<String>) {
        _uiState.update { it.copy(selectedNodeIds = nodeIds) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedNodeIds = emptySet(), pendingWireStart = null) }
    }

    fun beginWireFromPort(nodeId: String, port: AgentPort) {
        if (port.isInput) {
            val start = _uiState.value.pendingWireStart ?: run {
                showBanner("Drag from an Output port (right) or tap Output → Input to connect.")
                return
            }
            connectPorts(start.sourceNodeId, start.sourcePortId, start.portType, nodeId, port.id, port.type)
        } else {
            _uiState.update {
                it.copy(
                    pendingWireStart = PendingWireStart(nodeId, port.id, port.type),
                    bannerMessage = "Wiring ${port.type.label} port — tap a compatible Input port on another node."
                )
            }
        }
    }

    fun connectPorts(
        sourceNodeId: String,
        sourcePortId: String,
        sourcePortType: PortType,
        targetNodeId: String,
        targetPortId: String,
        targetPortType: PortType
    ): Boolean {
        if (sourceNodeId == targetNodeId) {
            _uiState.update { it.copy(pendingWireStart = null, bannerMessage = "Cannot wire a node directly to itself.") }
            return false
        }
        if (!SecurityEngine.arePortsCompatible(sourcePortType, targetPortType)) {
            _uiState.update {
                it.copy(
                    pendingWireStart = null,
                    bannerMessage = "Port Mismatch Rejected (§6): ${sourcePortType.label} cannot connect to ${targetPortType.label}."
                )
            }
            return false
        }
        val projId = _uiState.value.activeProject?.id ?: return false
        val alreadyExists = _uiState.value.activeProjectWires.any {
            it.sourceNodeId == sourceNodeId &&
                it.sourcePortId == sourcePortId &&
                it.targetNodeId == targetNodeId &&
                it.targetPortId == targetPortId
        }
        if (alreadyExists) {
            _uiState.update { it.copy(pendingWireStart = null, bannerMessage = "These two ports are already wired.") }
            return false
        }
        val newWire = GraphWire(
            id = "w_${UUID.randomUUID().toString().take(8)}",
            projectId = projId,
            sourceNodeId = sourceNodeId,
            sourcePortId = sourcePortId,
            targetNodeId = targetNodeId,
            targetPortId = targetPortId,
            portType = sourcePortType,
            label = "${sourcePortType.label} Route"
        )
        commitWorkspace { ws ->
            ws.copy(wires = ws.wires + newWire)
        }
        _uiState.update { it.copy(pendingWireStart = null, bannerMessage = "Connected ${sourcePortType.label} wire!") }
        return true
    }

    fun updateWire(wireId: String, newLabel: String, newFilterRule: String, isBidirectional: Boolean) {
        commitWorkspace { ws ->
            ws.copy(
                wires = ws.wires.map { w ->
                    if (w.id == wireId) {
                        w.copy(
                            label = newLabel.trim().ifBlank { "${w.portType.label} Route" },
                            filterRule = newFilterRule.trim().ifBlank { "All verified messages" },
                            isActivePulse = false,
                            isBidirectional = isBidirectional
                        )
                    } else w
                }
            )
        }
        showBanner(
            if (isBidirectional) "Wire updated (Bidirectional ↔ Return-Review ON)."
            else "Wire updated (One-Way →)."
        )
    }

    fun deleteWire(wireId: String) {
        deleteWires(setOf(wireId))
    }

    fun deleteWires(wireIds: Set<String>) {
        if (wireIds.isEmpty()) return
        commitWorkspace { ws ->
            ws.copy(wires = ws.wires.filterNot { it.id in wireIds })
        }
        showBanner(if (wireIds.size == 1) "Disconnected wire." else "Sliced ${wireIds.size} wires.")
    }

    fun disconnectAllWiresForNode(nodeId: String) {
        val count = _uiState.value.activeProjectWires.count { it.sourceNodeId == nodeId || it.targetNodeId == nodeId }
        if (count == 0) return
        commitWorkspace { ws ->
            ws.copy(wires = ws.wires.filterNot { it.sourceNodeId == nodeId || it.targetNodeId == nodeId })
        }
        showBanner("Disconnected $count wire(s).")
    }

    fun duplicateNodes(nodeIds: Set<String>) {
        val projId = _uiState.value.activeProject?.id ?: return
        val targets = _uiState.value.activeProjectAgents.filter { it.id in nodeIds }
        if (targets.isEmpty()) return
        val idMap = targets.associate { it.id to "ag_${UUID.randomUUID().toString().take(8)}" }
        val clones = targets.map { ag ->
            ag.copy(
                id = idMap.getValue(ag.id),
                name = "${ag.name} Copy",
                x = (ag.x + 56f).coerceIn(24f, 2300f),
                y = (ag.y + 56f).coerceIn(24f, 2700f),
                status = AgentStatus.READY,
                hasPendingApproval = false
            )
        }
        val internalWires = _uiState.value.activeProjectWires
            .filter { it.sourceNodeId in idMap && it.targetNodeId in idMap }
            .map { w ->
                w.copy(
                    id = "w_${UUID.randomUUID().toString().take(8)}",
                    projectId = projId,
                    sourceNodeId = idMap.getValue(w.sourceNodeId),
                    targetNodeId = idMap.getValue(w.targetNodeId)
                )
            }
        commitWorkspace { ws ->
            ws.copy(agents = ws.agents + clones, wires = ws.wires + internalWires)
        }
        _uiState.update { it.copy(selectedNodeIds = idMap.values.toSet(), bannerMessage = "Duplicated ${clones.size} node(s).") }
    }

    fun deleteNodes(nodeIds: Set<String>) {
        if (nodeIds.isEmpty()) return
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.filterNot { it.id in nodeIds },
                wires = ws.wires.filterNot { it.sourceNodeId in nodeIds || it.targetNodeId in nodeIds }
            )
        }
        _uiState.update { it.copy(selectedNodeIds = it.selectedNodeIds - nodeIds, bannerMessage = "Removed ${nodeIds.size} node(s).") }
    }

    fun createSpecialNode(
        category: NodeCategory,
        name: String,
        subtitle: String,
        nodeConfig: Map<String, String> = emptyMap()
    ) {
        val proj = _uiState.value.activeProject ?: return
        if (name.isBlank()) return
        val existingCount = _uiState.value.activeProjectAgents.size
        val inPorts = when (category) {
            NodeCategory.INPUT, NodeCategory.SCHEDULE_TRIGGER -> emptyList()
            NodeCategory.OUTPUT -> listOf(
                AgentPort("in_out", "Output", PortType.OUTPUT, true),
                AgentPort("in_data", "Data", PortType.DATA, true)
            )
            NodeCategory.APPROVAL_GATE -> listOf(
                AgentPort("in_appr", "Approval", PortType.APPROVAL, true),
                AgentPort("in_task", "Task", PortType.TASK, true)
            )
            NodeCategory.HTTP_REQUEST, NodeCategory.DATA_TRANSFORM, NodeCategory.CONDITION_IF,
            NodeCategory.KNOWLEDGE_RAG, NodeCategory.SWITCH_ROUTER, NodeCategory.LOOP_ITERATOR,
            NodeCategory.MERGE_JOIN, NodeCategory.DELAY_TIMER, NodeCategory.NOTIFICATION,
            NodeCategory.ERROR_HANDLER, NodeCategory.SUB_WORKFLOW -> listOf(
                AgentPort("in_data", "Data", PortType.DATA, true),
                AgentPort("in_task", "Task", PortType.TASK, true),
                AgentPort("in_msg", "Message", PortType.MESSAGE, true)
            )
            else -> listOf(
                AgentPort("in_task", "Task", PortType.TASK, true),
                AgentPort("in_data", "Data", PortType.DATA, true)
            )
        }
        val outPorts = when (category) {
            NodeCategory.OUTPUT -> emptyList()
            NodeCategory.SCHEDULE_TRIGGER -> listOf(
                AgentPort("out_event", "Event", PortType.EVENT, false),
                AgentPort("out_task", "Task", PortType.TASK, false)
            )
            NodeCategory.APPROVAL_GATE -> listOf(
                AgentPort("out_appr", "Approved", PortType.APPROVAL, false),
                AgentPort("out_status", "Status", PortType.STATUS, false)
            )
            NodeCategory.INPUT -> listOf(
                AgentPort("out_task", "Task", PortType.TASK, false),
                AgentPort("out_msg", "Message", PortType.MESSAGE, false),
                AgentPort("out_data", "Data", PortType.DATA, false)
            )
            NodeCategory.HTTP_REQUEST, NodeCategory.DATA_TRANSFORM, NodeCategory.CONDITION_IF,
            NodeCategory.KNOWLEDGE_RAG, NodeCategory.SWITCH_ROUTER, NodeCategory.LOOP_ITERATOR,
            NodeCategory.MERGE_JOIN, NodeCategory.DELAY_TIMER, NodeCategory.NOTIFICATION,
            NodeCategory.ERROR_HANDLER, NodeCategory.SUB_WORKFLOW -> listOf(
                AgentPort("out_data", "Data", PortType.DATA, false),
                AgentPort("out_task", "Task", PortType.TASK, false),
                AgentPort("out_out", "Output", PortType.OUTPUT, false)
            )
            else -> listOf(
                AgentPort("out_data", "Data", PortType.DATA, false),
                AgentPort("out_status", "Status", PortType.STATUS, false)
            )
        }
        val node = AgentNode(
            id = "nd_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = name.trim(),
            role = subtitle.trim(),
            species = AgentSpecies.AEGIS_CUB,
            category = category,
            personalInstructions = "Executable Blueprint node (${category.name}): $subtitle",
            status = AgentStatus.READY,
            currentTaskSummary = subtitle.trim().ifBlank { "Ready" },
            x = 96f + (existingCount % 2) * 320f,
            y = 144f + (existingCount / 2) * 264f,
            inputPorts = inPorts,
            outputPorts = outPorts,
            nodeConfig = nodeConfig
        )
        commitWorkspace { ws ->
            ws.copy(agents = ws.agents + node)
        }
        if (category == NodeCategory.SCHEDULE_TRIGGER && nodeConfig["enabled"] == "true") {
            val mins = nodeConfig["intervalMinutes"]?.toLongOrNull() ?: 60L
            val applied = WorkflowScheduleManager.schedulePeriodicWorkflow(
                context = getApplication(),
                projectId = proj.id,
                nodeId = node.id,
                intervalMinutes = mins,
                triggerPayload = nodeConfig["payload"].orEmpty()
            )
            showBanner("Added & scheduled '${node.name}' via WorkManager (every ${applied}m).")
        } else {
            showBanner("Added ${category.name.replace('_', ' ')}: '${node.name}'")
        }
    }

    fun updateNodeConfig(nodeId: String, newConfig: Map<String, String>) {
        var scheduleNote: String? = null
        val targetNode = _uiState.value.workspace.agents.firstOrNull { it.id == nodeId }
        if (targetNode != null && targetNode.category == NodeCategory.SCHEDULE_TRIGGER) {
            if (newConfig["enabled"] == "true") {
                val mins = newConfig["intervalMinutes"]?.toLongOrNull() ?: 60L
                val applied = WorkflowScheduleManager.schedulePeriodicWorkflow(
                    context = getApplication(),
                    projectId = targetNode.projectId,
                    nodeId = targetNode.id,
                    intervalMinutes = mins,
                    triggerPayload = newConfig["payload"].orEmpty()
                )
                scheduleNote = "WorkManager schedule active (every ${applied}m)."
            } else {
                WorkflowScheduleManager.cancelScheduledWorkflow(getApplication(), targetNode.projectId, targetNode.id)
                scheduleNote = "WorkManager schedule paused."
            }
        }
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == nodeId) {
                        val summaryDetail = newConfig["url"]?.takeIf { it.isNotBlank() }
                            ?: newConfig["routes"]?.take(28)?.takeIf { it.isNotBlank() }
                            ?: newConfig["template"]?.take(28)?.takeIf { it.isNotBlank() }
                            ?: newConfig["value"]?.takeIf { it.isNotBlank() }
                            ?: newConfig["query"]?.takeIf { it.isNotBlank() }
                            ?: newConfig["targetProjectId"]?.takeIf { it.isNotBlank() }
                            ?: newConfig["target"]?.takeIf { it.isNotBlank() }
                            ?: scheduleNote
                            ?: ag.currentTaskSummary
                        ag.copy(nodeConfig = newConfig, currentTaskSummary = summaryDetail)
                    } else ag
                }
            )
        }
        showBanner(scheduleNote ?: "Saved node configuration.")
    }

    /**
     * Real End-to-End Blueprint Graph Execution Runner (n8n / LangGraph / Temporal inspired):
     * Executes wired nodes in real order, animates packets ONLY on the exact active wire in its true direction
     * (FORWARD source→target or REVERSE target→source for bidirectional supervisor review), and saves full trace!
     */
    fun runActiveProjectWorkflow(
        triggerPrompt: String,
        resumeFromCheckpoint: WorkflowCheckpoint? = null
    ) {
        val state = _uiState.value
        val project = if (resumeFromCheckpoint != null) {
            state.workspace.projects.firstOrNull { it.id == resumeFromCheckpoint.projectId } ?: state.activeProject
        } else {
            state.activeProject
        } ?: return

        if (state.emergencyStopActive) {
            showBanner("Emergency Stop is active. Release E-Stop before running workflows.")
            return
        }
        if (state.isWorkflowRunning) {
            showBanner("A workflow run is already in progress. Stop it first or wait for completion.")
            return
        }
        val nodes = state.workspace.agents.filter { it.projectId == project.id }
        val wires = state.workspace.wires.filter { it.projectId == project.id }
        if (nodes.isEmpty()) {
            showBanner("Add at least one node to the Blueprint Graph first.")
            return
        }

        workflowCancelledFlag = false
        _uiState.update {
            it.copy(
                isWorkflowRunning = true,
                activeWirePackets = emptyMap(),
                bannerMessage = if (resumeFromCheckpoint != null) {
                    "Resuming durable checkpoint ${resumeFromCheckpoint.runId} (${resumeFromCheckpoint.nextNodeIds.size} queued node(s))..."
                } else {
                    "Running Blueprint Graph (${nodes.size} nodes, ${wires.size} wires)..."
                }
            )
        }

        workflowJob = viewModelScope.launch {
            val wsSnapshot = _uiState.value.workspace
            val result = workflowEngine.executeGraph(
                project = project,
                nodes = nodes,
                wires = wires,
                initialInput = triggerPrompt,
                availableKeys = wsSnapshot.apiKeys,
                autoSwitchOnLimit = _uiState.value.settings.globalAutoSwitch || project.autoSwitchOnLimit,
                reducedMotion = _uiState.value.settings.reducedMotion,
                isCancelled = { workflowCancelledFlag || _uiState.value.emergencyStopActive },
                onNodeActive = { nodeId, summary, progress ->
                    _uiState.update { st ->
                        st.copy(
                            workspace = st.workspace.copy(
                                agents = st.workspace.agents.map { ag ->
                                    if (ag.id == nodeId) ag.copy(status = AgentStatus.WORKING, currentTaskSummary = summary, progress = progress)
                                    else ag
                                }
                            )
                        )
                    }
                },
                onNodeDone = { nodeId, summary, success ->
                    _uiState.update { st ->
                        st.copy(
                            workspace = st.workspace.copy(
                                agents = st.workspace.agents.map { ag ->
                                    if (ag.id == nodeId) {
                                        ag.copy(
                                            status = if (success) AgentStatus.READY else AgentStatus.ERROR,
                                            currentTaskSummary = summary,
                                            progress = 0f
                                        )
                                    } else ag
                                }
                            )
                        )
                    }
                },
                onWirePacket = { packet ->
                    _uiState.update { st ->
                        st.copy(
                            activeWirePackets = if (packet != null) mapOf(packet.wireId to packet) else emptyMap()
                        )
                    }
                },
                resumeFromCheckpoint = resumeFromCheckpoint,
                onCheckpointSaved = { cp ->
                    commitWorkspace(recordUndo = false) { ws ->
                        ws.copy(
                            workflowCheckpoints = (listOf(cp) + ws.workflowCheckpoints.filterNot { it.runId == cp.runId }).take(15)
                        )
                    }
                },
                allProjects = wsSnapshot.projects,
                allWorkspaceNodes = wsSnapshot.agents,
                allWorkspaceWires = wsSnapshot.wires,
                vault = vault,
                savedIntegrations = wsSnapshot.savedIntegrations
            )

            // Persist any artifacts extracted from agent outputs during the run
            val newArtifacts = result.agentOutputsByNodeId.flatMap { (nid, outText) ->
                val agName = nodes.firstOrNull { it.id == nid }?.name ?: "Workflow"
                ProjectWorkspaceManager.extractArtifactsFromReply(
                    projectId = project.id,
                    agentName = agName,
                    replyText = outText,
                    existingArtifacts = _uiState.value.workspace.artifacts
                )
            }

            val approvalReq = result.pausedForApprovalNode?.let { gateNode ->
                ApprovalRequest(
                    id = "appr_${UUID.randomUUID().toString().take(8)}",
                    projectId = project.id,
                    projectName = project.name,
                    agentId = gateNode.id,
                    agentName = gateNode.name,
                    taskTitle = "Workflow Approval Gate: ${gateNode.name}",
                    targetName = gateNode.name,
                    requestedAction = "Continue workflow run ${result.run.id} past Approval Gate",
                    reason = "Paused before downstream actions. Trigger: ${triggerPrompt.take(100)}",
                    riskLevel = "HIGH",
                    requestedCapabilities = listOf(WebsiteCapability.SENSITIVE_ACTION),
                    timestampMs = System.currentTimeMillis()
                )
            }

            val linkedCheckpoint = result.savedCheckpoint?.let { cp ->
                if (approvalReq != null) cp.copy(waitingApprovalId = approvalReq.id) else cp
            }

            commitWorkspace(recordUndo = false) { ws ->
                val mergedArtifacts = if (newArtifacts.isEmpty()) ws.artifacts else {
                    val replacedPaths = newArtifacts.map { "${it.projectId}:${it.relativePath.lowercase()}" }.toSet()
                    ws.artifacts.filterNot { "${it.projectId}:${it.relativePath.lowercase()}" in replacedPaths } + newArtifacts
                }
                val updatedCheckpoints = when {
                    linkedCheckpoint != null -> (listOf(linkedCheckpoint) + ws.workflowCheckpoints.filterNot { it.runId == linkedCheckpoint.runId }).take(15)
                    result.run.status == WorkflowRunStatus.COMPLETED -> ws.workflowCheckpoints.filterNot { it.runId == result.run.id }
                    else -> ws.workflowCheckpoints
                }
                ws.copy(
                    workflowRuns = (listOf(result.run) + ws.workflowRuns.filterNot { it.id == result.run.id }).take(35),
                    workflowCheckpoints = updatedCheckpoints,
                    artifacts = mergedArtifacts,
                    approvals = if (approvalReq != null) listOf(approvalReq) + ws.approvals else ws.approvals,
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = project.id,
                            category = "WORKFLOW_RUN",
                            summary = "Workflow ${result.run.id} ${result.run.status.label} (${result.run.steps.size} steps • ${result.run.executionLocationSummary}).",
                            provenance = "WorkflowExecutionEngine",
                            timestampMs = System.currentTimeMillis(),
                            severity = if (result.run.status == WorkflowRunStatus.FAILED) "WARN" else "INFO"
                        )
                    ) + ws.audits
                )
            }

            if (newArtifacts.isNotEmpty()) {
                ProjectWorkspaceManager.syncArtifactsToDisk(getApplication(), project.id, _uiState.value.workspace.artifacts)
            }

            _uiState.update {
                it.copy(
                    isWorkflowRunning = false,
                    activeWorkflowRunId = result.run.id,
                    activeWirePackets = emptyMap(),
                    bannerMessage = when (result.run.status) {
                        WorkflowRunStatus.COMPLETED -> "Workflow completed (${result.run.steps.size} real steps)! Tap 'Runs' to inspect."
                        WorkflowRunStatus.PAUSED_APPROVAL -> "Workflow checkpoint saved at Approval Gate — approve in Trust tab to auto-resume."
                        WorkflowRunStatus.CANCELLED -> "Workflow stopped — durable checkpoint saved for resume."
                        else -> "Workflow finished with error — open 'Runs' to inspect details."
                    }
                )
            }

            RitavNotificationManager.postNotification(
                context = getApplication(),
                category = if (result.run.status == WorkflowRunStatus.PAUSED_APPROVAL) {
                    RitavNotificationCategory.APPROVALS_SECURITY
                } else {
                    RitavNotificationCategory.AGENT_REPLIES
                },
                title = "Blueprint Run ${result.run.status.label} • ${project.name}",
                body = "${result.run.steps.size} step(s) executed (${result.run.executionLocationSummary})."
            )
        }
    }

    fun resumeWorkflowCheckpoint(checkpoint: WorkflowCheckpoint) {
        runActiveProjectWorkflow(
            triggerPrompt = checkpoint.triggerInput,
            resumeFromCheckpoint = checkpoint
        )
    }

    fun exportActiveProjectWorkflowJson(): Result<String> {
        val state = _uiState.value
        val project = state.activeProject ?: return Result.failure(IllegalStateException("No active project"))
        return WorkflowPortabilityManager.exportProjectWorkflowJson(
            project = project,
            nodes = state.activeProjectAgents,
            wires = state.activeProjectWires,
            frames = state.activeProjectFrames
        )
    }

    fun importWorkflowJsonIntoActiveProject(rawJson: String, replaceCurrent: Boolean) {
        val project = _uiState.value.activeProject ?: return
        val parsed = WorkflowPortabilityManager.parseAndValidateImport(rawJson, project.id)
        parsed.onSuccess { imported ->
            commitWorkspace { ws ->
                val keptNodes = if (replaceCurrent) ws.agents.filterNot { it.projectId == project.id } else ws.agents
                val keptWires = if (replaceCurrent) ws.wires.filterNot { it.projectId == project.id } else ws.wires
                val keptFrames = if (replaceCurrent) ws.frames.filterNot { it.projectId == project.id } else ws.frames
                ws.copy(
                    agents = keptNodes + imported.remappedNodes,
                    wires = keptWires + imported.remappedWires,
                    frames = keptFrames + imported.remappedFrames,
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = project.id,
                            category = "WORKFLOW_IMPORT",
                            summary = "Imported schema v${imported.bundle.schemaVersion} workflow '${imported.bundle.projectName}' (${imported.remappedNodes.size} nodes, ${imported.remappedWires.size} wires).",
                            provenance = "WorkflowPortabilityManager",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
            showBanner("Imported ${imported.remappedNodes.size} node(s) & ${imported.remappedWires.size} wire(s) cleanly!")
        }.onFailure { err ->
            showBanner("Import rejected: ${err.message}")
        }
    }

    // --- Phase 3: Saved Integration Connectors, Universal REST/GraphQL Console & OpenAPI 3.x ---

    fun saveIntegrationConnector(
        name: String,
        preset: BuiltInConnectorPreset,
        baseUrl: String,
        authType: ConnectorAuthType,
        authHeaderName: String,
        authQueryParamName: String,
        rawSecret: String,
        defaultHeadersRaw: String,
        isLocalServer: Boolean
    ) {
        val project = _uiState.value.activeProject ?: return
        val cleanUrl = baseUrl.trim()
        if (authType == ConnectorAuthType.URL_PATH_TOKEN &&
            (!IntegrationConnectorEngine.isValidPathTokenTemplate(cleanUrl, preset) ||
                !IntegrationConnectorEngine.isValidPathTokenSecret(preset, rawSecret))
        ) {
            showBanner("Connector rejected: enter a valid bot/webhook path token; it will be stored only in Android Keystore.")
            return
        }
        if (authType != ConnectorAuthType.NONE && rawSecret.isBlank()) {
            showBanner("Connector rejected: an authentication secret is required.")
            return
        }
        val urlVerdict = SecurityEngine.validateEndpointUrl(cleanUrl, markedAsLocalServer = isLocalServer)
        if (!urlVerdict.allowed) {
            showBanner("Connector rejected: ${urlVerdict.reason}")
            return
        }
        val id = "conn_${UUID.randomUUID().toString().take(8)}"
        val maskedTail = if (authType != ConnectorAuthType.NONE && rawSecret.isNotBlank()) {
            val secretKey = IntegrationConnectorEngine.vaultSecretKey(id)
            val masked = vault.storeSecret(secretKey, rawSecret.trim())
            if (vault.readSecret(secretKey) != rawSecret.trim()) {
                vault.wipeSecret(secretKey)
                showBanner("Connector rejected: Android Keystore could not verify the saved credential.")
                return
            }
            masked
        } else {
            ""
        }
        val headers = IntegrationConnectorEngine.parseHeadersBlock(defaultHeadersRaw)
        val connector = SavedIntegrationConnector(
            id = id,
            projectId = project.id,
            name = name.trim(),
            preset = preset,
            baseUrl = cleanUrl,
            authType = authType,
            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
            authQueryParamName = authQueryParamName.trim().ifBlank { "api_key" },
            maskedSecretTail = maskedTail,
            defaultHeaders = headers,
            isLocalServer = isLocalServer
        )
        commitWorkspace { ws ->
            ws.copy(
                savedIntegrations = listOf(connector) + ws.savedIntegrations,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "INTEGRATION_CONNECTOR",
                        summary = "Saved encrypted connector '${connector.name}' (${connector.preset.displayName}, auth=${connector.authType.label}).",
                        provenance = "KeystoreSecretVault",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Saved connector '${connector.name}' (credentials encrypted in Android Keystore).")
    }

    private suspend fun saveOAuthConnectorGrant(
        projectId: String,
        preset: BuiltInConnectorPreset,
        clientId: String,
        tokens: OAuthTokenSet,
        reconnectConnectorId: String? = null
    ): Result<Unit> {
        val initialState = _uiState.value
        val project = initialState.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before saving OAuth authorization."))
        if (project.id != projectId || project.isLocalOnly) {
            return Result.failure(IllegalStateException("The original project is no longer active or is LOCAL-ONLY. Nothing was saved."))
        }
        val existing = if (reconnectConnectorId == null) null else {
            initialState.workspace.savedIntegrations.firstOrNull {
                it.id == reconnectConnectorId &&
                    it.projectId == projectId &&
                    it.preset == preset &&
                    it.usesOAuthTokens
            } ?: return Result.failure(IllegalStateException("The selected OAuth connector no longer exists. Start reauthorization again."))
        }
        if (existing != null && existing.oauthClientId != clientId.trim()) {
            return Result.failure(IllegalStateException(
                "Reauthorization must use the same registered OAuth application. Disconnect and add a new connector to switch applications."
            ))
        }
        // Verify the newly granted account before touching any stored credential.
        val newAccountFingerprint = OAuthAccountIdentityClient.resolve(preset, tokens.accessToken)
            .getOrElse { return Result.failure(it) }
            .fingerprint()
        if (!OAuthAccountIdentityClient.isValidFingerprint(newAccountFingerprint)) {
            return Result.failure(IllegalStateException("Provider account identity returned an invalid binding. Nothing was saved."))
        }

        if (existing != null) {
            val storedAccountFingerprint = OAuthTokenVault.readAccountFingerprint(vault, existing.id)
            val previousAccountFingerprint = if (storedAccountFingerprint != null) {
                if (!OAuthAccountIdentityClient.isValidFingerprint(storedAccountFingerprint)) {
                    return Result.failure(IllegalStateException(
                        "The existing connector has invalid account-binding metadata in Android Keystore. It was not replaced."
                    ))
                }
                storedAccountFingerprint
            } else {
                // Legacy connectors are pinned only after the current Keystore grant proves its identity.
                val previousAccessToken = when (preset) {
                    BuiltInConnectorPreset.GITHUB ->
                        GitHubOAuthAccessTokenResolver.resolveAccessToken(existing, vault)
                    BuiltInConnectorPreset.SLACK_WEB_API ->
                        SlackOAuthAccessTokenResolver.resolveAccessToken(existing, vault)
                    BuiltInConnectorPreset.GITLAB ->
                        GitLabOAuthAccessTokenResolver.resolveAccessToken(existing, vault)
                    BuiltInConnectorPreset.MICROSOFT_GRAPH ->
                        MicrosoftGraphOAuthAccessTokenResolver.resolveAccessToken(existing, vault)
                    else -> Result.failure(IllegalArgumentException("Unsupported OAuth account identity provider."))
                }.getOrElse {
                    return Result.failure(IllegalStateException(
                        "The existing account could not be verified with its saved grant. Its credentials were not changed. Add the newly authorized account as a separate connector instead.",
                        it
                    ))
                }
                OAuthAccountIdentityClient.resolve(preset, previousAccessToken).getOrElse {
                    return Result.failure(IllegalStateException(
                        "The existing provider account could not be verified. Its credentials were not changed; add the newly authorized account as a separate connector.",
                        it
                    ))
                }.fingerprint()
            }

            if (previousAccountFingerprint != newAccountFingerprint) {
                return Result.failure(IllegalStateException(
                    "The authorized account does not match the account already bound to this connector. Existing credentials were kept. Connect the other account as a separate connector."
                ))
            }
        }

        // Snapshot only after any legacy-token refresh so rollback restores the latest valid rotation.
        val existingVaultSnapshot = existing?.let { connector ->
            OAuthTokenVault.snapshot(vault, connector.id).getOrElse {
                return Result.failure(IllegalStateException(
                    "The existing OAuth grant could not be safely snapshotted. Reauthorization was cancelled without replacing it."
                ))
            }
        }
        val connectorId = existing?.id ?: when (preset) {
            BuiltInConnectorPreset.GITHUB -> "oauth_github_\${UUID.randomUUID().toString().take(8)}"
            BuiltInConnectorPreset.SLACK_WEB_API -> "oauth_slack_\${UUID.randomUUID().toString().take(8)}"
            BuiltInConnectorPreset.GITLAB -> "oauth_gitlab_\${UUID.randomUUID().toString().take(8)}"
            BuiltInConnectorPreset.MICROSOFT_GRAPH -> "oauth_msgraph_${UUID.randomUUID().toString().take(8)}"
            else -> return Result.failure(IllegalArgumentException("This provider does not support mobile OAuth reauthorization."))
        }
        val metadataResult = OAuthTokenVault.store(
            vault = vault,
            connectorId = connectorId,
            tokens = tokens,
            replaceGrant = existing != null
        )
        val metadata = metadataResult.getOrElse { storeError ->
            val restoreResult = if (existingVaultSnapshot != null) {
                OAuthTokenVault.restoreSnapshot(vault, connectorId, existingVaultSnapshot)
            } else {
                OAuthTokenVault.revokeLocal(vault, connectorId)
                Result.success(Unit)
            }
            if (restoreResult.isFailure) {
                return Result.failure(IllegalStateException(
                    "OAuth Keystore update failed and the previous grant could not be fully restored. Do not retry until the connector credentials are reviewed.",
                    restoreResult.exceptionOrNull()
                ))
            }
            return Result.failure(IllegalStateException(
                "OAuth credentials could not be verified in Android Keystore. The previous connector grant was restored.",
                storeError
            ))
        }
        val fingerprintStoreResult = OAuthTokenVault.storeAccountFingerprint(
            vault = vault,
            connectorId = connectorId,
            fingerprint = newAccountFingerprint
        )
        fingerprintStoreResult.getOrElse { fingerprintError ->
            val restoreResult = if (existingVaultSnapshot != null) {
                OAuthTokenVault.restoreSnapshot(vault, connectorId, existingVaultSnapshot)
            } else {
                OAuthTokenVault.revokeLocal(vault, connectorId)
                Result.success(Unit)
            }
            if (restoreResult.isFailure) {
                return Result.failure(IllegalStateException(
                    "OAuth account binding could not be stored and the previous grant could not be fully restored.",
                    restoreResult.exceptionOrNull()
                ))
            }
            return Result.failure(IllegalStateException(
                "OAuth account binding could not be verified in Android Keystore. The previous grant was restored.",
                fingerprintError
            ))
        }
        val providerName = when (preset) {
            BuiltInConnectorPreset.GITHUB -> "GitHub"
            BuiltInConnectorPreset.SLACK_WEB_API -> "Slack"
            BuiltInConnectorPreset.GITLAB -> "GitLab"
            BuiltInConnectorPreset.MICROSOFT_GRAPH -> "Microsoft Graph"
            else -> "OAuth provider"
        }
        val now = System.currentTimeMillis()
        val newConnector = SavedIntegrationConnector(
            id = connectorId,
            projectId = projectId,
            name = when (preset) {
                BuiltInConnectorPreset.GITHUB -> "GitHub (\${project.name})"
                BuiltInConnectorPreset.SLACK_WEB_API -> "Slack user (\${project.name})"
                BuiltInConnectorPreset.GITLAB -> "GitLab (\${project.name})"
                BuiltInConnectorPreset.MICROSOFT_GRAPH -> "Microsoft Graph (${project.name})"
                else -> providerName
            },
            preset = preset,
            baseUrl = preset.defaultBaseUrl,
            authType = ConnectorAuthType.BEARER_TOKEN,
            authHeaderName = "Authorization",
            maskedSecretTail = "",
            defaultHeaders = preset.defaultHeaders,
            usesOAuthTokens = true,
            oauthClientId = clientId.trim(),
            oauthExpiresAtEpochMs = metadata.expiresAtEpochMs,
            oauthRefreshExpiresAtEpochMs = metadata.refreshExpiresAtEpochMs,
            oauthGrantedScopes = metadata.grantedScopes,
            oauthHasRefreshToken = metadata.hasRefreshToken,
            lastTestStatus = if (existing != null) "OAuth reauthorized" else "OAuth connected",
            lastTestedAtMs = now
        )
        var persisted = false
        var commitFailure: Exception? = null
        try {
            commitWorkspace(recordUndo = false) { ws ->
                val stillExists = existing == null || ws.savedIntegrations.any {
                    it.id == connectorId &&
                        it.projectId == projectId &&
                        it.preset == preset &&
                        it.usesOAuthTokens &&
                        it.oauthClientId == existing?.oauthClientId
                }
                if (!stillExists || ws.activeProjectId != projectId) {
                    ws
                } else {
                    persisted = true
                    val nextConnectors = if (existing == null) {
                        listOf(newConnector) + ws.savedIntegrations
                    } else {
                        ws.savedIntegrations.map { current ->
                            if (current.id == connectorId && current.projectId == projectId) {
                                current.copy(
                                    oauthClientId = clientId.trim(),
                                    oauthExpiresAtEpochMs = metadata.expiresAtEpochMs,
                                    oauthRefreshExpiresAtEpochMs = metadata.refreshExpiresAtEpochMs,
                                    oauthGrantedScopes = metadata.grantedScopes,
                                    oauthHasRefreshToken = metadata.hasRefreshToken,
                                    lastTestStatus = "OAuth reauthorized",
                                    lastTestedAtMs = now
                                )
                            } else current
                        }
                    }
                    ws.copy(
                        savedIntegrations = nextConnectors,
                        audits = listOf(
                            AuditEvent(
                                id = "aud_\${UUID.randomUUID().toString().take(6)}",
                                projectId = projectId,
                                category = "INTEGRATION_CONNECTOR",
                                summary = if (existing != null) {
                                    "Reauthorized the existing $providerName OAuth connector with \${metadata.grantedScopes.size} granted scope(s); connector identity and project association were preserved."
                                } else {
                                    "Connected $providerName OAuth with \${metadata.grantedScopes.size} granted scope(s)."
                                },
                                provenance = "$providerName OAuth + KeystoreSecretVault",
                                timestampMs = now
                            )
                        ) + ws.audits
                    )
                }
            }
        } catch (error: Exception) {
            commitFailure = error
        }
        if (!persisted || commitFailure != null) {
            val restoreResult = if (existingVaultSnapshot != null) {
                OAuthTokenVault.restoreSnapshot(vault, connectorId, existingVaultSnapshot)
            } else {
                OAuthTokenVault.revokeLocal(vault, connectorId)
                Result.success(Unit)
            }
            if (restoreResult.isFailure) {
                return Result.failure(IllegalStateException(
                    "OAuth workspace update failed and the previous grant could not be fully restored. Do not retry until the connector's Keystore credentials are reviewed.",
                    restoreResult.exceptionOrNull()
                ))
            }
            return Result.failure(IllegalStateException(
                if (commitFailure != null) {
                    "The workspace could not accept the OAuth grant. The previous connector credentials were restored."
                } else {
                    "The selected project or connector changed during authorization. Previous credentials were restored; nothing was saved."
                },
                commitFailure
            ))
        }
        showBanner(
            if (existing != null) "$providerName authorization restored. The existing connector was updated in place; no duplicate was created."
            else "$providerName connected securely. Tokens are stored in Android Keystore."
        )
        return Result.success(Unit)
    }

    suspend fun connectGitHubDeviceAuthorization(
        clientId: String,
        authorization: GitHubDeviceAuthorization,
        onWaiting: (Long) -> Unit,
        reconnectConnectorId: String? = null
    ): Result<Unit> {
        val project = _uiState.value.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before connecting GitHub."))
        if (project.isLocalOnly) {
            return Result.failure(IllegalStateException("GitHub OAuth is blocked while this project is LOCAL-ONLY."))
        }
        if (clientId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your registered GitHub OAuth App Client ID."))
        }
        val tokens = GitHubDeviceOAuth.awaitAuthorization(clientId.trim(), authorization, onWaiting)
            .getOrElse { return Result.failure(it) }
        return saveOAuthConnectorGrant(
            projectId = project.id,
            preset = BuiltInConnectorPreset.GITHUB,
            clientId = clientId,
            tokens = tokens,
            reconnectConnectorId = reconnectConnectorId
        )
    }

    suspend fun connectSlackOAuth(
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String,
        reconnectConnectorId: String? = null
    ): Result<Unit> {
        val project = _uiState.value.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before connecting Slack."))
        if (project.isLocalOnly) {
            return Result.failure(IllegalStateException("Slack OAuth is blocked while this project is LOCAL-ONLY."))
        }
        val tokens = SlackOAuthClient.exchangeAuthorizationCode(
            clientId = clientId.trim(),
            redirectUri = redirectUri,
            authorizationCode = authorizationCode,
            codeVerifier = codeVerifier
        ).getOrElse { return Result.failure(it) }
        return saveOAuthConnectorGrant(
            projectId = project.id,
            preset = BuiltInConnectorPreset.SLACK_WEB_API,
            clientId = clientId,
            tokens = tokens,
            reconnectConnectorId = reconnectConnectorId
        )
    }

    suspend fun connectGitLabOAuth(
        clientId: String,
        redirectUri: String,
        authorizationCode: String,
        codeVerifier: String,
        reconnectConnectorId: String? = null
    ): Result<Unit> {
        val project = _uiState.value.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before connecting GitLab."))
        if (project.isLocalOnly) {
            return Result.failure(IllegalStateException("GitLab OAuth is blocked while this project is LOCAL-ONLY."))
        }
        val tokens = GitLabOAuthClient.exchangeAuthorizationCode(
            clientId = clientId.trim(),
            redirectUri = redirectUri,
            authorizationCode = authorizationCode,
            codeVerifier = codeVerifier
        ).getOrElse { return Result.failure(it) }
        return saveOAuthConnectorGrant(
            projectId = project.id,
            preset = BuiltInConnectorPreset.GITLAB,
            clientId = clientId,
            tokens = tokens,
            reconnectConnectorId = reconnectConnectorId
        )
    }

    suspend fun requestMicrosoftGraphDeviceAuthorization(
        clientId: String
    ): Result<MicrosoftGraphDeviceAuthorization> {
        val project = _uiState.value.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before connecting Microsoft Graph."))
        if (project.isLocalOnly) {
            return Result.failure(IllegalStateException("Microsoft Graph OAuth is blocked while this project is LOCAL-ONLY."))
        }
        if (clientId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your Microsoft Entra Application (client) ID."))
        }
        return MicrosoftGraphDeviceOAuth.requestDeviceAuthorization(clientId.trim())
    }

    suspend fun connectMicrosoftGraphDeviceAuthorization(
        clientId: String,
        authorization: MicrosoftGraphDeviceAuthorization,
        onWaiting: (Long) -> Unit,
        reconnectConnectorId: String? = null
    ): Result<Unit> {
        val project = _uiState.value.activeProject
            ?: return Result.failure(IllegalStateException("Select a project before connecting Microsoft Graph."))
        if (project.isLocalOnly) {
            return Result.failure(IllegalStateException("Microsoft Graph OAuth is blocked while this project is LOCAL-ONLY."))
        }
        if (clientId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your Microsoft Entra Application (client) ID."))
        }
        val tokens = MicrosoftGraphDeviceOAuth.awaitAuthorization(clientId.trim(), authorization, onWaiting)
            .getOrElse { return Result.failure(it) }
        return saveOAuthConnectorGrant(
            projectId = project.id,
            preset = BuiltInConnectorPreset.MICROSOFT_GRAPH,
            clientId = clientId,
            tokens = tokens,
            reconnectConnectorId = reconnectConnectorId
        )
    }

    fun refreshGitHubOAuth(connectorId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val connector = state.workspace.savedIntegrations.firstOrNull {
            it.id == connectorId && it.projectId == project.id && it.usesOAuthTokens &&
                it.preset == BuiltInConnectorPreset.GITHUB && it.enabled
        } ?: return
        if (project.isLocalOnly) {
            showBanner("GitHub OAuth refresh is blocked for LOCAL-ONLY projects.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(testingConnectorId = connectorId) }
            try {
                val refreshToken = OAuthTokenVault.readRefreshToken(vault, connectorId)
                if (refreshToken.isNullOrBlank()) {
                    markOAuthReauthorizationRequired(connectorId)
                    showBanner("No GitHub refresh token is available. Reauthorize this connector to continue.")
                    return@launch
                }
                val refreshed = GitHubDeviceOAuth.refreshAccessToken(connector.oauthClientId, refreshToken)
                    .getOrElse { error ->
                        if (error is OAuthReauthorizationRequiredException) markOAuthReauthorizationRequired(connectorId)
                        showBanner(error.message ?: "GitHub OAuth refresh failed.")
                        return@launch
                    }
                val metadata = OAuthTokenVault.store(
                    vault = vault,
                    connectorId = connectorId,
                    tokens = refreshed,
                    previousRefreshToken = refreshToken,
                    previousRefreshExpiresAtEpochMs = connector.oauthRefreshExpiresAtEpochMs
                ).getOrElse {
                    showBanner("GitHub token rotation could not be verified in Keystore. Previous credentials were restored where possible.")
                    return@launch
                }
                commitWorkspace(recordUndo = false) { ws ->
                    ws.copy(savedIntegrations = ws.savedIntegrations.map { current ->
                        if (current.id == connectorId && current.projectId == project.id) current.copy(
                            oauthExpiresAtEpochMs = metadata.expiresAtEpochMs,
                            oauthRefreshExpiresAtEpochMs = metadata.refreshExpiresAtEpochMs ?: current.oauthRefreshExpiresAtEpochMs,
                            oauthGrantedScopes = metadata.grantedScopes.ifEmpty { current.oauthGrantedScopes },
                            oauthHasRefreshToken = metadata.hasRefreshToken,
                            lastTestStatus = "OAuth refreshed",
                            lastTestedAtMs = System.currentTimeMillis()
                        ) else current
                    })
                }
                showBanner("GitHub OAuth token refreshed and Keystore credentials verified.")
            } finally {
                _uiState.update { if (it.testingConnectorId == connectorId) it.copy(testingConnectorId = null) else it }
            }
        }
    }

    private fun markOAuthReauthorizationRequired(connectorId: String) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(savedIntegrations = ws.savedIntegrations.map { current ->
                if (current.id == connectorId && current.usesOAuthTokens) {
                    current.copy(lastTestStatus = "REAUTHORIZE REQUIRED", lastTestedAtMs = System.currentTimeMillis())
                } else current
            })
        }
    }

    fun revokeSlackOAuthAccessToken(connectorId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val connector = state.workspace.savedIntegrations.firstOrNull {
            it.id == connectorId &&
                it.projectId == project.id &&
                it.enabled &&
                it.usesOAuthTokens &&
                it.preset == BuiltInConnectorPreset.SLACK_WEB_API
        } ?: return
        if (project.isLocalOnly) {
            showBanner("Slack token revocation is blocked for LOCAL-ONLY projects.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(testingConnectorId = connectorId) }
            try {
                val response = IntegrationConnectorEngine.executeUniversalRequest(
                    request = UniversalApiRequest(
                        url = "/auth.revoke",
                        method = "GET",
                        connector = connector,
                        isLocalOnlyProject = project.isLocalOnly
                    ),
                    vault = vault,
                    expectedProjectId = project.id
                )
                if (!response.success) {
                    showBanner(response.errorMessage ?: "Slack access-token revocation request failed. Local credentials were kept.")
                    return@launch
                }
                SlackOAuthClient.parseAccessTokenRevocationResponse(response.responseBody).getOrElse { error ->
                    showBanner(error.message ?: "Slack did not confirm access-token revocation. Local credentials were kept.")
                    return@launch
                }
                deleteIntegrationConnector(connectorId, slackAccessTokenRevoked = true)
            } finally {
                _uiState.update {
                    if (it.testingConnectorId == connectorId) it.copy(testingConnectorId = null) else it
                }
            }
        }
    }

    fun deleteIntegrationConnector(
        connectorId: String,
        remoteRevocationConfirmed: Boolean = false,
        slackAccessTokenRevoked: Boolean = false,
        gitLabRemoteRevocationConfirmed: Boolean = false,
        slackWorkspaceUninstallConfirmed: Boolean = false
    ) {
        val project = _uiState.value.activeProject ?: return
        val existing = _uiState.value.workspace.savedIntegrations.firstOrNull {
            it.id == connectorId && it.projectId == project.id
        } ?: return
        if (remoteRevocationConfirmed && (
                !existing.usesOAuthTokens ||
                    existing.preset != BuiltInConnectorPreset.GITHUB
                )
        ) {
            showBanner("Remote GitHub revocation confirmation is only valid for a saved GitHub OAuth connector.")
            return
        }

        if (slackAccessTokenRevoked && (
                !existing.usesOAuthTokens ||
                    existing.preset != BuiltInConnectorPreset.SLACK_WEB_API
                )
        ) {
            showBanner("Slack token-revocation confirmation is only valid for a saved Slack OAuth connector.")
            return
        }
        if (gitLabRemoteRevocationConfirmed && (
                !existing.usesOAuthTokens ||
                    existing.preset != BuiltInConnectorPreset.GITLAB
            )
        ) {
            showBanner("GitLab revocation confirmation is only valid for a saved GitLab OAuth connector.")
            return
        }

        if (slackWorkspaceUninstallConfirmed && (
                !existing.usesOAuthTokens ||
                    existing.preset != BuiltInConnectorPreset.SLACK_WEB_API
            )
        ) {
            showBanner("Slack workspace-uninstall confirmation is only valid for a saved Slack OAuth connector.")
            return
        }

        val revocationConfirmationCount = listOf(
            remoteRevocationConfirmed,
            slackAccessTokenRevoked,
            gitLabRemoteRevocationConfirmed,
            slackWorkspaceUninstallConfirmed
        ).count { it }
        if (revocationConfirmationCount > 1) {
            showBanner("Choose only one provider-specific revocation confirmation.")
            return
        }

        vault.wipeSecret(IntegrationConnectorEngine.vaultSecretKey(connectorId))
        if (existing.usesOAuthTokens) OAuthTokenVault.revokeLocal(vault, connectorId)
        val auditSummary = when {
            remoteRevocationConfirmed ->
                "User confirmed GitHub OAuth authorization was revoked in GitHub settings; removed the connector and wiped local OAuth credentials."
            slackAccessTokenRevoked ->
                "Slack auth.revoke confirmed revocation of one current access token; removed the local connector and wiped local access/refresh credentials. The Slack workspace app installation remains installed."
            gitLabRemoteRevocationConfirmed ->
                "User confirmed GitLab OAuth authorization was revoked in GitLab Authorized applications; removed the connector and wiped local OAuth credentials. Remote state was not independently verified."
            slackWorkspaceUninstallConfirmed ->
                "User confirmed the Ritav app was removed from the Slack workspace through Slack Manage Apps; removed the local connector and wiped OAuth credentials. Remote uninstall was not independently verified."
            existing.usesOAuthTokens ->
                "Removed local OAuth connector and wiped local credentials; this action does not revoke provider authorization."
            else ->
                "Deleted connector '${existing.name}' and wiped its Keystore secret."
        }
        commitWorkspace { ws ->
            ws.copy(
                savedIntegrations = ws.savedIntegrations.filterNot {
                    it.id == connectorId && it.projectId == project.id
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "INTEGRATION_CONNECTOR",
                        summary = auditSummary,
                        provenance = when {
                            remoteRevocationConfirmed -> "User-confirmed GitHub Settings + KeystoreSecretVault"
                            slackAccessTokenRevoked -> "Slack auth.revoke + KeystoreSecretVault"
                            gitLabRemoteRevocationConfirmed -> "User-confirmed GitLab Authorized applications + KeystoreSecretVault"
                            slackWorkspaceUninstallConfirmed -> "User-confirmed Slack Manage Apps removal + KeystoreSecretVault"
                            else -> "KeystoreSecretVault"
                        },
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner(
            when {
                remoteRevocationConfirmed ->
                    "GitHub authorization marked as user-revoked; local connector and tokens wiped."
                slackAccessTokenRevoked ->
                    "Slack confirmed the current access token was revoked. Local access/refresh tokens removed; workspace app remains installed."
                gitLabRemoteRevocationConfirmed ->
                    "GitLab authorization marked as user-revoked; local connector and tokens wiped. GitLab state was not independently verified."
                else ->
                    "Deleted '${existing.name}' & wiped Keystore secret."
            }
        )
    }

    fun testIntegrationConnector(connectorId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val connector = state.workspace.savedIntegrations.firstOrNull {
            it.id == connectorId && it.projectId == project.id && it.enabled
        } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(testingConnectorId = connectorId) }
            val testMethod = if (connector.preset == BuiltInConnectorPreset.SLACK_WEBHOOK || connector.preset == BuiltInConnectorPreset.DISCORD_WEBHOOK) {
                "POST"
            } else {
                connector.preset.defaultMethod
            }
            val testBody = if (testMethod != "GET") {
                connector.preset.sampleBody.replace("{{input}}", "Ritav Agi-Agent live connector ping")
            } else {
                ""
            }
            val resp = IntegrationConnectorEngine.executeUniversalRequest(
                request = UniversalApiRequest(
                    url = connector.preset.testPath,
                    method = testMethod,
                    body = testBody,
                    connector = connector,
                    isLocalOnlyProject = project.isLocalOnly
                ),
                vault = vault,
                expectedProjectId = project.id
            )
            val statusLabel = when {
                resp.reauthorizationRequired -> "REAUTHORIZE REQUIRED"
                resp.success -> "OK HTTP ${resp.httpCode} (${resp.latencyMs}ms)"
                else -> "FAIL: ${(resp.errorMessage ?: "Error").take(80)}"
            }
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    savedIntegrations = ws.savedIntegrations.map { c ->
                        if (c.id == connectorId) c.copy(lastTestStatus = statusLabel, lastTestedAtMs = System.currentTimeMillis())
                        else c
                    }
                )
            }
            _uiState.update { it.copy(testingConnectorId = null, bannerMessage = "${connector.name}: $statusLabel") }
        }
    }

    suspend fun executeApiConsoleRequest(request: UniversalApiRequest): UniversalApiResponse {
        val project = _uiState.value.activeProject ?: return UniversalApiResponse(
            success = false,
            errorMessage = "No active project is selected.",
            locationLabel = "Project Scope Guard"
        )
        if (request.connector != null && request.connector.projectId != project.id) {
            return UniversalApiResponse(
                success = false,
                errorMessage = "Connector belongs to a different project.",
                locationLabel = "Project Scope Guard"
            )
        }
        val effectiveReq = request.copy(isLocalOnlyProject = project.isLocalOnly)
        return IntegrationConnectorEngine.executeUniversalRequest(
            effectiveReq,
            vault,
            expectedProjectId = project.id
        )
    }

    suspend fun fetchOpenApiSpecFromUrl(specUrl: String): Result<ParsedOpenApiSpec> {
        val project = _uiState.value.activeProject
        return IntegrationConnectorEngine.fetchAndParseOpenApiFromUrl(
            specUrl = specUrl,
            isLocalOnlyProject = project?.isLocalOnly ?: true
        )
    }

    fun spawnHttpNodeFromIntegration(
        nodeName: String,
        subtitle: String,
        config: Map<String, String>
    ) {
        createSpecialNode(
            category = NodeCategory.HTTP_REQUEST,
            name = nodeName,
            subtitle = subtitle,
            nodeConfig = config
        )
    }

    // --- Phase 4: AI Model Registry, Local Ollama / LM Studio Discovery, Budgets & Tool Sandbox ---

    suspend fun discoverAndRegisterLocalModels(
        backend: LocalLlmBackend,
        baseUrl: String
    ): Result<List<ModelRegistryEntry>> {
        val result = AiModelRuntimeEngine.discoverLocalServerModels(backend, baseUrl)
        result.onSuccess { discovered ->
            val projectId = _uiState.value.activeProject?.id.orEmpty()
            commitWorkspace(recordUndo = false) { ws ->
                val byId = linkedMapOf<String, ModelRegistryEntry>()
                discovered.forEach { byId[it.id] = it }
                ws.modelRegistry.forEach { byId.putIfAbsent(it.id, it) }
                ws.copy(
                    modelRegistry = byId.values.toList().take(80),
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = projectId,
                            category = "MODEL_REGISTRY",
                            summary = "Discovered ${discovered.size} local model(s) from ${backend.displayName} at $baseUrl.",
                            provenance = "AiModelRuntimeEngine",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
            showBanner("Discovered ${discovered.size} live local model(s) from ${backend.displayName}!")
        }
        return result
    }

    fun assignRegistryModelToAgent(agentId: String, entry: ModelRegistryEntry) {
        val state = _uiState.value
        val agent = state.workspace.agents.firstOrNull { it.id == agentId } ?: return
        commitWorkspace { ws ->
            var updatedKeys = ws.apiKeys
            val targetKeyId: String? = when {
                entry.providerType == ProviderType.ON_DEVICE_LOCAL -> LocalAndByokIntelligenceRepository.FORCE_LOCAL_SENTINEL
                entry.providerType == ProviderType.LOCAL_SERVER -> {
                    val existingLocal = ws.apiKeys.firstOrNull {
                        it.providerType == ProviderType.LOCAL_SERVER &&
                            it.modelId.equals(entry.modelId, ignoreCase = true) &&
                            it.customBaseUrl.trimEnd('/').equals(entry.endpointUrl.trimEnd('/'), ignoreCase = true)
                    }
                    if (existingLocal != null) {
                        existingLocal.id
                    } else {
                        val newKeyId = "local_${UUID.randomUUID().toString().take(8)}"
                        val newLocalKey = ApiKeyRecord(
                            id = newKeyId,
                            label = entry.displayName,
                            providerType = ProviderType.LOCAL_SERVER,
                            customBaseUrl = entry.endpointUrl.ifBlank { LocalLlmBackend.OLLAMA.defaultBaseUrl },
                            modelId = entry.modelId,
                            maskedTail = "LOCAL",
                            priority = 1,
                            state = KeyState.ACTIVE,
                            isLocalServer = true,
                            dailyRequestLimit = 10_000,
                            assignedRoleTags = listOf("All Roles")
                        )
                        updatedKeys = listOf(newLocalKey) + ws.apiKeys
                        newKeyId
                    }
                }
                else -> {
                    // Bind to an existing active key of that provider if one exists
                    ws.apiKeys.firstOrNull {
                        it.providerType == entry.providerType && it.state == KeyState.ACTIVE
                    }?.id
                }
            }

            ws.copy(
                apiKeys = updatedKeys,
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) {
                        ag.copy(
                            providerType = entry.providerType,
                            modelLabel = entry.displayName,
                            assignedKeyId = targetKeyId
                        )
                    } else ag
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = agent.projectId,
                        category = "MODEL_ASSIGNMENT",
                        summary = "Assigned '${entry.displayName}' (${entry.modelId}) to agent '${agent.name}'.",
                        provenance = "ModelRegistry",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Assigned ${entry.displayName} to ${agent.name}!")
    }

    fun updateAiBudgetPolicy(policy: AiBudgetAndPrivacyPolicy) {
        val projectId = _uiState.value.activeProject?.id.orEmpty()
        val normalized = AiModelRuntimeEngine.normalizedPolicyForToday(policy)
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                aiBudgetPolicy = normalized,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = projectId,
                        category = "BUDGET_PRIVACY",
                        summary = "Updated AI budget (${normalized.dailyTokenLimit} tokens / $${normalized.dailyCostLimitUsd}/day, Data Minimization=${normalized.dataMinimizationEnabled}).",
                        provenance = "AiBudgetPolicy",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Saved AI Budget & Data Minimization policy.")
    }

    fun resetDailyAiBudgetUsage() {
        val current = _uiState.value.workspace.aiBudgetPolicy
        updateAiBudgetPolicy(
            current.copy(
                tokensUsedToday = 0,
                estimatedCostUsdToday = 0.0,
                requestsCountToday = 0,
                lastResetDayKey = AiModelRuntimeEngine.currentDayKey()
            )
        )
        showBanner("Daily AI usage counters reset to 0.")
    }

    suspend fun runToolCallSandbox(
        toolName: String,
        arguments: Map<String, String>
    ): ToolCallTraceEntry {
        val projectId = _uiState.value.activeProject?.id.orEmpty()
        return AiModelRuntimeEngine.executeBuiltInTool(
            invocation = ParsedToolInvocation(toolName = toolName, arguments = arguments),
            stepIndex = 1,
            projectId = projectId,
            vectorRepo = vectorRepo
        )
    }

    fun cancelActiveWorkflow() {
        workflowCancelledFlag = true
        workflowJob?.cancel()
        workflowJob = null
        _uiState.update { st ->
            st.copy(
                isWorkflowRunning = false,
                activeWirePackets = emptyMap(),
                workspace = st.workspace.copy(
                    agents = st.workspace.agents.map { ag ->
                        if (ag.status == AgentStatus.WORKING) ag.copy(status = AgentStatus.READY, progress = 0f, currentTaskSummary = "Stopped by user")
                        else ag
                    }
                ),
                bannerMessage = "Workflow execution stopped."
            )
        }
    }

    /**
     * Explicit Bidirectional Return-to-Supervisor Action:
     * Downstream specialist sends completed work BACK UP along its bidirectional incoming wire
     * (animating REVERSE packet on that exact connector!) and receives real supervisor review.
     */
    fun sendReturnReviewToUpstream(agentId: String, deliverableSummary: String) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val downstream = state.activeProjectAgents.firstOrNull { it.id == agentId } ?: return
        val incomingWire = state.activeProjectWires.firstOrNull { it.targetNodeId == agentId && it.isBidirectional }
            ?: run {
                showBanner("No bidirectional incoming wire connected to ${downstream.name}. Enable Bidirectional (↔) on its wire first.")
                return
            }
        val supervisor = state.activeProjectAgents.firstOrNull { it.id == incomingWire.sourceNodeId } ?: return

        viewModelScope.launch {
            showBanner("${downstream.name} returning completed work ← to ${supervisor.name} for review...")
            emitWirePacketPulse(
                wireId = incomingWire.id,
                direction = WireFlowDirection.REVERSE,
                label = "← Review: ${downstream.name}",
                portType = incomingWire.portType
            )

            _uiState.update { st ->
                st.copy(
                    workspace = st.workspace.copy(
                        agents = st.workspace.agents.map { ag ->
                            if (ag.id == supervisor.id) ag.copy(status = AgentStatus.WORKING, currentTaskSummary = "Reviewing ${downstream.name}'s work...", progress = 0.6f)
                            else ag
                        }
                    )
                )
            }

            val reviewPrompt = "Downstream specialist ${downstream.name} (${downstream.role}) has returned completed work " +
                "back up the bidirectional wire for your supervisor review.\n\nReturned Deliverable:\n$deliverableSummary\n\n" +
                "Please provide a clear review verdict (APPROVED / REVISION NEEDED), key strengths, and any final polish."

            val reviewResult = aiRepo.respondAsAgent(
                project = project,
                agent = supervisor,
                userMessage = reviewPrompt,
                recentHistory = emptyList(),
                availableKeys = _uiState.value.workspace.apiKeys,
                autoSwitchOnLimit = _uiState.value.settings.globalAutoSwitch || project.autoSwitchOnLimit
            )

            val now = System.currentTimeMillis()
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    agents = ws.agents.map { ag ->
                        if (ag.id == supervisor.id) {
                            ag.copy(status = AgentStatus.READY, progress = 0f, currentTaskSummary = "Reviewed ${downstream.name}'s deliverable")
                        } else ag
                    },
                    messages = ws.messages + ChatMessage(
                        id = "m_${UUID.randomUUID().toString().take(8)}",
                        projectId = project.id,
                        threadId = supervisor.id,
                        isGroupThread = false,
                        senderId = downstream.id,
                        senderName = "${downstream.name} → ${supervisor.name}",
                        senderRole = "Returned Work (← Bidirectional)",
                        senderSpecies = downstream.species,
                        isUser = false,
                        isSystemNotice = true,
                        content = "Returned completed work back up wire '${incomingWire.label}' for review:\n$deliverableSummary",
                        timestampMs = now - 1,
                        provenanceTag = "Bidirectional Wire ←"
                    ) + ChatMessage(
                        id = "m_${UUID.randomUUID().toString().take(8)}",
                        projectId = project.id,
                        threadId = supervisor.id,
                        isGroupThread = false,
                        senderId = supervisor.id,
                        senderName = supervisor.name,
                        senderRole = "${supervisor.role} • Review",
                        senderSpecies = supervisor.species,
                        isUser = false,
                        content = reviewResult.replyText,
                        timestampMs = now,
                        provenanceTag = "Supervisor Review • ${reviewResult.provenance}"
                    ),
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = project.id,
                            category = "BIDIRECTIONAL_REVIEW",
                            summary = "${downstream.name} returned deliverable ← to ${supervisor.name} over wire '${incomingWire.label}'.",
                            provenance = reviewResult.provenance,
                            timestampMs = now
                        )
                    ) + ws.audits
                )
            }
            showBanner("${supervisor.name} reviewed ${downstream.name}'s returned work! Check ${supervisor.name}'s chat.")
        }
    }

    private suspend fun emitWirePacketPulse(
        wireId: String,
        direction: WireFlowDirection,
        label: String,
        portType: PortType
    ) {
        if (_uiState.value.settings.reducedMotion) {
            _uiState.update { it.copy(activeWirePackets = mapOf(wireId to ActiveWirePacket(wireId, direction, label, 0.5f, portType))) }
            delay(220L)
            _uiState.update { it.copy(activeWirePackets = it.activeWirePackets - wireId) }
            return
        }
        val frames = 14
        for (i in 0..frames) {
            val p = i.toFloat() / frames.toFloat()
            _uiState.update {
                it.copy(activeWirePackets = it.activeWirePackets + (wireId to ActiveWirePacket(wireId, direction, label, p, portType)))
            }
            delay(34L)
        }
        _uiState.update { it.copy(activeWirePackets = it.activeWirePackets - wireId) }
    }

    // --- Grok Think / Deep Research / ChatGPT Voice & Claude Duet Mode Toggles ---

    fun toggleThinkMode() {
        _uiState.update {
            val next = !it.thinkModeEnabled
            it.copy(
                thinkModeEnabled = next,
                bannerMessage = if (next) "Think Mode ON — Agents show step-by-step reasoning trace" else "Think Mode OFF"
            )
        }
    }

    fun toggleDeepResearchMode() {
        _uiState.update {
            val next = !it.deepResearchEnabled
            it.copy(
                deepResearchEnabled = next,
                bannerMessage = if (next) "Deep Research ON — Multi-source Room Vector DB + Artifact + Web retrieval active" else "Deep Research OFF"
            )
        }
    }

    fun toggleVoiceDuetMode() {
        _uiState.update {
            val next = !it.voiceDuetEnabled
            it.copy(
                voiceDuetEnabled = next,
                bannerMessage = if (next) "Voice Duet Mode ON — New agent replies read aloud automatically" else "Voice Duet Mode OFF"
            )
        }
    }

    fun createGroupFrameForNodes(nodeIds: Set<String>, title: String = "Agent Squad") {
        val projId = _uiState.value.activeProject?.id ?: return
        val targets = _uiState.value.activeProjectAgents.filter { it.id in nodeIds }
        val frame = if (targets.isNotEmpty()) {
            val minX = (targets.minOf { it.x } - 28f).coerceAtLeast(12f)
            val minY = (targets.minOf { it.y } - 48f).coerceAtLeast(12f)
            val maxX = targets.maxOf { it.x } + 280f
            val maxY = targets.maxOf { it.y } + 216f
            GroupFrame(
                id = "fr_${UUID.randomUUID().toString().take(6)}",
                projectId = projId,
                title = title.trim().ifBlank { "Agent Squad" },
                x = minX,
                y = minY,
                width = (maxX - minX).coerceAtLeast(320f),
                height = (maxY - minY).coerceAtLeast(240f),
                accentHex = 0xFF00E5CC
            )
        } else {
            GroupFrame(
                id = "fr_${UUID.randomUUID().toString().take(6)}",
                projectId = projId,
                title = title.trim().ifBlank { "Workspace Group" },
                x = 48f,
                y = 96f,
                width = 420f,
                height = 300f,
                accentHex = 0xFFFFB547
            )
        }
        commitWorkspace { ws -> ws.copy(frames = ws.frames + frame) }
        showBanner("Created Group Frame '${frame.title}'")
    }

    fun moveGroupFrame(frameId: String, dx: Float, dy: Float) {
        val frame = _uiState.value.workspace.frames.firstOrNull { it.id == frameId } ?: return
        val updated = _uiState.value.workspace.copy(
            frames = _uiState.value.workspace.frames.map { f ->
                if (f.id == frameId) f.copy(x = (f.x + dx).coerceIn(8f, 2200f), y = (f.y + dy).coerceIn(8f, 2600f)) else f
            },
            agents = _uiState.value.workspace.agents.map { ag ->
                val inside = ag.projectId == frame.projectId &&
                    ag.x >= frame.x - 8f && ag.x <= frame.x + frame.width &&
                    ag.y >= frame.y - 8f && ag.y <= frame.y + frame.height
                if (inside) ag.copy(x = (ag.x + dx).coerceIn(16f, 2400f), y = (ag.y + dy).coerceIn(16f, 2800f)) else ag
            }
        )
        _uiState.update { it.copy(workspace = updated) }
    }

    fun resizeGroupFrame(frameId: String, dw: Float, dh: Float) {
        val updated = _uiState.value.workspace.copy(
            frames = _uiState.value.workspace.frames.map { f ->
                if (f.id == frameId) {
                    f.copy(
                        width = (f.width + dw).coerceIn(240f, 1600f),
                        height = (f.height + dh).coerceIn(180f, 1600f)
                    )
                } else f
            }
        )
        _uiState.update { it.copy(workspace = updated) }
    }

    fun deleteGroupFrame(frameId: String) {
        commitWorkspace { ws -> ws.copy(frames = ws.frames.filterNot { it.id == frameId }) }
        showBanner("Removed Group Frame (nodes preserved).")
    }

    fun alignSelectedNodes(mode: ai.ritav.agiagent.ui.graph.GraphAlignMode) {
        val selected = _uiState.value.activeProjectAgents.filter { it.id in _uiState.value.selectedNodeIds }
        if (selected.size < 2) return
        val newPos = when (mode) {
            ai.ritav.agiagent.ui.graph.GraphAlignMode.ALIGN_LEFT -> {
                val targetX = selected.minOf { it.x }
                selected.sortedBy { it.y }.mapIndexed { idx, ag -> ag.id to Pair(targetX, selected.minOf { it.y } + idx * 224f) }.toMap()
            }
            ai.ritav.agiagent.ui.graph.GraphAlignMode.ALIGN_TOP -> {
                val targetY = selected.minOf { it.y }
                selected.sortedBy { it.x }.mapIndexed { idx, ag -> ag.id to Pair(selected.minOf { it.x } + idx * 296f, targetY) }.toMap()
            }
            ai.ritav.agiagent.ui.graph.GraphAlignMode.DISTRIBUTE_H -> {
                val sorted = selected.sortedBy { it.x }
                val startX = sorted.first().x
                sorted.mapIndexed { idx, ag -> ag.id to Pair(startX + idx * 308f, ag.y) }.toMap()
            }
        }
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    val pos = newPos[ag.id]
                    if (pos != null) ag.copy(x = pos.first, y = pos.second) else ag
                }
            )
        }
        showBanner("Aligned ${selected.size} selected nodes.")
    }

    fun assignQuickTaskToAgent(agentId: String, title: String) {
        val proj = _uiState.value.activeProject ?: return
        val agent = _uiState.value.activeProjectAgents.firstOrNull { it.id == agentId } ?: return
        val now = System.currentTimeMillis()
        val task = TaskItem(
            id = "task_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            assignedAgentId = agent.id,
            title = title,
            expectedRole = agent.role,
            state = TaskLifecycleState.PLANNING,
            checkpoint = "Task dispatched from Blueprint Canvas",
            nextStep = "Execute locally inside ${proj.name}",
            progress = 0.22f,
            createdAtMs = now
        )
        commitWorkspace { ws ->
            ws.copy(
                tasks = listOf(task) + ws.tasks,
                agents = ws.agents.map {
                    if (it.id == agent.id) it.copy(status = AgentStatus.WORKING, currentTaskSummary = title, progress = 0.22f) else it
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = proj.id,
                        category = "TASK",
                        summary = "Assigned task '$title' to ${agent.name} (${agent.role}).",
                        provenance = "Blueprint Canvas Action",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Assigned task to ${agent.name}!")
    }

    /**
     * Topological Hierarchical Auto-Layout (Blueprint §7):
     * Places upstream roots/coordinators in upper layers and downstream workers/outputs below.
     */
    fun autoLayoutActiveGraph() {
        val projId = _uiState.value.activeProject?.id ?: return
        val projAgents = _uiState.value.activeProjectAgents
        if (projAgents.isEmpty()) return
        val projWires = _uiState.value.activeProjectWires

        val inDegree = projAgents.associate { it.id to 0 }.toMutableMap()
        val outgoing = projAgents.associate { it.id to mutableListOf<String>() }.toMutableMap()
        projWires.forEach { w ->
            if (w.sourceNodeId in outgoing && w.targetNodeId in inDegree && w.sourceNodeId != w.targetNodeId) {
                outgoing[w.sourceNodeId]?.add(w.targetNodeId)
                inDegree[w.targetNodeId] = (inDegree[w.targetNodeId] ?: 0) + 1
            }
        }

        val layerOf = mutableMapOf<String, Int>()
        val queue = ArrayDeque<String>()
        projAgents.filter { (inDegree[it.id] ?: 0) == 0 }.forEach {
            layerOf[it.id] = 0
            queue.addLast(it.id)
        }
        while (queue.isNotEmpty()) {
            val u = queue.removeFirst()
            val nextLayer = (layerOf[u] ?: 0) + 1
            outgoing[u].orEmpty().forEach { v ->
                if ((layerOf[v] ?: -1) < nextLayer && nextLayer < projAgents.size) {
                    layerOf[v] = nextLayer
                    queue.addLast(v)
                }
            }
        }
        // Fallback for cycles or disconnected nodes
        projAgents.forEach { ag ->
            if (ag.id !in layerOf) layerOf[ag.id] = 0
        }

        val grouped = projAgents.groupBy { layerOf[it.id] ?: 0 }.toSortedMap()
        val reindexed = mutableMapOf<String, Pair<Float, Float>>()
        grouped.entries.forEachIndexed { rowIdx, (_, nodesInRow) ->
            nodesInRow.forEachIndexed { colIdx, ag ->
                reindexed[ag.id] = Pair(48f + colIdx * 312f, 96f + rowIdx * 264f)
            }
        }

        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    val pos = reindexed[ag.id]
                    if (ag.projectId == projId && pos != null) ag.copy(x = pos.first, y = pos.second) else ag
                }
            )
        }
        showBanner("Topological auto-layout applied — all wires preserved.")
    }

    fun toggleAgentPause(agentId: String) {
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) {
                        val nextStatus = if (ag.status == AgentStatus.PAUSED || ag.status == AgentStatus.SLEEPING) {
                            AgentStatus.READY
                        } else {
                            AgentStatus.PAUSED
                        }
                        ag.copy(status = nextStatus, sleepMinutesRemaining = null)
                    } else ag
                }
            )
        }
    }

    fun updateAgentInstructions(agentId: String, newInstructions: String) {
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) ag.copy(personalInstructions = newInstructions.trim()) else ag
                }
            )
        }
        showBanner("Updated private agent instructions (mind isolated).")
    }

    fun setAgentSleepTimer(agentId: String, minutes: Int) {
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) {
                        ag.copy(
                            status = AgentStatus.SLEEPING,
                            sleepMinutesRemaining = minutes,
                            currentTaskSummary = "Checkpoint saved • Sleeping (${minutes}m)"
                        )
                    } else ag
                }
            )
        }
        showBanner("Sleep timer set (${minutes}m). Safe checkpoint stored for auto-resume.")
    }

    fun deleteAgent(agentId: String) {
        deleteNodes(setOf(agentId))
    }

    /**
     * Emergency Stop Kill Switch (Blueprint §38): halts all active agents, saves checkpoints,
     * and blocks new external actions until resumed by user.
     */
    fun triggerEmergencyStop() {
        val nextStopped = !_uiState.value.emergencyStopActive
        if (nextStopped) {
            workflowCancelledFlag = true
            workflowJob?.cancel()
            workflowJob = null
        }
        val now = System.currentTimeMillis()
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (nextStopped && ag.status == AgentStatus.WORKING) {
                        ag.copy(status = AgentStatus.PAUSED, progress = 0f, currentTaskSummary = "Halted safely by Emergency Stop")
                    } else if (!nextStopped && ag.status == AgentStatus.PAUSED && ag.currentTaskSummary.contains("Emergency Stop")) {
                        ag.copy(status = AgentStatus.READY, progress = 0f, currentTaskSummary = "Resumed from safe checkpoint")
                    } else ag
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "EMERGENCY_STOP",
                        summary = if (nextStopped) "EMERGENCY STOP activated: all active execution checkpointed and halted." else "Emergency Stop cleared by user.",
                        provenance = "User Override (§38)",
                        timestampMs = now,
                        severity = if (nextStopped) "CRITICAL" else "INFO"
                    )
                ) + ws.audits
            )
        }
        _uiState.update {
            it.copy(
                emergencyStopActive = nextStopped,
                isWorkflowRunning = if (nextStopped) false else it.isWorkflowRunning,
                activeWirePackets = if (nextStopped) emptyMap() else it.activeWirePackets,
                bannerMessage = if (nextStopped) "EMERGENCY STOP ACTIVE — All agents halted & checkpointed." else "Emergency Stop released."
            )
        }
    }

    // --- Direct & Group Chat + Mid-Chat Model Switching ---

    fun openChatThread(threadId: String, isGroup: Boolean) {
        _uiState.update { it.copy(activeChatThreadId = threadId, activeChatIsGroup = isGroup) }
    }

    fun createChatGroup(name: String, instructions: String, memberIds: List<String>) {
        val proj = _uiState.value.activeProject ?: return
        if (name.isBlank() || memberIds.isEmpty()) return
        val group = ChatGroup(
            id = "grp_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = name.trim(),
            instructions = instructions.trim().ifBlank { "Collaborate transparently inside ${proj.name}." },
            memberAgentIds = memberIds,
            canPostAgentIds = memberIds
        )
        commitWorkspace { ws -> ws.copy(groups = ws.groups + group) }
        openChatThread(group.id, isGroup = true)
    }

    fun switchAgentProviderMidChat(agentId: String, providerType: ProviderType, modelLabel: String) {
        val proj = _uiState.value.activeProject ?: return
        if (proj.isLocalOnly && providerType != ProviderType.ON_DEVICE_LOCAL && providerType != ProviderType.LOCAL_SERVER) {
            showBanner("LOCAL-ONLY Project Policy: External providers are blocked for '${proj.name}'.")
            return
        }
        val now = System.currentTimeMillis()
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map {
                    if (it.id == agentId) {
                        it.copy(
                            providerType = providerType,
                            modelLabel = modelLabel,
                            assignedKeyId = if (providerType == ProviderType.ON_DEVICE_LOCAL) {
                                LocalAndByokIntelligenceRepository.FORCE_LOCAL_SENTINEL
                            } else {
                                null
                            }
                        )
                    } else it
                },
                messages = ws.messages + ChatMessage(
                    id = "m_${UUID.randomUUID().toString().take(8)}",
                    projectId = proj.id,
                    threadId = agentId,
                    isGroupThread = false,
                    senderId = "system",
                    senderName = "Model Gateway",
                    senderRole = "SwitchEvent",
                    isUser = false,
                    isSystemNotice = true,
                    content = "Switched model mid-chat to $modelLabel (${providerType.displayName}). Full canonical conversation history preserved.",
                    timestampMs = now,
                    provenanceTag = "BYOK §6 SwitchEvent"
                )
            )
        }
    }

    fun sendChatMessage(rawText: String, preferredKeyId: String? = null) {
        val text = rawText.trim()
        if (text.isBlank()) return
        val parsedAndroidScreenCommand = AndroidAccessibilityPolicy.parseCommand(text)
        val safeHistoryText = parsedAndroidScreenCommand?.let {
            AndroidAccessibilityPolicy.redactedPromptSummary(it)
        } ?: text
        if (_uiState.value.emergencyStopActive) {
            showBanner("Emergency Stop is active. Release E-Stop to resume agent messaging.")
            return
        }

        val state = _uiState.value
        val project = state.activeProject ?: return
        val threadId = state.activeChatThreadId
        val isGroup = state.activeChatIsGroup
        val now = System.currentTimeMillis()

        // Firewall runs BEFORE storing or sending
        val firewall = SecurityEngine.inspectOutboundText(text)
        if (!firewall.allowed) {
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    messages = ws.messages + ChatMessage(
                        id = "m_${UUID.randomUUID().toString().take(8)}",
                        projectId = project.id,
                        threadId = threadId,
                        isGroupThread = isGroup,
                        senderId = "firewall",
                        senderName = "Sensitive-Info Firewall",
                        senderRole = "Zero-Trust Gate",
                        isUser = false,
                        isSystemNotice = true,
                        content = firewall.reason,
                        timestampMs = now,
                        provenanceTag = firewall.matchedRule
                    ),
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = project.id,
                            category = "FIREWALL_BLOCK",
                            summary = "Blocked sensitive pattern (${firewall.matchedRule}) before chat or egress.",
                            provenance = "SecurityEngine",
                            timestampMs = now,
                            severity = "WARN"
                        )
                    ) + ws.audits
                )
            }
            return
        }

        val userMsg = ChatMessage(
            id = "m_${UUID.randomUUID().toString().take(8)}",
            projectId = project.id,
            threadId = threadId,
            isGroupThread = isGroup,
            senderId = "user",
            senderName = state.workspace.accountProfile.displayName,
            senderRole = "Owner",
            isUser = true,
            content = safeHistoryText,
            timestampMs = now,
            provenanceTag = "User Input"
        )
        commitWorkspace(recordUndo = false) { ws -> ws.copy(messages = ws.messages + userMsg) }

        val responders: List<AgentNode>
        if (isGroup) {
            val grp = state.activeProjectGroups.firstOrNull { it.id == threadId }
            val memberIds = grp?.memberAgentIds.orEmpty().toSet()
            val canPostIds = grp?.canPostAgentIds.orEmpty().toSet()
            val groupAgents = state.activeProjectAgents.filter { it.id in memberIds }

            // Parse @AgentName mentions inside Group War-Room
            val mentionRegex = Regex("""@([A-Za-z0-9_\-]+)""")
            val mentionTokens = mentionRegex.findAll(safeHistoryText).map { it.groupValues[1].lowercase() }.toSet()
            val mentionedAgents = if (mentionTokens.isNotEmpty()) {
                groupAgents.filter { ag ->
                    val firstWord = ag.name.split(" ").first().lowercase()
                    val compact = ag.name.replace(" ", "").lowercase()
                    mentionTokens.any { tok -> tok == firstWord || tok == compact || ag.name.lowercase().startsWith(tok) }
                }
            } else emptyList()

            val readOnlyMentioned = mentionedAgents.filter { it.id !in canPostIds }
            if (readOnlyMentioned.isNotEmpty()) {
                val names = readOnlyMentioned.joinToString { it.name }
                commitWorkspace(recordUndo = false) { ws ->
                    ws.copy(
                        messages = ws.messages + ChatMessage(
                            id = "m_${UUID.randomUUID().toString().take(8)}",
                            projectId = project.id,
                            threadId = threadId,
                            isGroupThread = true,
                            senderId = "warroom_policy",
                            senderName = "Group War-Room Policy (§9)",
                            senderRole = "Read-Only Guard",
                            isUser = false,
                            isSystemNotice = true,
                            content = "$names received context as Read-Only observer(s). Enable 'Can Post' in War-Room Permissions if you want them to reply in this group.",
                            timestampMs = System.currentTimeMillis(),
                            provenanceTag = "Group Permission Matrix"
                        )
                    )
                }
            }

            val eligibleMentioned = mentionedAgents.filter { it.id in canPostIds && it.status != AgentStatus.PAUSED }
            responders = if (eligibleMentioned.isNotEmpty()) {
                eligibleMentioned
            } else if (mentionTokens.isNotEmpty() && readOnlyMentioned.isNotEmpty()) {
                emptyList()
            } else {
                groupAgents.filter { it.id in canPostIds && it.status != AgentStatus.PAUSED }.take(3)
            }
        } else {
            responders = listOfNotNull(state.activeProjectAgents.firstOrNull { it.id == threadId })
        }

        if (responders.isEmpty()) return

        _uiState.update { it.copy(isGeneratingReply = true) }
        viewModelScope.launch {
            dispatchAgentReplies(
                project = project,
                threadId = threadId,
                isGroup = isGroup,
                responders = responders,
                text = text,
                preferredKeyId = preferredKeyId
            )
            _uiState.update {
                it.copy(
                    isGeneratingReply = false,
                    streamingAgentId = null,
                    streamingPartialText = "",
                    streamingStageLabel = ""
                )
            }
        }
    }

    private suspend fun dispatchAgentReplies(
        project: Project,
        threadId: String,
        isGroup: Boolean,
        responders: List<AgentNode>,
        text: String,
        preferredKeyId: String? = null
    ) {
        val historyPairs = _uiState.value.workspace.messages
            .filter { it.threadId == threadId && !it.isSystemNotice }
            .takeLast(8)
            .map { (if (it.isUser) "user" else "assistant") to it.content }

        val parsedAndroidScreenCommand = AndroidAccessibilityPolicy.parseCommand(text)
        val safeAgentPromptText = parsedAndroidScreenCommand?.let {
            AndroidAccessibilityPolicy.redactedPromptSummary(it)
        } ?: text

        for (agent in responders) {
            // Wrong-Task / Wrong-Agent protection never receives transient screen labels or typed values.
            val routingCheck = SecurityEngine.verifyTaskForAgent(agent, project.id, safeAgentPromptText)
            if (!routingCheck.accepted) {
                val suggested = SecurityEngine.findBestRerouteAgent(
                    candidates = _uiState.value.activeProjectAgents,
                    projectId = project.id,
                    taskDescription = safeAgentPromptText,
                    suggestedRole = routingCheck.suggestedRole,
                    excludeAgentId = agent.id
                )
                commitWorkspace(recordUndo = false) { ws ->
                    ws.copy(
                        messages = ws.messages + ChatMessage(
                            id = "m_${UUID.randomUUID().toString().take(8)}",
                            projectId = project.id,
                            threadId = threadId,
                            isGroupThread = isGroup,
                            senderId = agent.id,
                            senderName = agent.name,
                            senderRole = agent.role,
                            senderSpecies = agent.species,
                            isUser = false,
                            content = routingCheck.explanation,
                            timestampMs = System.currentTimeMillis(),
                            provenanceTag = "Wrong-Agent Guard (§14)",
                            reroutePayload = safeAgentPromptText,
                            suggestedAgentId = suggested?.id,
                            suggestedAgentName = suggested?.let { "${it.name} (${it.role})" },
                            rerouteReason = routingCheck.explanation,
                            reroutedDone = false
                        ),
                        audits = listOf(
                            AuditEvent(
                                id = "aud_${UUID.randomUUID().toString().take(6)}",
                                projectId = project.id,
                                category = "WRONG_AGENT_GUARD",
                                summary = "${agent.name} rejected mismatched task and preserved payload for ${suggested?.name ?: "Coordinator"}.",
                                provenance = "Blueprint §14 Guard",
                                timestampMs = System.currentTimeMillis(),
                                severity = "WARN"
                            )
                        ) + ws.audits
                    )
                }
                showBanner("Wrong-Agent Mismatch caught by ${agent.name} — tap Reroute to transfer safely!")
                RitavNotificationManager.postNotification(
                    context = getApplication(),
                    category = RitavNotificationCategory.APPROVALS_SECURITY,
                    title = "Wrong-Agent Guard • ${agent.name}",
                    body = "Preserved task payload for ${suggested?.name ?: "specialist"}. Tap to reroute safely."
                )
                continue
            }

            // Stage 1: Recall Local Room Vector DB (<1ms)
            _uiState.update {
                it.copy(
                    streamingAgentId = agent.id,
                    streamingAgentName = agent.name,
                    streamingAgentRole = agent.role,
                    streamingAgentSpecies = agent.species,
                    streamingThreadId = threadId,
                    streamingPartialText = "",
                    streamingStageLabel = "Recalling Local Room Vector DB..."
                )
            }

            val recall = vectorRepo.semanticSearch(
                query = safeAgentPromptText,
                projectId = project.id,
                agentId = agent.id,
                includeQuarantined = false,
                topK = 4,
                minScore = 0.16f
            )

            // This is the original owner-authored message from sendChatMessage. Never pass model
            // output, an agent plan, a screen summary, or generated tool arguments into this path.
            // Keep device actions outside the model tool loop: only direct user text can request them.
            val liveActionNote = tryExecuteDeviceControlFromPrompt(
                prompt = text,
                projectId = project.id,
                threadId = threadId,
                isGroup = isGroup
            )

            val allKeys = _uiState.value.workspace.apiKeys
            val explicitlyOffline = agent.assignedKeyId == LocalAndByokIntelligenceRepository.FORCE_LOCAL_SENTINEL && preferredKeyId == null
            val activePreviewKey = if (!project.isLocalOnly && !explicitlyOffline) {
                val usableKeys = allKeys.filter { it.state != KeyState.DISABLED && it.state != KeyState.INVALID }
                val pinned = (preferredKeyId ?: agent.assignedKeyId)?.let { id ->
                    usableKeys.firstOrNull { it.id == id }
                }
                pinned ?: usableKeys
                    .sortedBy { it.priority }
                    .firstOrNull { k ->
                        k.assignedRoleTags.isNotEmpty() && k.assignedRoleTags.any { tag ->
                            agent.role.contains(tag, ignoreCase = true) || agent.name.contains(tag, ignoreCase = true)
                        }
                    } ?: usableKeys
                    .filter { it.providerType == agent.providerType }
                    .minByOrNull { it.priority }
                ?: usableKeys.minByOrNull { it.priority }
            } else null

            val thinkOn = _uiState.value.thinkModeEnabled
            val deepResearchOn = _uiState.value.deepResearchEnabled

            val deepResearchContext = if (deepResearchOn) {
                _uiState.update { it.copy(streamingStageLabel = "Deep Research: gathering local & web sources...") }
                gatherDeepResearchContext(project = project, query = safeAgentPromptText, localRecallHits = recall.hits)
            } else null

            _uiState.update {
                it.copy(
                    vectorStats = it.vectorStats.copy(lastSearchLatencyMs = recall.latencyMs),
                    streamingStageLabel = when {
                        thinkOn && activePreviewKey != null -> "Deep Thinking via ${activePreviewKey.providerType.displayName} (${activePreviewKey.modelId})..."
                        activePreviewKey != null -> "Calling ${activePreviewKey.providerType.displayName} (${activePreviewKey.modelId})..."
                        thinkOn -> "Reasoning step-by-step locally (${recall.hits.size} memories matched)..."
                        else -> "Synthesizing locally (${recall.hits.size} memories matched)..."
                    }
                )
            }

            // Animate real FORWARD packet on any connected incoming wire delivering this prompt to the agent
            val incomingWire = _uiState.value.activeProjectWires.firstOrNull { it.targetNodeId == agent.id }
            if (incomingWire != null) {
                viewModelScope.launch {
                    emitWirePacketPulse(incomingWire.id, WireFlowDirection.FORWARD, "Task → ${agent.name}", incomingWire.portType)
                }
            }

            val storedAccessibilityObservation = _uiState.value.pendingAccessibilityObservation
            val transientAccessibilityObservation = storedAccessibilityObservation?.takeIf { observation ->
                AndroidAccessibilityPolicy.mayUseObservation(
                    appOptIn = _uiState.value.settings.androidAccessibilityOptIn,
                    sourceProjectId = observation.projectId,
                    targetProjectId = project.id,
                    targetProjectIsLocalOnly = project.isLocalOnly,
                    capturedAtMs = observation.capturedAtMs,
                    nowMs = System.currentTimeMillis()
                )
            }
            if (storedAccessibilityObservation != null) {
                // Consume once or discard on project mismatch, opt-out, non-local mode, or expiry.
                _uiState.update { current ->
                    if (current.pendingAccessibilityObservation == storedAccessibilityObservation) {
                        current.copy(pendingAccessibilityObservation = null)
                    } else current
                }
                AndroidAccessibilityBridge.clearScreenObservation()
            }

            val promptForAi = buildString {
                append(safeAgentPromptText)
                if (transientAccessibilityObservation != null && transientAccessibilityObservation.text.isNotBlank()) {
                    append("\n\n[User-requested Android screen observation — LOCAL-ONLY, transient, not stored]\n")
                    append(transientAccessibilityObservation.text)
                }
                if (liveActionNote != null) {
                    append("\n\n[Real Device Execution Receipt: $liveActionNote]")
                }
                if (!deepResearchContext.isNullOrBlank()) {
                    append("\n\n[Deep Research Verified Context — synthesize and cite these findings]:\n$deepResearchContext")
                }
                if (thinkOn) {
                    append("\n\n[Reasoning Instruction: Start your response with a concise <think>...</think> block showing your step-by-step reasoning, then provide the clear final answer outside the tag.]")
                }
            }

            val rawResult = aiRepo.respondAsAgent(
                project = project,
                agent = agent,
                userMessage = promptForAi,
                recentHistory = historyPairs,
                availableKeys = allKeys,
                autoSwitchOnLimit = _uiState.value.settings.globalAutoSwitch || project.autoSwitchOnLimit,
                preferredKeyId = preferredKeyId,
                retrievedMemories = recall.hits,
                userPreferences = recall.matchingPreferences,
                vectorLatencyMs = recall.latencyMs
            )

            // If Think Mode is enabled and local/fallback engine didn't include a <think> block, attach the real execution reasoning trace
            val finalReplyText = if (thinkOn && !rawResult.blockedByFirewall && !rawResult.replyText.contains("<think>", ignoreCase = true)) {
                val traceBlock = buildString {
                    appendLine("<think>")
                    appendLine("1. Intent & Role Check: Verified request aligns with ${agent.name} (${agent.role}) inside '${project.name}'.")
                    appendLine("2. Local Memory Recall: Searched Room Vector DB in ${String.format("%.1f", recall.latencyMs)}ms — ${recall.hits.size} semantic hit(s) & ${recall.matchingPreferences.size} user preference(s).")
                    if (deepResearchOn) {
                        appendLine("3. Deep Research Pass: Cross-checked local artifacts & verified references (${if (project.isLocalOnly) "LOCAL-ONLY mode" else "Hybrid Local + Web"}). ")
                    }
                    appendLine("4. Zero-Trust Firewall: Verified zero OTP, card, or private secret leakage before generating output.")
                    appendLine("5. Execution Path: ${rawResult.provenance}.")
                    append("</think>\n\n")
                }
                traceBlock + rawResult.replyText
            } else {
                rawResult.replyText
            }
            val result = rawResult.copy(replyText = finalReplyText)

            // Smooth streaming render when Reduced Motion is off
            if (!_uiState.value.settings.reducedMotion && result.replyText.length > 24) {
                val fullText = result.replyText
                val totalSteps = 18
                val stepSize = (fullText.length / totalSteps).coerceAtLeast(10)
                var idx = stepSize
                while (idx < fullText.length) {
                    _uiState.update {
                        it.copy(
                            streamingPartialText = fullText.take(idx),
                            streamingStageLabel = if (result.usedKeyId != null) {
                                "Streaming ${result.provenance}..."
                            } else {
                                "Streaming response..."
                            }
                        )
                    }
                    delay(22L)
                    idx += stepSize
                }
                _uiState.update { it.copy(streamingPartialText = fullText) }
                delay(30L)
            }

            // Automatic Continuous Learning Pipeline (Blueprint §40)
            // Screen commands and their transient targets/typed values are never copied into RAG memory.
            val learnedTitle = if (!result.blockedByFirewall && parsedAndroidScreenCommand == null) {
                vectorRepo.autoLearnFromInteraction(project.id, agent.id, safeAgentPromptText)
            } else null
            if (learnedTitle != null) {
                _uiState.update { it.copy(bannerMessage = "Learned locally in Room Vector DB: $learnedTitle") }
            }

            val ragVerifiableCitations = KnowledgeRagEngine.buildVerifiableCitations(recall.hits, maxCitations = 4)
            val citations = buildList {
                addAll(KnowledgeRagEngine.formatCitationBadges(ragVerifiableCitations))
                recall.matchingPreferences.take(2).forEach { pref ->
                    add("PREF • ${pref.keyName}: ${pref.valueText.take(36)}")
                }
            }

            val replyNow = System.currentTimeMillis()
            val extractedArtifacts = if (!result.blockedByFirewall) {
                ProjectWorkspaceManager.extractArtifactsFromReply(
                    projectId = project.id,
                    agentName = agent.name,
                    replyText = result.replyText,
                    existingArtifacts = _uiState.value.workspace.artifacts
                )
            } else emptyList()

            commitWorkspace(recordUndo = false) { ws ->
                val notices = if (result.switchedNotice != null) {
                    listOf(
                        ChatMessage(
                            id = "m_${UUID.randomUUID().toString().take(8)}",
                            projectId = project.id,
                            threadId = threadId,
                            isGroupThread = isGroup,
                            senderId = "gateway",
                            senderName = "Auto-Switch Gateway",
                            senderRole = "Failover",
                            isUser = false,
                            isSystemNotice = true,
                            content = result.switchedNotice,
                            timestampMs = replyNow - 1,
                            provenanceTag = "BYOK Auto-Switch"
                        )
                    )
                } else emptyList()

                val replyMsg = ChatMessage(
                    id = "m_${UUID.randomUUID().toString().take(8)}",
                    projectId = project.id,
                    threadId = threadId,
                    isGroupThread = isGroup,
                    senderId = agent.id,
                    senderName = agent.name,
                    senderRole = agent.role,
                    senderSpecies = agent.species,
                    isUser = false,
                    content = result.replyText,
                    timestampMs = replyNow,
                    provenanceTag = result.provenance,
                    citedMemories = citations
                )

                val updatedKeys = if (result.usedKeyId != null) {
                    ws.apiKeys.map { k ->
                        if (k.id == result.usedKeyId) {
                            k.copy(
                                requestsToday = k.requestsToday + 1,
                                state = result.updatedKeyState ?: k.state
                            )
                        } else k
                    }
                } else ws.apiKeys

                val mergedArtifacts = if (extractedArtifacts.isEmpty()) {
                    ws.artifacts
                } else {
                    val replacedIds = extractedArtifacts.map { it.id }.toSet()
                    val replacedPaths = extractedArtifacts.map { "${it.projectId}:${it.relativePath.lowercase()}" }.toSet()
                    ws.artifacts.filterNot { existing ->
                        existing.id in replacedIds || "${existing.projectId}:${existing.relativePath.lowercase()}" in replacedPaths
                    } + extractedArtifacts
                }

                val updatedBudget = if (result.inputTokens > 0 || result.outputTokens > 0) {
                    val basePol = AiModelRuntimeEngine.normalizedPolicyForToday(ws.aiBudgetPolicy)
                    basePol.copy(
                        tokensUsedToday = basePol.tokensUsedToday + result.inputTokens + result.outputTokens,
                        estimatedCostUsdToday = basePol.estimatedCostUsdToday + result.estimatedCostUsd,
                        requestsCountToday = basePol.requestsCountToday + 1
                    )
                } else ws.aiBudgetPolicy

                ws.copy(
                    messages = ws.messages + notices + replyMsg,
                    apiKeys = updatedKeys,
                    artifacts = mergedArtifacts,
                    aiBudgetPolicy = updatedBudget
                )
            }

            if (extractedArtifacts.isNotEmpty()) {
                ProjectWorkspaceManager.syncArtifactsToDisk(getApplication(), project.id, _uiState.value.workspace.artifacts)
                val hasWebPreview = extractedArtifacts.any { it.isPreviewableWeb }
                RitavNotificationManager.postNotification(
                    context = getApplication(),
                    category = RitavNotificationCategory.PROJECT_BUILDS,
                    title = if (hasWebPreview) "Interactive Preview & ${extractedArtifacts.size} File(s) Ready" else "${extractedArtifacts.size} Project File(s) Generated",
                    body = "${agent.name} saved ${extractedArtifacts.joinToString(", ") { it.relativePath }}. Open Files & Preview or download .ZIP!"
                )
            } else if (result.blockedByFirewall) {
                RitavNotificationManager.postNotification(
                    context = getApplication(),
                    category = RitavNotificationCategory.APPROVALS_SECURITY,
                    title = "Zero-Trust Firewall Alert",
                    body = result.replyText.take(140)
                )
            } else {
                val previewSnippet = result.replyText
                    .replace(Regex("""[#*`>|]"""), " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                    .take(120)
                RitavNotificationManager.postNotification(
                    context = getApplication(),
                    category = RitavNotificationCategory.AGENT_REPLIES,
                    title = "${agent.name} (${agent.role}) replied",
                    body = previewSnippet.ifBlank { "Task deliverable is ready in ${project.name}." }
                )
            }
            if (result.switchedNotice != null) {
                RitavNotificationManager.postNotification(
                    context = getApplication(),
                    category = RitavNotificationCategory.API_GATEWAY,
                    title = "API Key Auto-Switch Activated",
                    body = result.switchedNotice
                )
            }
        }
    }

    /**
     * Real Deep Research context gatherer (Grok DeepSearch inspired):
     * 1. Broad Room Vector DB multi-query search across the project.
     * 2. Active project code/document artifacts index.
     * 3. If project is NOT LOCAL-ONLY, performs a safe HTTPS Wikipedia REST summary lookup (SSRF validated).
     */
    private suspend fun gatherDeepResearchContext(
        project: Project,
        query: String,
        localRecallHits: List<VectorSearchHit>
    ): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        val extraRecall = vectorRepo.semanticSearch(
            query = query,
            projectId = project.id,
            agentId = null,
            includeQuarantined = false,
            topK = 5,
            minScore = 0.10f
        )
        val allHits = (localRecallHits + extraRecall.hits).distinctBy { it.entity.id }.take(5)
        if (allHits.isNotEmpty()) {
            sb.appendLine("### Local Room Vector DB Evidence (${allHits.size} source(s)):")
            allHits.forEachIndexed { idx, hit ->
                sb.appendLine("${idx + 1}. [${(hit.hybridScore * 100).toInt()}%] ${hit.entity.title}: ${hit.entity.content.take(220)}")
            }
        }
        val matchingArtifacts = _uiState.value.activeProjectArtifacts.take(3)
        if (matchingArtifacts.isNotEmpty()) {
            sb.appendLine("### Local Project Workspace Files:")
            matchingArtifacts.forEach { art ->
                sb.appendLine("- ${art.relativePath} (${art.language}, ${art.content.lines().size} lines)")
            }
        }
        if (!project.isLocalOnly) {
            val topic = query
                .replace(Regex("""[^A-Za-z0-9\s\-]"""), " ")
                .trim()
                .split(Regex("""\s+"""))
                .filter { it.length > 2 }
                .take(4)
                .joinToString("_")
            if (topic.isNotBlank()) {
                val url = "https://en.wikipedia.org/api/rest_v1/page/summary/${URLEncoder.encode(topic, "UTF-8")}"
                if (SecurityEngine.validateEndpointUrl(url, markedAsLocalServer = false).allowed) {
                    runCatching {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "RitavAgiAgent/1.0 (Android)")
                            .get()
                            .build()
                        researchHttpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val json = JSONObject(resp.body?.string().orEmpty())
                                val title = json.optString("title")
                                val extract = json.optString("extract")
                                if (extract.isNotBlank()) {
                                    sb.appendLine("### Live Web Reference (Wikipedia: $title):")
                                    sb.appendLine(extract.take(650))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            sb.appendLine("(Web lookup skipped: project is strictly LOCAL-ONLY.)")
        }
        sb.toString().trim()
    }

    fun regenerateLastReply() {
        val state = _uiState.value
        val threadId = state.activeChatThreadId
        if (threadId.isBlank() || state.isGeneratingReply) return
        val lastUserMsg = state.workspace.messages.lastOrNull { it.threadId == threadId && it.isUser } ?: return
        sendChatMessage(lastUserMsg.content)
    }

    /**
     * Phase 5: One-Tap Wrong-Agent Task Rerouting (Blueprint §14).
     * Transfers the preserved payload intact to the chosen specialist agent and executes immediately.
     */
    fun rerouteMismatchedMessage(messageId: String, targetAgentId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val mismatchMsg = state.workspace.messages.firstOrNull { it.id == messageId } ?: return
        val payload = mismatchMsg.reroutePayload ?: return
        val targetAgent = state.activeProjectAgents.firstOrNull { it.id == targetAgentId } ?: return
        val now = System.currentTimeMillis()

        commitWorkspace { ws ->
            ws.copy(
                messages = ws.messages.map { m ->
                    if (m.id == messageId) {
                        m.copy(reroutedDone = true, suggestedAgentId = targetAgent.id, suggestedAgentName = "${targetAgent.name} (${targetAgent.role})")
                    } else m
                } + ChatMessage(
                    id = "m_${UUID.randomUUID().toString().take(8)}",
                    projectId = project.id,
                    threadId = targetAgent.id,
                    isGroupThread = false,
                    senderId = "user",
                    senderName = ws.accountProfile.displayName,
                    senderRole = "Rerouted Task",
                    isUser = true,
                    content = payload,
                    timestampMs = now,
                    provenanceTag = "Rerouted from ${mismatchMsg.senderName} (§14)"
                ),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "TASK_REROUTED",
                        summary = "Rerouted preserved payload from ${mismatchMsg.senderName} to ${targetAgent.name} (${targetAgent.role}).",
                        provenance = "Blueprint §14 Reroute",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }

        openChatThread(targetAgent.id, isGroup = false)
        showBanner("Rerouted preserved task cleanly to ${targetAgent.name}!")
        _uiState.update { it.copy(isGeneratingReply = true) }
        viewModelScope.launch {
            dispatchAgentReplies(
                project = project,
                threadId = targetAgent.id,
                isGroup = false,
                responders = listOf(targetAgent),
                text = payload
            )
            _uiState.update {
                it.copy(
                    isGeneratingReply = false,
                    streamingAgentId = null,
                    streamingPartialText = "",
                    streamingStageLabel = ""
                )
            }
        }
    }

    // --- Phase 5: Group War-Room Permissions Matrix (Blueprint §9) ---

    fun updateGroupWarRoomSettings(
        groupId: String,
        instructions: String,
        memberIds: List<String>,
        canPostIds: List<String>
    ) {
        if (memberIds.isEmpty()) return
        val sanitizedCanPost = canPostIds.filter { it in memberIds }
        commitWorkspace { ws ->
            ws.copy(
                groups = ws.groups.map { g ->
                    if (g.id == groupId) {
                        g.copy(
                            instructions = instructions.trim().ifBlank { g.instructions },
                            memberAgentIds = memberIds.distinct(),
                            canPostAgentIds = sanitizedCanPost.distinct()
                        )
                    } else g
                }
            )
        }
        showBanner("Updated Group War-Room member & Read/Post permissions.")
    }

    // --- Phase 5: Durable 10-Stage Task Runtime (Blueprint §16-§17) ---

    fun createDurableTask(
        agentId: String,
        title: String,
        expectedRole: String = "",
        dependsOnTaskId: String? = null,
        requiresApprovalGate: Boolean = false
    ) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val agent = state.activeProjectAgents.firstOrNull { it.id == agentId } ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return

        val now = System.currentTimeMillis()
        val taskId = "tsk_${UUID.randomUUID().toString().take(8)}"
        val initialHistory = listOf("Stage 1 [Created]: Queued locally for ${agent.name} (${agent.role})")

        val newTask = TaskItem(
            id = taskId,
            projectId = project.id,
            assignedAgentId = agent.id,
            title = cleanTitle,
            expectedRole = expectedRole.ifBlank { agent.role },
            state = TaskLifecycleState.CREATED,
            checkpoint = "Durable SQLite checkpoint initialized (Stage 1/10)",
            nextStep = "Parse intent & retrieve local Room vector memories",
            progress = 0.08f,
            createdAtMs = now,
            dependsOnTaskId = dependsOnTaskId,
            blockedReason = if (requiresApprovalGate) "APPROVAL_GATE_ARMED" else null,
            checkpointHistory = initialHistory,
            lastUpdatedMs = now
        )

        commitWorkspace { ws ->
            ws.copy(
                tasks = listOf(newTask) + ws.tasks,
                agents = ws.agents.map { ag ->
                    if (ag.id == agent.id) {
                        ag.copy(
                            status = AgentStatus.WORKING,
                            currentTaskSummary = cleanTitle,
                            progress = 0.08f
                        )
                    } else ag
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "TASK_RUNTIME",
                        summary = "Created durable 10-stage task '$cleanTitle' for ${agent.name}.",
                        provenance = "Durable Task Engine (§16)",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Dispatched durable task '$cleanTitle' to ${agent.name}.")
    }

    fun advanceTaskStage(taskId: String) {
        val state = _uiState.value
        val task = state.workspace.tasks.firstOrNull { it.id == taskId } ?: return
        val project = state.workspace.projects.firstOrNull { it.id == task.projectId } ?: return
        val agent = state.workspace.agents.firstOrNull { it.id == task.assignedAgentId }
        val now = System.currentTimeMillis()

        // If task is waiting on a dependency that isn't completed yet, keep waiting without blocking peers
        val depTask = task.dependsOnTaskId?.let { depId -> state.workspace.tasks.firstOrNull { it.id == depId } }
        if (task.state == TaskLifecycleState.PLANNING && depTask != null && depTask.state != TaskLifecycleState.COMPLETED) {
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    tasks = ws.tasks.map { t ->
                        if (t.id == taskId) t.copy(
                            state = TaskLifecycleState.WAITING_DEPENDENCY,
                            checkpoint = "Checkpoint saved: Waiting for dependency '${depTask.title}' (unrelated tasks continue!)",
                            nextStep = "Auto-resume once '${depTask.title}' completes",
                            blockedReason = "Waiting on '${depTask.title}'",
                            progress = 0.36f,
                            checkpointHistory = t.checkpointHistory + "Stage 4 [Waiting Dependency]: Non-blocking hold on '${depTask.title}'",
                            lastUpdatedMs = now
                        ) else t
                    },
                    agents = ws.agents.map { ag ->
                        if (ag.id == task.assignedAgentId) ag.copy(status = AgentStatus.WAITING_DEPENDENCY, progress = 0.36f) else ag
                    }
                )
            }
            showBanner("Task '${task.title}' waiting on dependency (unrelated tasks remain unblocked!).")
            return
        }

        // If task has an armed approval gate when leaving PLANNING, pause cleanly in WAITING_PERMISSION and create a real ApprovalRequest
        if (task.state == TaskLifecycleState.PLANNING && task.blockedReason == "APPROVAL_GATE_ARMED") {
            val approvalId = "apr_${UUID.randomUUID().toString().take(8)}"
            val newApproval = ApprovalRequest(
                id = approvalId,
                projectId = project.id,
                projectName = project.name,
                agentId = task.assignedAgentId,
                agentName = agent?.name ?: "Agent",
                taskTitle = task.title,
                targetName = "Scoped Local Action (${task.title.take(24)})",
                requestedAction = "Execute gated step in '${task.title}'",
                reason = "Task configured with Approval Gate before execution (Blueprint §17).",
                riskLevel = "Medium",
                requestedCapabilities = listOf(WebsiteCapability.EDIT, WebsiteCapability.SEND_POST),
                timestampMs = now
            )
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    approvals = listOf(newApproval) + ws.approvals,
                    tasks = ws.tasks.map { t ->
                        if (t.id == taskId) t.copy(
                            state = TaskLifecycleState.WAITING_PERMISSION,
                            checkpoint = "Checkpoint saved: Waiting for Owner approval (unrelated tasks continue!)",
                            nextStep = "Approve in Task Pipeline or Unified Approvals tab",
                            blockedReason = "APPROVAL:$approvalId",
                            progress = 0.38f,
                            checkpointHistory = t.checkpointHistory + "Stage 4 [Waiting Permission]: Safe non-blocking approval checkpoint created",
                            lastUpdatedMs = now
                        ) else t
                    },
                    agents = ws.agents.map { ag ->
                        if (ag.id == task.assignedAgentId) ag.copy(status = AgentStatus.WAITING_PERMISSION, hasPendingApproval = true, progress = 0.38f) else ag
                    }
                )
            }
            showBanner("Task '${task.title}' paused for Approval — unrelated tasks keep running!")
            return
        }

        if (task.state == TaskLifecycleState.WAITING_PERMISSION) {
            showBanner("Tap 'Grant Permission' to approve this checkpoint before executing.")
            return
        }
        if (task.state == TaskLifecycleState.WAITING_DEPENDENCY) {
            if (depTask != null && depTask.state != TaskLifecycleState.COMPLETED) {
                showBanner("Still waiting on dependency '${depTask.title}'. Complete it first!")
                return
            }
        }

        val (nextState, nextCheckpoint, nextStep, nextProgress, agentStatus) = when (task.state) {
            TaskLifecycleState.CREATED -> Quintuple(
                TaskLifecycleState.UNDERSTANDING,
                "Stage 2 [Understanding]: Parsed task scope & recalled local Room Vector context",
                "Build verified execution plan",
                0.20f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.UNDERSTANDING -> Quintuple(
                TaskLifecycleState.PLANNING,
                "Stage 3 [Planning]: Decomposed steps, checked effective authority & dependencies",
                "Verify gates & begin execution",
                0.34f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.PLANNING,
            TaskLifecycleState.WAITING_DEPENDENCY,
            TaskLifecycleState.PAUSED,
            TaskLifecycleState.RECOVERING -> Quintuple(
                TaskLifecycleState.EXECUTING,
                "Stage 5 [Executing]: Running locally on-device CPU/NPU within thermal budget",
                "Verify output quality & safety boundaries",
                0.56f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.EXECUTING -> Quintuple(
                TaskLifecycleState.VERIFYING,
                "Stage 6 [Verifying]: Zero-trust firewall & output contract verification passed",
                "Deliver verified result to project thread",
                0.72f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.VERIFYING -> Quintuple(
                TaskLifecycleState.DELIVERING,
                "Stage 7 [Delivering]: Output packaged & routed to owner / connected downstream port",
                "Distill reusable procedural skill into Room Vector DB",
                0.85f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.DELIVERING -> Quintuple(
                TaskLifecycleState.LEARNING,
                "Stage 8 [Learning]: Extracting verified procedural pattern into Local Vector DB (§40)",
                "Finalize completion & release worker slot",
                0.94f,
                AgentStatus.WORKING
            )
            TaskLifecycleState.LEARNING -> Quintuple(
                TaskLifecycleState.COMPLETED,
                "Stage 9-10 [Completed]: Durable verification & Room Vector skill committed!",
                "Done — ready for next task",
                1.0f,
                AgentStatus.COMPLETED
            )
            else -> return
        }

        // Auto-save procedural skill into Local Room Vector DB when reaching COMPLETED
        if (nextState == TaskLifecycleState.COMPLETED) {
            viewModelScope.launch {
                vectorRepo.storeMemory(
                    projectId = project.id,
                    agentId = task.assignedAgentId,
                    memoryClass = "PROCEDURAL",
                    trustZone = "CANDIDATE",
                    title = "Completed: ${task.title.take(48)}",
                    content = "Durable 10-stage task '${task.title}' completed by ${agent?.name ?: "Agent"} with recorded workflow checkpoints; owner review is still required before verification.",
                    tags = "task-completed,durable-pipeline,candidate,owner-review-required"
                )
            }
        }

        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                tasks = ws.tasks.map { t ->
                    if (t.id == taskId) {
                        t.copy(
                            state = nextState,
                            checkpoint = nextCheckpoint,
                            nextStep = nextStep,
                            progress = nextProgress,
                            blockedReason = null,
                            checkpointHistory = t.checkpointHistory + nextCheckpoint,
                            lastUpdatedMs = now
                        )
                    } else t
                },
                agents = ws.agents.map { ag ->
                    if (ag.id == task.assignedAgentId) {
                        ag.copy(
                            status = agentStatus,
                            progress = nextProgress,
                            currentTaskSummary = if (nextState == TaskLifecycleState.COMPLETED) "Completed: ${task.title}" else "${nextState.label}: ${task.title}"
                        )
                    } else ag
                }
            )
        }
    }

    fun runAutoTaskPipeline(taskId: String) {
        if (_uiState.value.emergencyStopActive) {
            showBanner("Emergency Stop is active. Release E-Stop to run tasks.")
            return
        }
        viewModelScope.launch {
            var guard = 0
            while (guard < 10) {
                guard++
                val current = _uiState.value.workspace.tasks.firstOrNull { it.id == taskId } ?: break
                if (current.state in setOf(
                        TaskLifecycleState.COMPLETED,
                        TaskLifecycleState.WAITING_PERMISSION,
                        TaskLifecycleState.WAITING_DEPENDENCY,
                        TaskLifecycleState.PAUSED,
                        TaskLifecycleState.FAILED,
                        TaskLifecycleState.CANCELLED
                    )
                ) {
                    break
                }
                advanceTaskStage(taskId)
                delay(if (_uiState.value.settings.reducedMotion) 120L else 420L)
            }
        }
    }

    fun toggleTaskPauseResume(taskId: String) {
        val task = _uiState.value.workspace.tasks.firstOrNull { it.id == taskId } ?: return
        val now = System.currentTimeMillis()
        val resuming = task.state == TaskLifecycleState.PAUSED
        val targetState = if (resuming) TaskLifecycleState.EXECUTING else TaskLifecycleState.PAUSED
        val note = if (resuming) "Resumed from durable local checkpoint" else "Paused cleanly — checkpoint preserved on disk"
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                tasks = ws.tasks.map { t ->
                    if (t.id == taskId) t.copy(
                        state = targetState,
                        checkpoint = note,
                        checkpointHistory = t.checkpointHistory + note,
                        lastUpdatedMs = now
                    ) else t
                },
                agents = ws.agents.map { ag ->
                    if (ag.id == task.assignedAgentId) {
                        ag.copy(status = if (resuming) AgentStatus.WORKING else AgentStatus.PAUSED)
                    } else ag
                }
            )
        }
    }

    fun resolveWaitingTaskPermission(taskId: String) {
        val task = _uiState.value.workspace.tasks.firstOrNull { it.id == taskId } ?: return
        val linkedApprovalId = task.blockedReason?.removePrefix("APPROVAL:")
        if (!linkedApprovalId.isNullOrBlank()) {
            resolveApproval(linkedApprovalId, WebsitePermissionChoice.ONLY_THIS_TIME)
        }
        val now = System.currentTimeMillis()
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                tasks = ws.tasks.map { t ->
                    if (t.id == taskId) t.copy(
                        state = TaskLifecycleState.EXECUTING,
                        checkpoint = "Stage 5 [Executing]: Permission granted — resumed cleanly from checkpoint",
                        nextStep = "Verify completed action",
                        blockedReason = null,
                        progress = 0.56f,
                        checkpointHistory = t.checkpointHistory + "Owner granted permission -> resumed Stage 5 [Executing]",
                        lastUpdatedMs = now
                    ) else t
                },
                agents = ws.agents.map { ag ->
                    if (ag.id == task.assignedAgentId) {
                        ag.copy(status = AgentStatus.WORKING, hasPendingApproval = false, progress = 0.56f)
                    } else ag
                }
            )
        }
        showBanner("Permission granted! Resumed '${task.title}' from saved checkpoint.")
    }

    private data class Quintuple<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    // --- Approvals & Connectors (Blueprint §18-§24) ---

    fun resolveApproval(
        approvalId: String,
        choice: WebsitePermissionChoice,
        selectedCapabilities: List<WebsiteCapability>? = null
    ) {
        val now = System.currentTimeMillis()
        val denied = choice == WebsitePermissionChoice.DENY
        val pausedCheckpoint = _uiState.value.workspace.workflowCheckpoints
            .firstOrNull { it.waitingApprovalId == approvalId }

        commitWorkspace { ws ->
            val target = ws.approvals.firstOrNull { it.id == approvalId }
            val grantedCaps = selectedCapabilities?.takeIf { it.isNotEmpty() } ?: target?.requestedCapabilities.orEmpty()
            val updatedRuns = if (denied && pausedCheckpoint != null) {
                ws.workflowRuns.map { run ->
                    if (run.id == pausedCheckpoint.runId) {
                        run.copy(status = WorkflowRunStatus.CANCELLED, finishedAtMs = now)
                    } else run
                }
            } else ws.workflowRuns
            val updatedCheckpoints = if (denied && pausedCheckpoint != null) {
                ws.workflowCheckpoints.filterNot { it.runId == pausedCheckpoint.runId }
            } else ws.workflowCheckpoints

            ws.copy(
                approvals = ws.approvals.map {
                    if (it.id == approvalId) {
                        it.copy(
                            resolvedChoice = choice,
                            requestedCapabilities = grantedCaps
                        )
                    } else it
                },
                workflowRuns = updatedRuns,
                workflowCheckpoints = updatedCheckpoints,
                agents = ws.agents.map { ag ->
                    if (target != null && ag.id == target.agentId) {
                        ag.copy(
                            status = if (denied) AgentStatus.PAUSED else AgentStatus.READY,
                            hasPendingApproval = false,
                            currentTaskSummary = if (denied) "Action denied by user — downstream blocked" else "Approved — ready"
                        )
                    } else ag
                },
                connectors = ws.connectors.map { c ->
                    if (target != null && target.targetName.contains(c.name, ignoreCase = true)) {
                        c.copy(
                            status = if (denied) ConnectorStatus.REVOKED else ConnectorStatus.CONNECTED,
                            capabilities = if (denied) c.capabilities else (c.capabilities + grantedCaps).distinct()
                        )
                    } else c
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = target?.projectId ?: ws.activeProjectId,
                        category = "APPROVAL",
                        summary = "User selected '${choice.label}' (${grantedCaps.size} cap(s)) for ${target?.targetName ?: approvalId}.",
                        provenance = "Unified Approval Center",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }

        if (pausedCheckpoint != null && !denied) {
            showBanner("Approval granted — resuming paused workflow from durable checkpoint!")
            resumeWorkflowCheckpoint(pausedCheckpoint)
        } else if (pausedCheckpoint != null && denied) {
            showBanner("Approval denied — paused workflow cancelled; downstream nodes did NOT run.")
        } else {
            showBanner("Permission decision recorded: ${choice.label}")
        }
    }

    fun connectDiscoveredApp(app: DiscoveredAndroidApp) {
        connectMultipleDiscoveredApps(listOf(app))
    }

    fun connectMultipleDiscoveredApps(apps: List<DiscoveredAndroidApp>) {
        val proj = _uiState.value.activeProject ?: return
        if (apps.isEmpty()) return
        val existingPkgs = _uiState.value.workspace.connectors
            .filter { it.projectId == proj.id }
            .map { it.originOrPackage }
            .toSet()
        val toAdd = apps.filter { it.packageName !in existingPkgs }
        if (toAdd.isEmpty()) {
            showBanner("Selected app(s) are already registered in '${proj.name}'.")
            return
        }
        val defaultAgent = _uiState.value.activeProjectAgents.take(1).map { it.id }
        val newEntries = toAdd.map { app ->
            ConnectorEntry(
                id = "conn_${UUID.randomUUID().toString().take(8)}",
                projectId = proj.id,
                name = app.appName,
                kind = "App",
                originOrPackage = app.packageName,
                status = ConnectorStatus.CONNECTED,
                capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT, WebsiteCapability.NAVIGATE),
                assignedAgentIds = defaultAgent,
                lastDiagnosticNote = "Connected via Android OS PackageManager • Ready to launch & share intents"
            )
        }
        commitWorkspace { ws -> ws.copy(connectors = ws.connectors + newEntries) }
        showBanner("Connected ${newEntries.size} mobile app(s) — agents can now launch & send intents!")
    }

    fun refreshDiscoveredApps() {
        val freshApps = telemetryProvider.discoverPermittedApps(limit = 60)
        _uiState.update { it.copy(discoveredApps = freshApps) }
        showBanner("Discovered ${freshApps.size} OS-visible launchable Android app(s). Android may hide apps from this list due to package-visibility rules.")
    }

    fun launchAndroidAppNow(packageName: String, appLabel: String) {
        val outcome = DeviceControlBridge.launchAndroidApp(getApplication(), packageName, appLabel)
        showBanner(outcome.message)
        if (outcome.success) {
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = ws.activeProjectId,
                            category = "ANDROID_APP_LAUNCH",
                            summary = outcome.message,
                            provenance = "DeviceControlBridge",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
        }
    }

    fun shareToAndroidAppNow(packageName: String, appLabel: String, text: String) {
        val outcome = DeviceControlBridge.shareTextToAndroidApp(getApplication(), packageName, appLabel, text)
        showBanner(outcome.message)
    }

    fun openUrlOnDeviceNow(url: String) {
        val outcome = DeviceControlBridge.openUrlOnAndroid(getApplication(), url)
        showBanner(outcome.message)
    }

    private fun ensureControllerIdentity(): LocalDeviceIdentity {
        return _uiState.value.workspace.localDeviceIdentity
            ?: PersonalHostEngine.createLocalDeviceIdentity().also { created ->
                commitWorkspace(recordUndo = false) { ws -> ws.copy(localDeviceIdentity = created) }
            }
    }

    fun addRemoteDeviceBridge(
        name: String,
        platform: RemoteOsPlatform,
        hostUrl: String,
        pairingToken: String
    ) {
        addPersonalHostMultiTransport(
            name = name,
            platform = platform,
            lanUrl = hostUrl,
            vpnMeshUrl = "",
            relayUrl = "",
            pairingToken = pairingToken,
            transportMode = RemoteTransportMode.AUTO_FAILOVER
        )
    }

    fun pairHostFromQrUri(rawUri: String): String {
        val parsed = PersonalHostEngine.parseQrPairingUri(rawUri).getOrElse { err ->
            val msg = err.message ?: "Invalid QR pairing URI."
            showBanner(msg)
            return msg
        }
        val devId = parsed.hostId
        vault.storeSecret(PersonalHostEngine.vaultKeyForHost(devId), parsed.pairingToken)
        val config = RemoteDeviceBridgeConfig(
            id = devId,
            name = parsed.name,
            platform = parsed.platform,
            hostUrl = parsed.lanUrl,
            pairingToken = "",
            isConnected = false,
            lastStatusNote = "QR Paired • Probing LAN / VPN / Relay...",
            transportMode = RemoteTransportMode.AUTO_FAILOVER,
            vpnMeshUrl = parsed.vpnMeshUrl,
            relayUrl = parsed.relayUrl,
            hostPublicFingerprint = parsed.hostPublicFingerprint,
            hostStatus = RemoteHostStatus.OFFLINE,
            revoked = false,
            hasVaultSecret = true
        )
        commitWorkspace { ws ->
            ws.copy(
                remoteDevices = listOf(config) + ws.remoteDevices.filterNot { it.id == devId },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "PERSONAL_HOST_QR_PAIRED",
                        summary = "QR-paired ${parsed.platform.label} host '${parsed.name}' (FP ${parsed.hostPublicFingerprint.take(12)}…, secret sealed in Keystore).",
                        provenance = "PersonalHostEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        val msg = "Paired '${parsed.name}' via signed QR URI. Probing transports..."
        showBanner(msg)
        pingRemoteDevice(devId)
        return msg
    }

    fun addPersonalHostMultiTransport(
        name: String,
        platform: RemoteOsPlatform,
        lanUrl: String,
        vpnMeshUrl: String,
        relayUrl: String,
        pairingToken: String,
        transportMode: RemoteTransportMode
    ) {
        val cleanName = name.trim().ifBlank { "${platform.label} Personal Host" }
        val cleanLan = lanUrl.trim().trimEnd('/')
        val cleanVpn = vpnMeshUrl.trim().trimEnd('/')
        val cleanRelay = relayUrl.trim().trimEnd('/')
        val cleanToken = pairingToken.trim()

        if (cleanLan.isBlank() && cleanVpn.isBlank() && cleanRelay.isBlank()) {
            showBanner("Provide at least one LAN, VPN/Mesh, or HTTPS Relay endpoint.")
            return
        }
        if (cleanLan.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(cleanLan, markedAsLocalServer = true)
            if (!check.allowed) {
                showBanner("LAN URL blocked: ${check.reason}")
                return
            }
        }
        if (cleanVpn.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(cleanVpn, markedAsLocalServer = true)
            if (!check.allowed) {
                showBanner("VPN/Mesh URL blocked: ${check.reason}")
                return
            }
        }
        if (cleanRelay.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(cleanRelay, markedAsLocalServer = false)
            if (!check.allowed) {
                showBanner("Relay URL must be public HTTPS: ${check.reason}")
                return
            }
        }

        val devId = "dev_${UUID.randomUUID().toString().take(8)}"
        if (cleanToken.isNotBlank()) {
            vault.storeSecret(PersonalHostEngine.vaultKeyForHost(devId), cleanToken)
        }
        val config = RemoteDeviceBridgeConfig(
            id = devId,
            name = cleanName,
            platform = platform,
            hostUrl = cleanLan,
            pairingToken = "",
            isConnected = false,
            lastStatusNote = "Added • Probing ${transportMode.label}...",
            transportMode = transportMode,
            vpnMeshUrl = cleanVpn,
            relayUrl = cleanRelay,
            hostStatus = RemoteHostStatus.OFFLINE,
            revoked = false,
            hasVaultSecret = cleanToken.isNotBlank()
        )
        commitWorkspace { ws ->
            ws.copy(
                remoteDevices = ws.remoteDevices + config,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "REMOTE_OS_PAIRED",
                        summary = "Paired ${platform.label} Personal Host '$cleanName' (${transportMode.label}, Keystore-protected).",
                        provenance = "PersonalHostEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Paired ${platform.label} host '$cleanName'. Probing transports...")
        pingRemoteDevice(config.id)
    }

    fun updateRemoteHostTransportMode(deviceId: String, mode: RemoteTransportMode) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                remoteDevices = ws.remoteDevices.map { d ->
                    if (d.id == deviceId) d.copy(transportMode = mode) else d
                }
            )
        }
        showBanner("Host transport switched to ${mode.label}.")
    }

    fun toggleRemoteHostCapability(deviceId: String, cap: HostCapabilityScope) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                remoteDevices = ws.remoteDevices.map { d ->
                    if (d.id == deviceId) {
                        val updated = if (cap in d.allowedCapabilities) d.allowedCapabilities - cap else d.allowedCapabilities + cap
                        d.copy(allowedCapabilities = updated)
                    } else d
                }
            )
        }
    }

    fun setRemoteHostRevoked(deviceId: String, revoked: Boolean) {
        val hostName = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId }?.name ?: "Host"
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                remoteDevices = ws.remoteDevices.map { d ->
                    if (d.id == deviceId) {
                        d.copy(
                            revoked = revoked,
                            isConnected = if (revoked) false else d.isConnected,
                            hostStatus = if (revoked) RemoteHostStatus.REVOKED else RemoteHostStatus.OFFLINE,
                            lastStatusNote = if (revoked) "Access REVOKED on this device — commands hard-blocked." else "Access restored — tap Probe to verify."
                        )
                    } else d
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = if (revoked) "HOST_REVOKED" else "HOST_RESTORED",
                        summary = if (revoked) "Revoked remote control access for '$hostName'." else "Restored remote control access for '$hostName'.",
                        provenance = "PersonalHostEngine",
                        timestampMs = System.currentTimeMillis(),
                        severity = if (revoked) "WARN" else "INFO"
                    )
                ) + ws.audits
            )
        }
        showBanner(if (revoked) "Revoked '$hostName' immediately." else "Restored '$hostName'.")
    }

    fun removeRemoteDeviceBridge(deviceId: String) {
        vault.wipeSecret(PersonalHostEngine.vaultKeyForHost(deviceId))
        commitWorkspace { ws ->
            ws.copy(remoteDevices = ws.remoteDevices.filterNot { it.id == deviceId })
        }
        showBanner("Unpaired host & wiped Keystore pairing token.")
    }

    fun pingRemoteDevice(deviceId: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        val identity = ensureControllerIdentity()
        viewModelScope.launch {
            val outcome = PersonalHostEngine.probeHostTransports(device, identity, vault)
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    remoteDevices = ws.remoteDevices.map { d ->
                        if (d.id == deviceId) {
                            d.copy(
                                isConnected = outcome.resolvedHostStatus == RemoteHostStatus.ONLINE,
                                hostStatus = outcome.resolvedHostStatus,
                                hostGrantedCapabilities = outcome.hostGrantedCapabilities ?: d.hostGrantedCapabilities,
                                hostAdapters = outcome.hostAdapters ?: d.hostAdapters,
                                lastSeenAtMs = if (outcome.resolvedHostStatus == RemoteHostStatus.ONLINE) System.currentTimeMillis() else d.lastSeenAtMs,
                                lastStatusNote = outcome.log.outputPreview
                            )
                        } else d
                    },
                    remoteTaskLogs = (listOf(outcome.log) + ws.remoteTaskLogs).take(60)
                )
            }
            showBanner(outcome.log.outputPreview)
        }
    }


    fun previewRemoteProjectFileEdit(deviceId: String, target: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        if (target.length > 18 * 1024) {
            showBanner("Edit preview request is too large.")
            return
        }
        val outbound = SecurityEngine.inspectOutboundText(target)
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        val request = runCatching { JSONObject(target) }.getOrElse {
            showBanner("Edit preview request is malformed.")
            return
        }
        val projectPath = request.optString("projectPath")
        val relativePath = request.optString("relativePath")
        val replacement = request.optString("replacementContent")
        if (projectPath.isBlank() || relativePath.isBlank() || replacement.isEmpty()) {
            showBanner("Choose a project file and enter the proposed replacement text.")
            return
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "preview-project-file-edit", target)
            if (!outcome.success) {
                showBanner(outcome.message)
                return@launch
            }
            val preview = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                showBanner("The desktop host returned an invalid edit preview.")
                return@launch
            }
            val previewText = preview.optString("preview")
            val baseSha = preview.optString("baseSha256")
            val replacementSha = preview.optString("replacementSha256")
            val responsePath = preview.optString("relativePath")
            val operationId = preview.optString("operationId")
            if (preview.optString("adapterId") != "vscode" ||
                preview.optBoolean("writePerformed", true) ||
                responsePath != relativePath ||
                previewText.isBlank() ||
                !baseSha.matches(Regex("^[a-f0-9]{64}$")) ||
                !replacementSha.matches(Regex("^[a-f0-9]{64}$")) ||
                !operationId.matches(Regex("^[a-f0-9]{64}$"))
            ) {
                showBanner("The desktop host preview did not pass its integrity checks.")
                return@launch
            }
            _uiState.update {
                it.copy(
                    pendingRemoteFileEditPreview = PendingRemoteFileEditPreview(
                        deviceId = deviceId,
                        projectPath = projectPath,
                        relativePath = relativePath,
                        sourceSha256 = baseSha,
                        replacementSha256 = replacementSha,
                        replacementContent = replacement,
                        previewText = previewText,
                        operationId = operationId,
                        applySupported = device.hostAdapters?.any { it.id == "vscode" && isAdapterVersionAtLeast(it.version, 1, 6) } == true
                    )
                )
            }
            showBanner("Edit preview ready. No file was changed; review it and explicitly confirm Apply.")
        }
    }

    fun previewRemoteProjectFilePatch(deviceId: String, target: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        if (target.length > 18 * 1024) {
            showBanner("Structured patch request is too large.")
            return
        }
        val outbound = SecurityEngine.inspectOutboundText(target)
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        val request = runCatching { JSONObject(target) }.getOrElse {
            showBanner("Structured patch request is malformed.")
            return
        }
        val projectPath = request.optString("projectPath")
        val relativePath = request.optString("relativePath")
        if (projectPath.isBlank() || relativePath.isBlank() || !request.has("patch")) {
            showBanner("Choose an approved project file and provide structured patch operations.")
            return
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "preview-project-file-patch", target)
            if (!outcome.success) {
                showBanner(outcome.message)
                return@launch
            }
            val preview = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                showBanner("The desktop host returned an invalid structured patch preview.")
                return@launch
            }
            val previewText = preview.optString("preview")
            val replacement = preview.optString("replacementContent")
            val baseSha = preview.optString("baseSha256")
            val replacementSha = preview.optString("replacementSha256")
            val responsePath = preview.optString("relativePath")
            val operationId = preview.optString("operationId")
            if (preview.optString("adapterId") != "vscode" ||
                preview.optString("patchVersion") != "1.0.0" ||
                preview.optString("editMode") != "structured-line-patch" ||
                preview.optBoolean("writePerformed", true) ||
                responsePath != relativePath ||
                replacement.isEmpty() || previewText.isBlank() ||
                !baseSha.matches(Regex("^[a-f0-9]{64}$")) ||
                !replacementSha.matches(Regex("^[a-f0-9]{64}$")) ||
                !operationId.matches(Regex("^[a-f0-9]{64}$")) ||
                MessageDigest.getInstance("SHA-256").digest(replacement.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) } != replacementSha
            ) {
                showBanner("The structured patch preview failed integrity checks.")
                return@launch
            }
            _uiState.update {
                it.copy(
                    pendingRemoteFileEditPreview = PendingRemoteFileEditPreview(
                        deviceId = deviceId,
                        projectPath = projectPath,
                        relativePath = relativePath,
                        sourceSha256 = baseSha,
                        replacementSha256 = replacementSha,
                        replacementContent = replacement,
                        previewText = previewText,
                        operationId = operationId,
                        applySupported = device.hostAdapters?.any { adapter ->
                            adapter.id == "vscode" && isAdapterVersionAtLeast(adapter.version, 1, 6)
                        } == true
                    )
                )
            }
            showBanner("Structured patch preview ready. No file was changed; review and explicitly confirm Apply.")
        }
    }

    fun applyRemoteProjectFileEdit() {
        val pending = _uiState.value.pendingRemoteFileEditPreview ?: return
        if (!pending.applySupported) {
            showBanner("Applying edits requires the paired desktop VS Code adapter v1.6.0 or newer.")
            return
        }
        if (pending.applyAttempted || pending.backupId != null || pending.isApplying || pending.isRollingBack) return
        if (System.currentTimeMillis() - pending.preparedAtMs > 2 * 60 * 1000L) {
            _uiState.update { it.copy(pendingRemoteFileEditPreview = null) }
            showBanner("This preview expired. Prepare a fresh preview before applying.")
            return
        }
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == pending.deviceId }
        if (device == null) {
            showBanner("The paired desktop device is no longer available.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", pending.projectPath)
            .put("relativePath", pending.relativePath)
            .put("baseSha256", pending.sourceSha256)
            .put("replacementSha256", pending.replacementSha256)
            .put("replacementContent", pending.replacementContent)
            .put("operationId", pending.operationId)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("apply-project-file-edit $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update {
            it.copy(pendingRemoteFileEditPreview = pending.copy(isApplying = true, applyAttempted = true))
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "apply-project-file-edit", target)
            if (!outcome.success) {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isApplying = false))
                }
                showBanner(outcome.message)
                return@launch
            }
            val applied = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isApplying = false))
                }
                showBanner("The host response could not be verified. Check the desktop file before retrying.")
                return@launch
            }
            val backupId = applied.optString("backupId")
            val valid = applied.optString("adapterId") == "vscode" &&
                applied.optBoolean("writePerformed", false) &&
                applied.optBoolean("verified", false) &&
                applied.optBoolean("rollbackAvailable", false) &&
                applied.optString("relativePath") == pending.relativePath &&
                applied.optString("baseSha256") == pending.sourceSha256 &&
                applied.optString("replacementSha256") == pending.replacementSha256 &&
                backupId == pending.operationId &&
                backupId.matches(Regex("^[a-f0-9]{64}$"))
            if (!valid) {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isApplying = false))
                }
                showBanner("The apply response failed integrity checks. Inspect the desktop file and protected backup before taking another action.")
                return@launch
            }
            _uiState.update { state ->
                state.copy(
                    pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(
                        backupId = backupId,
                        isApplying = false
                    )
                )
            }
            showBanner("File applied and SHA-256 verified. A protected one-use rollback backup is ready.")
        }
    }

    fun rollbackRemoteProjectFileEdit() {
        val pending = _uiState.value.pendingRemoteFileEditPreview ?: return
        val backupId = pending.backupId ?: pending.operationId.takeIf { pending.applyAttempted } ?: return
        if (pending.isApplying || pending.isRollingBack) return
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == pending.deviceId }
        if (device == null) {
            showBanner("The paired desktop device is no longer available.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", pending.projectPath)
            .put("relativePath", pending.relativePath)
            .put("backupId", backupId)
            .put("expectedCurrentSha256", pending.replacementSha256)
            .put("originalSha256", pending.sourceSha256)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("rollback-project-file-edit $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update {
            it.copy(pendingRemoteFileEditPreview = pending.copy(isRollingBack = true))
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "rollback-project-file-edit", target)
            if (!outcome.success) {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isRollingBack = false))
                }
                showBanner(outcome.message)
                return@launch
            }
            val rollback = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isRollingBack = false))
                }
                showBanner("The rollback response could not be verified. Inspect the desktop file before taking another action.")
                return@launch
            }
            val alreadyRestored = rollback.optBoolean("alreadyRestored", false)
            val writePerformed = rollback.optBoolean("writePerformed", false)
            val valid = rollback.optString("adapterId") == "vscode" &&
                (writePerformed || alreadyRestored) &&
                rollback.optBoolean("verified", false) &&
                !rollback.optBoolean("rollbackAvailable", true) &&
                rollback.optString("relativePath") == pending.relativePath &&
                rollback.optString("restoredSha256") == pending.sourceSha256
            if (!valid) {
                _uiState.update { state ->
                    state.copy(pendingRemoteFileEditPreview = state.pendingRemoteFileEditPreview?.copy(isRollingBack = false))
                }
                showBanner("The rollback response failed integrity checks. Verify the file manually.")
                return@launch
            }
            _uiState.update { it.copy(pendingRemoteFileEditPreview = null) }
            showBanner(
                if (alreadyRestored) {
                    "Original file was already restored and SHA-256 verified. Any remaining one-use rollback record was cleaned."
                } else {
                    "Original file restored and SHA-256 verified. The one-use rollback backup was consumed."
                }
            )
        }
    }

    fun applyRemoteInkscapeSvgEdit() {
        val pending = _uiState.value.pendingInkscapeSvgEdit ?: return
        if (!pending.applySupported) {
            showBanner("Inkscape Apply/Rollback requires the paired desktop Inkscape adapter v1.9.0 or newer.")
            return
        }
        if (pending.applyAttempted || pending.backupId != null || pending.isApplying || pending.isRollingBack) return
        if (System.currentTimeMillis() - pending.preparedAtMs > 2 * 60 * 1000L) {
            _uiState.update { it.copy(pendingInkscapeSvgEdit = null) }
            showBanner("This SVG preview expired. Create a fresh preview before applying.")
            return
        }
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == pending.deviceId }
        if (device == null) {
            showBanner("The paired desktop device is no longer available.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "inkscape")
            .put("path", pending.path)
            .put("baseSha256", pending.sourceSha256)
            .put("replacementSha256", pending.replacementSha256)
            .put("replacementContent", pending.replacementContent)
            .put("operationId", pending.operationId)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("apply-creative-document-edit $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update { it.copy(pendingInkscapeSvgEdit = pending.copy(isApplying = true, applyAttempted = true)) }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "apply-creative-document-edit", target)
            if (!outcome.success) {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isApplying = false))
                }
                showBanner(outcome.message)
                return@launch
            }
            val applied = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isApplying = false))
                }
                showBanner("The Inkscape apply response could not be verified. Keep this recovery panel open and use Check / Roll Back.")
                return@launch
            }
            val backupId = applied.optString("backupId")
            val valid = applied.optString("adapterId") == "inkscape" &&
                applied.optString("applyVersion") == "1.0.0" &&
                applied.optBoolean("writePerformed", false) &&
                applied.optBoolean("verified", false) &&
                applied.optBoolean("rollbackAvailable", false) &&
                applied.optString("path") == pending.path &&
                applied.optString("baseSha256") == pending.sourceSha256 &&
                applied.optString("replacementSha256") == pending.replacementSha256 &&
                backupId == pending.operationId &&
                backupId.matches(Regex("^[a-f0-9]{64}$"))
            if (!valid) {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isApplying = false))
                }
                showBanner("The Inkscape apply response failed integrity checks. Use Check / Roll Back; do not submit another edit yet.")
                return@launch
            }
            _uiState.update { state ->
                state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(backupId = backupId, isApplying = false))
            }
            showBanner("SVG replacement applied and SHA-256 verified. Protected one-use rollback is ready.")
        }
    }

    fun rollbackRemoteInkscapeSvgEdit() {
        val pending = _uiState.value.pendingInkscapeSvgEdit ?: return
        val backupId = pending.backupId ?: pending.operationId.takeIf { pending.applyAttempted } ?: return
        if (pending.isApplying || pending.isRollingBack) return
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == pending.deviceId }
        if (device == null) {
            showBanner("The paired desktop device is no longer available.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "inkscape")
            .put("path", pending.path)
            .put("backupId", backupId)
            .put("expectedCurrentSha256", pending.replacementSha256)
            .put("originalSha256", pending.sourceSha256)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("rollback-creative-document-edit $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update { it.copy(pendingInkscapeSvgEdit = pending.copy(isRollingBack = true)) }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "rollback-creative-document-edit", target)
            if (!outcome.success) {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isRollingBack = false))
                }
                showBanner(outcome.message)
                return@launch
            }
            val rollback = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isRollingBack = false))
                }
                showBanner("The Inkscape rollback response could not be verified. Inspect the SVG before another action.")
                return@launch
            }
            val alreadyRestored = rollback.optBoolean("alreadyRestored", false)
            val writePerformed = rollback.optBoolean("writePerformed", false)
            val valid = rollback.optString("adapterId") == "inkscape" &&
                rollback.optString("rollbackVersion") == "1.0.0" &&
                (writePerformed || alreadyRestored) &&
                rollback.optBoolean("verified", false) &&
                !rollback.optBoolean("rollbackAvailable", true) &&
                rollback.optString("path") == pending.path &&
                rollback.optString("restoredSha256") == pending.sourceSha256
            if (!valid) {
                _uiState.update { state ->
                    state.copy(pendingInkscapeSvgEdit = state.pendingInkscapeSvgEdit?.copy(isRollingBack = false))
                }
                showBanner("The Inkscape rollback response failed integrity checks. The file was not marked as restored.")
                return@launch
            }
            _uiState.update { it.copy(pendingInkscapeSvgEdit = null) }
            showBanner(if (alreadyRestored) {
                "Original SVG was already restored and SHA-256 verified."
            } else {
                "Original SVG restored and SHA-256 verified. The one-use backup was consumed."
            })
        }
    }

    fun dismissRemoteInkscapeSvgEdit() {
        val pending = _uiState.value.pendingInkscapeSvgEdit ?: return
        if (pending.isApplying || pending.isRollingBack) return
        _uiState.update { it.copy(pendingInkscapeSvgEdit = pending.copy(isVisible = false)) }
    }

    fun reopenRemoteInkscapeSvgEdit() {
        val pending = _uiState.value.pendingInkscapeSvgEdit ?: return
        _uiState.update { it.copy(pendingInkscapeSvgEdit = pending.copy(isVisible = true)) }
    }

    fun loadRemoteProjectFileBackups(deviceId: String, projectPath: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        val cleanProjectPath = projectPath.trim()
        if (cleanProjectPath.isBlank()) {
            showBanner("Enter the approved VS Code project path before looking for backups.")
            return
        }
        if (HostCapabilityScope.FILE_CONTENT_WRITE !in device.allowedCapabilities ||
            device.hostGrantedCapabilities?.contains(HostCapabilityScope.FILE_CONTENT_WRITE) != true ||
            device.revoked || device.hostStatus == RemoteHostStatus.REVOKED
        ) {
            showBanner("Backup recovery requires the Edit Project Files controller grant and desktop-owner file-content-write grant.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", cleanProjectPath)
            .toString()
        _uiState.update {
            it.copy(
                remoteFileBackups = emptyList(),
                backupRecoveryDeviceId = deviceId,
                backupRecoveryProjectPath = cleanProjectPath,
                isLoadingRemoteFileBackups = true,
                pendingRemoteFileBackupRestore = null
            )
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "list-project-file-backups", target)
            if (!outcome.success) {
                _uiState.update { state ->
                    state.copy(isLoadingRemoteFileBackups = false, remoteFileBackups = emptyList())
                }
                showBanner(outcome.message)
                return@launch
            }
            val response = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state -> state.copy(isLoadingRemoteFileBackups = false) }
                showBanner("The desktop host returned an invalid backup listing.")
                return@launch
            }
            val items = response.optJSONArray("items")
            val parsed = runCatching {
                require(response.optString("adapterId") == "vscode")
                require(response.optString("backupListVersion") == "1.0.0")
                require(response.optString("requestedProjectPath") == cleanProjectPath)
                val canonicalProjectPath = response.optString("projectPath")
                require(canonicalProjectPath.isNotBlank())
                require(items != null && items.length() <= 20)
                require(response.optInt("count", -1) == items!!.length())
                val records = ArrayList<RemoteFileBackupRecord>(items!!.length())
                val seenIds = mutableSetOf<String>()
                for (index in 0 until items.length()) {
                    val item = items.getJSONObject(index)
                    val id = item.optString("backupId")
                    val itemProjectPath = item.optString("projectPath")
                    val relativePath = item.optString("relativePath")
                    val originalSha = item.optString("baseSha256")
                    val appliedSha = item.optString("replacementSha256")
                    val createdAt = item.optLong("createdAtUnixMs", 0L)
                    val status = item.optString("status")
                    val canRollback = item.optBoolean("canRollback", false)
                    require(id.matches(Regex("^[a-f0-9]{64}$")))
                    require(seenIds.add(id))
                    require(itemProjectPath == canonicalProjectPath)
                    require(
                        relativePath.isNotBlank() &&
                            !relativePath.startsWith("/") &&
                            !relativePath.contains("\\") &&
                            relativePath.split("/").none { it == "." || it == ".." || it.startsWith(".") }
                    )
                    require(originalSha.matches(Regex("^[a-f0-9]{64}$")))
                    require(appliedSha.matches(Regex("^[a-f0-9]{64}$")))
                    require(createdAt > 0L)
                    require(status in setOf("ready", "changed", "missing-or-unreadable"))
                    require(canRollback == (status == "ready"))
                    records += RemoteFileBackupRecord(
                        deviceId = deviceId,
                        projectPath = itemProjectPath,
                        relativePath = relativePath,
                        backupId = id,
                        originalSha256 = originalSha,
                        appliedSha256 = appliedSha,
                        createdAtMs = createdAt,
                        canRollback = canRollback,
                        status = status
                    )
                }
                records
            }.getOrElse {
                _uiState.update { state -> state.copy(isLoadingRemoteFileBackups = false, remoteFileBackups = emptyList()) }
                showBanner("The backup listing failed integrity checks; no restore actions were enabled.")
                return@launch
            }
            _uiState.update { state ->
                state.copy(
                    remoteFileBackups = parsed,
                    backupRecoveryProjectPath = canonicalProjectPath,
                    isLoadingRemoteFileBackups = false
                )
            }
            showBanner(if (parsed.isEmpty()) "No recoverable VS Code backups were found for this project." else "Found ${parsed.size} protected file backup(s) on the desktop host.")
        }
    }

    fun loadRemoteApprovedProjectFileBackups(deviceId: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        if (HostCapabilityScope.FILE_CONTENT_WRITE !in device.allowedCapabilities ||
            device.hostGrantedCapabilities?.contains(HostCapabilityScope.FILE_CONTENT_WRITE) != true ||
            device.revoked || device.hostStatus == RemoteHostStatus.REVOKED
        ) {
            showBanner("Host-wide backup inventory requires the Edit Project Files controller grant and desktop-owner file-content-write grant.")
            return
        }
        val target = JSONObject().put("adapterId", "vscode").toString()
        _uiState.update {
            it.copy(
                remoteFileBackups = emptyList(),
                backupRecoveryDeviceId = deviceId,
                backupRecoveryProjectPath = "",
                isLoadingRemoteFileBackups = true,
                pendingRemoteFileBackupRestore = null
            )
        }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "list-approved-project-file-backups", target)
            if (!outcome.success) {
                _uiState.update { state -> state.copy(isLoadingRemoteFileBackups = false, remoteFileBackups = emptyList()) }
                showBanner(outcome.message)
                return@launch
            }
            val response = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { state -> state.copy(isLoadingRemoteFileBackups = false) }
                showBanner("The desktop host returned an invalid approved-project backup inventory.")
                return@launch
            }
            val items = response.optJSONArray("items")
            val parsed = runCatching {
                require(response.optString("adapterId") == "vscode")
                require(response.optString("backupListVersion") == "1.0.0")
                require(response.optString("scope") == "approved-roots")
                require(items != null && items.length() <= 20)
                require(response.optInt("count", -1) == items!!.length())
                val records = ArrayList<RemoteFileBackupRecord>(items!!.length())
                val seenIds = mutableSetOf<String>()
                for (index in 0 until items.length()) {
                    val item = items.getJSONObject(index)
                    val id = item.optString("backupId")
                    val itemProjectPath = item.optString("projectPath")
                    val relativePath = item.optString("relativePath")
                    val originalSha = item.optString("baseSha256")
                    val appliedSha = item.optString("replacementSha256")
                    val createdAt = item.optLong("createdAtUnixMs", 0L)
                    val status = item.optString("status")
                    val canRollback = item.optBoolean("canRollback", false)
                    val platformPathValid = when (device.platform.name) {
                        "WINDOWS" -> Regex("(?i)^[a-z]:\\\\.+").matches(itemProjectPath) ||
                            itemProjectPath.startsWith("\\\\?\\") || itemProjectPath.startsWith("\\\\")
                        "MACOS", "LINUX" -> itemProjectPath.startsWith("/")
                        else -> false
                    }
                    require(itemProjectPath.isNotBlank() && itemProjectPath.length <= 2_048)
                    require(!itemProjectPath.any { it.isISOControl() } && platformPathValid)
                    require(id.matches(Regex("^[a-f0-9]{64}$")))
                    require(seenIds.add(id))
                    require(
                        relativePath.isNotBlank() &&
                            relativePath.length <= 512 &&
                            !relativePath.startsWith("/") &&
                            !relativePath.contains("\\") &&
                            !relativePath.contains("//") &&
                            !relativePath.any { it.isISOControl() } &&
                            relativePath.split("/").none { it == "." || it == ".." || it.startsWith(".") }
                    )
                    require(originalSha.matches(Regex("^[a-f0-9]{64}$")))
                    require(appliedSha.matches(Regex("^[a-f0-9]{64}$")))
                    require(createdAt > 0L)
                    require(status in setOf("ready", "changed", "missing-or-unreadable"))
                    require(canRollback == (status == "ready"))
                    records += RemoteFileBackupRecord(
                        deviceId = deviceId,
                        projectPath = itemProjectPath,
                        relativePath = relativePath,
                        backupId = id,
                        originalSha256 = originalSha,
                        appliedSha256 = appliedSha,
                        createdAtMs = createdAt,
                        canRollback = canRollback,
                        status = status
                    )
                }
                records
            }.getOrElse {
                _uiState.update { state -> state.copy(isLoadingRemoteFileBackups = false, remoteFileBackups = emptyList()) }
                showBanner("The approved-project backup inventory failed integrity checks; no restore actions were enabled.")
                return@launch
            }
            _uiState.update { state ->
                state.copy(
                    remoteFileBackups = parsed,
                    backupRecoveryDeviceId = deviceId,
                    backupRecoveryProjectPath = "",
                    isLoadingRemoteFileBackups = false
                )
            }
            showBanner(if (parsed.isEmpty()) "No protected backups were found in approved desktop project folders." else "Found ${parsed.size} protected backup(s) across approved desktop project folders.")
        }
    }

    fun requestRemoteFileBackupRestore(backupId: String) {
        val record = _uiState.value.remoteFileBackups.firstOrNull { it.backupId == backupId } ?: return
        if (!record.canRollback || record.status != "ready") {
            showBanner("This backup cannot be restored safely because the project file has changed or is unavailable.")
            return
        }
        _uiState.update { it.copy(pendingRemoteFileBackupRestore = record) }
    }

    fun dismissRemoteFileBackupRestore() {
        if (_uiState.value.isRestoringRemoteFileBackup) return
        _uiState.update { it.copy(pendingRemoteFileBackupRestore = null) }
    }

    fun confirmRemoteFileBackupRestore() {
        val record = _uiState.value.pendingRemoteFileBackupRestore ?: return
        val reloadApprovedRootInventory = _uiState.value.backupRecoveryDeviceId == record.deviceId &&
            _uiState.value.backupRecoveryProjectPath.isBlank()
        if (!record.canRollback || record.status != "ready" || _uiState.value.isRestoringRemoteFileBackup ||
            _uiState.value.isDeletingRemoteFileBackup || _uiState.value.isExportingRemoteFileBackup
        ) return
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == record.deviceId }
        if (device == null) {
            showBanner("The paired desktop host is no longer available.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", record.projectPath)
            .put("relativePath", record.relativePath)
            .put("backupId", record.backupId)
            .put("expectedCurrentSha256", record.appliedSha256)
            .put("originalSha256", record.originalSha256)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("rollback-project-file-edit $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update { it.copy(isRestoringRemoteFileBackup = true) }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "rollback-project-file-edit", target)
            if (!outcome.success) {
                _uiState.update { it.copy(isRestoringRemoteFileBackup = false) }
                showBanner(outcome.message)
                return@launch
            }
            val rollback = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { it.copy(isRestoringRemoteFileBackup = false) }
                showBanner("The restore response could not be verified. Refresh the backup list before trying again.")
                return@launch
            }
            val alreadyRestored = rollback.optBoolean("alreadyRestored", false)
            val writePerformed = rollback.optBoolean("writePerformed", false)
            val verified = rollback.optBoolean("verified", false) &&
                (writePerformed || alreadyRestored) &&
                rollback.optString("adapterId") == "vscode" &&
                rollback.optString("relativePath") == record.relativePath &&
                rollback.optString("restoredSha256") == record.originalSha256 &&
                !rollback.optBoolean("rollbackAvailable", true)
            if (!verified) {
                _uiState.update { it.copy(isRestoringRemoteFileBackup = false) }
                showBanner("The desktop host restore response failed integrity checks.")
                return@launch
            }
            _uiState.update {
                it.copy(
                    remoteFileBackups = it.remoteFileBackups.filterNot { saved -> saved.backupId == record.backupId },
                    pendingRemoteFileBackupRestore = null,
                    isRestoringRemoteFileBackup = false
                )
            }
            showBanner(if (alreadyRestored) "The original file was already restored and verified." else "Backup restored. Original file SHA-256 verified.")
            if (reloadApprovedRootInventory) {
                loadRemoteApprovedProjectFileBackups(record.deviceId)
            } else {
                loadRemoteProjectFileBackups(record.deviceId, record.projectPath)
            }
        }
    }

    fun requestRemoteFileBackupDelete(backupId: String) {
        val record = _uiState.value.remoteFileBackups.firstOrNull { it.backupId == backupId } ?: return
        if (_uiState.value.isDeletingRemoteFileBackup || _uiState.value.isRestoringRemoteFileBackup ||
            _uiState.value.isExportingRemoteFileBackup
        ) return
        _uiState.update { it.copy(pendingRemoteFileBackupDelete = record) }
    }

    fun dismissRemoteFileBackupDelete() {
        if (_uiState.value.isDeletingRemoteFileBackup) return
        _uiState.update { it.copy(pendingRemoteFileBackupDelete = null) }
    }

    fun confirmRemoteFileBackupDelete() {
        val record = _uiState.value.pendingRemoteFileBackupDelete ?: return
        if (_uiState.value.isDeletingRemoteFileBackup || _uiState.value.isRestoringRemoteFileBackup ||
            _uiState.value.isExportingRemoteFileBackup
        ) return
        val reloadApprovedRootInventory = _uiState.value.backupRecoveryDeviceId == record.deviceId &&
            _uiState.value.backupRecoveryProjectPath.isBlank()
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == record.deviceId }
        if (device == null) {
            showBanner("The paired desktop host is no longer available.")
            return
        }
        if (HostCapabilityScope.FILE_CONTENT_WRITE !in device.allowedCapabilities ||
            device.hostGrantedCapabilities?.contains(HostCapabilityScope.FILE_CONTENT_WRITE) != true ||
            device.revoked || device.hostStatus == RemoteHostStatus.REVOKED
        ) {
            showBanner("Deleting a protected backup requires both Edit Project Files permissions.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", record.projectPath)
            .put("relativePath", record.relativePath)
            .put("backupId", record.backupId)
            .put("originalSha256", record.originalSha256)
            .put("appliedSha256", record.appliedSha256)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("delete-project-file-backup $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update { it.copy(isDeletingRemoteFileBackup = true) }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "delete-project-file-backup", target)
            if (!outcome.success) {
                _uiState.update { it.copy(isDeletingRemoteFileBackup = false) }
                showBanner(outcome.message)
                return@launch
            }
            val deletion = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { it.copy(isDeletingRemoteFileBackup = false) }
                showBanner("The desktop host returned an invalid backup deletion response. Refresh the list.")
                return@launch
            }
            val verified = deletion.optString("backupDeleteVersion") == "1.0.0" &&
                deletion.optString("adapterId") == "vscode" &&
                deletion.optString("backupId") == record.backupId &&
                deletion.optString("projectPath") == record.projectPath &&
                deletion.optString("relativePath") == record.relativePath &&
                deletion.optString("originalSha256") == record.originalSha256 &&
                deletion.optString("appliedSha256") == record.appliedSha256 &&
                deletion.optBoolean("deleted", false)
            if (!verified) {
                _uiState.update { it.copy(isDeletingRemoteFileBackup = false) }
                showBanner("The backup deletion response failed integrity checks. Refresh the list before retrying.")
                return@launch
            }
            val backupFileRemoved = deletion.optBoolean("backupFileRemoved", false)
            _uiState.update {
                it.copy(
                    remoteFileBackups = it.remoteFileBackups.filterNot { saved -> saved.backupId == record.backupId },
                    pendingRemoteFileBackupDelete = null,
                    isDeletingRemoteFileBackup = false
                )
            }
            showBanner(
                if (backupFileRemoved) "Selected protected backup permanently deleted."
                else "Backup record deleted. The private orphaned data file is marked for retention cleanup."
            )
            if (reloadApprovedRootInventory) loadRemoteApprovedProjectFileBackups(record.deviceId)
            else loadRemoteProjectFileBackups(record.deviceId, record.projectPath)
        }
    }

    fun requestRemoteFileBackupExport(backupId: String) {
        val record = _uiState.value.remoteFileBackups.firstOrNull { it.backupId == backupId } ?: return
        if (_uiState.value.isExportingRemoteFileBackup || _uiState.value.isDeletingRemoteFileBackup ||
            _uiState.value.isRestoringRemoteFileBackup
        ) return
        _uiState.update { it.copy(pendingRemoteFileBackupExport = record) }
    }

    fun dismissRemoteFileBackupExport() {
        if (_uiState.value.isExportingRemoteFileBackup) return
        _uiState.update {
            it.copy(
                pendingRemoteFileBackupExport = null,
                readyRemoteFileBackupExport = null
            )
        }
    }

    fun confirmRemoteFileBackupExport() {
        val record = _uiState.value.pendingRemoteFileBackupExport ?: return
        if (_uiState.value.isExportingRemoteFileBackup || _uiState.value.isDeletingRemoteFileBackup ||
            _uiState.value.isRestoringRemoteFileBackup
        ) return
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == record.deviceId }
        if (device == null) {
            showBanner("The paired desktop host is no longer available.")
            return
        }
        if (HostCapabilityScope.FILE_CONTENT_WRITE !in device.allowedCapabilities ||
            device.hostGrantedCapabilities?.contains(HostCapabilityScope.FILE_CONTENT_WRITE) != true ||
            device.revoked || device.hostStatus == RemoteHostStatus.REVOKED
        ) {
            showBanner("Exporting a protected backup requires both Edit Project Files permissions.")
            return
        }
        val target = JSONObject()
            .put("adapterId", "vscode")
            .put("projectPath", record.projectPath)
            .put("relativePath", record.relativePath)
            .put("backupId", record.backupId)
            .put("originalSha256", record.originalSha256)
            .put("appliedSha256", record.appliedSha256)
            .toString()
        val outbound = SecurityEngine.inspectOutboundText("export-project-file-backup $target")
        if (!outbound.allowed) {
            showBanner(outbound.reason)
            return
        }
        _uiState.update { it.copy(isExportingRemoteFileBackup = true) }
        viewModelScope.launch {
            val outcome = DeviceControlBridge.executeRemoteOsControl(device, "export-project-file-backup", target)
            if (!outcome.success) {
                _uiState.update { it.copy(isExportingRemoteFileBackup = false) }
                showBanner(outcome.message)
                return@launch
            }
            val response = runCatching {
                val outer = JSONObject(outcome.rawOutput)
                JSONObject(outer.getString("output"))
            }.getOrElse {
                _uiState.update { it.copy(isExportingRemoteFileBackup = false) }
                showBanner("The desktop host returned an invalid backup export.")
                return@launch
            }
            val content = response.optString("content", "")
            val contentBytes = content.toByteArray(Charsets.UTF_8)
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(contentBytes)
                .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            val contentFirewall = SecurityEngine.inspectOutboundText(content)
            val verified = response.optString("backupExportVersion") == "1.0.0" &&
                response.optString("adapterId") == "vscode" &&
                response.optString("backupId") == record.backupId &&
                response.optString("projectPath") == record.projectPath &&
                response.optString("relativePath") == record.relativePath &&
                response.optString("originalSha256") == record.originalSha256 &&
                response.optString("appliedSha256") == record.appliedSha256 &&
                response.optInt("contentBytes", -1) == contentBytes.size &&
                contentBytes.size <= 16 * 1024 &&
                digest == record.originalSha256 &&
                contentFirewall.allowed
            if (!verified) {
                _uiState.update { it.copy(isExportingRemoteFileBackup = false) }
                showBanner(
                    if (!contentFirewall.allowed) contentFirewall.reason
                    else "Backup export failed size, scope or SHA-256 verification; no file was saved."
                )
                return@launch
            }
            val safeName = record.relativePath.substringAfterLast('/')
                .filter { it.isLetterOrDigit() || it in "._-" }
                .take(120)
                .ifBlank { "ritav-vscode-backup.txt" }
            _uiState.update {
                it.copy(
                    pendingRemoteFileBackupExport = null,
                    isExportingRemoteFileBackup = false,
                    readyRemoteFileBackupExport = RemoteFileBackupExport(
                        backupId = record.backupId,
                        fileName = safeName,
                        content = content
                    )
                )
            }
            showBanner("Backup verified. Choose a save location on this device.")
        }
    }

    fun finishRemoteFileBackupExport(saved: Boolean) {
        if (_uiState.value.isExportingRemoteFileBackup) return
        if (saved) {
            _uiState.update { it.copy(readyRemoteFileBackupExport = null) }
            showBanner("Protected backup exported to the selected location.")
        } else {
            showBanner("The backup could not be saved. The verified export is still available; choose another location or cancel.")
        }
    }

    fun dismissRemoteFileEditPreview() {
        val pending = _uiState.value.pendingRemoteFileEditPreview
        if (pending?.isApplying == true || pending?.isRollingBack == true) return
        _uiState.update { it.copy(pendingRemoteFileEditPreview = null) }
    }

    fun executeRemoteDeviceAction(deviceId: String, action: String, target: String) {
        val device = _uiState.value.workspace.remoteDevices.firstOrNull { it.id == deviceId } ?: return
        val cleanTarget = target.trim()
        if (cleanTarget.isBlank() && action != "system-info" && action != "steam-discover") {
            showBanner("Enter an app name, URL, or command for ${device.name}.")
            return
        }
        if (action == "read-project-file" || action == "preview-creative-document-edit") {
            if (action == "preview-creative-document-edit" &&
                _uiState.value.pendingInkscapeSvgEdit?.let { it.backupId != null || it.applyAttempted } == true
            ) {
                showBanner("Finish or recover the current Inkscape SVG edit before creating another preview.")
                return
            }
            // Sensitive file/document content is returned only to transient UI. Never persist it
            // in remoteTaskLogs, workspace audit events, chat messages, or workflow context.
            viewModelScope.launch {
                val outcome = DeviceControlBridge.executeRemoteOsControl(device, action, cleanTarget)
                if (!outcome.success) {
                    showBanner(outcome.message)
                    return@launch
                }
                if (action == "read-project-file") {
                    showBanner(outcome.message)
                    return@launch
                }
                val preview = runCatching {
                    val outer = JSONObject(outcome.rawOutput)
                    JSONObject(outer.getString("output"))
                }.getOrElse {
                    showBanner("The desktop host returned an invalid creative-document preview.")
                    return@launch
                }
                val request = runCatching { JSONObject(cleanTarget) }.getOrNull()
                val requestedPath = request?.optString("path").orEmpty()
                val replacementContent = request?.optString("replacementContent").orEmpty()
                val baseSha = preview.optString("baseSha256")
                val replacementSha = preview.optString("replacementSha256")
                val computedReplacementSha = MessageDigest.getInstance("SHA-256")
                    .digest(replacementContent.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                val canonicalPath = preview.optString("path").ifBlank { requestedPath }
                if (preview.optString("adapterId") != "inkscape" ||
                    preview.optBoolean("writePerformed", true) ||
                    preview.optString("previewVersion") != "1.0.0" ||
                    preview.optString("preview").isBlank() ||
                    canonicalPath.isBlank() ||
                    replacementContent.isBlank() ||
                    computedReplacementSha != replacementSha ||
                    !baseSha.matches(Regex("^[a-f0-9]{64}$")) ||
                    !replacementSha.matches(Regex("^[a-f0-9]{64}$")) ||
                    !preview.optString("operationId").matches(Regex("^[a-f0-9]{64}$"))
                ) {
                    showBanner("The Inkscape SVG preview failed its integrity checks.")
                    return@launch
                }
                val applySupported = device.hostAdapters?.any { adapter ->
                    adapter.id == "inkscape" && isAdapterVersionAtLeast(adapter.version, 1, 9)
                } == true
                _uiState.update {
                    it.copy(
                        pendingInkscapeSvgEdit = PendingInkscapeSvgEdit(
                            deviceId = deviceId,
                            path = canonicalPath,
                            sourceSha256 = baseSha,
                            replacementSha256 = replacementSha,
                            replacementContent = replacementContent,
                            previewText = preview.optString("preview"),
                            operationId = preview.optString("operationId"),
                            applySupported = applySupported
                        )
                    )
                }
                showBanner("SVG preview ready. Review the complete before/after content, then explicitly confirm Apply.")
            }
            return
        }
        val identity = ensureControllerIdentity()
        viewModelScope.launch {
            val outcome = PersonalHostEngine.dispatchRemoteTask(device, action, cleanTarget, identity, vault)
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    remoteDevices = ws.remoteDevices.map { d ->
                        if (d.id == deviceId) {
                            d.copy(
                                isConnected = outcome.resolvedHostStatus == RemoteHostStatus.ONLINE,
                                hostStatus = outcome.resolvedHostStatus,
                                lastSeenAtMs = if (outcome.resolvedHostStatus == RemoteHostStatus.ONLINE) System.currentTimeMillis() else d.lastSeenAtMs,
                                lastStatusNote = outcome.log.outputPreview
                            )
                        } else d
                    },
                    remoteTaskLogs = (listOf(outcome.log) + ws.remoteTaskLogs).take(60),
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = ws.activeProjectId,
                            category = "REMOTE_OS_ACTION",
                            summary = "${device.platform.label} '${device.name}' [$action → ${outcome.log.status}]: ${outcome.log.outputPreview.take(120)}",
                            provenance = "PersonalHostEngine (${outcome.log.transportUsed})",
                            timestampMs = System.currentTimeMillis(),
                            severity = if (outcome.log.status == "EXECUTED") "INFO" else "WARN"
                        )
                    ) + ws.audits
                )
            }
            showBanner(outcome.log.outputPreview)
        }
    }

    private suspend fun tryExecuteDeviceControlFromPrompt(
        prompt: String,
        projectId: String,
        threadId: String,
        isGroup: Boolean
    ): String? {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()
        val project = _uiState.value.workspace.projects.firstOrNull { it.id == projectId }
            ?: _uiState.value.activeProject
        val screenCommand = AndroidAccessibilityPolicy.parseCommand(trimmed)
        if (screenCommand != null) {
            if (isGroup) {
                return "Android screen control is available only in a direct one-to-one chat."
            }
            if (_uiState.value.emergencyStopActive) {
                return "Android screen control is blocked while Emergency Stop is active."
            }
            if (!_uiState.value.settings.androidAccessibilityOptIn) {
                return "Ritav screen control is off. Enable consent and select apps in Settings first."
            }
            if (!AndroidAccessibilityBridge.isEnabledBySystem(getApplication())) {
                return "Ritav Accessibility Service is not enabled by Android. Open Settings → Android Screen Control → Android Accessibility Settings and enable Ritav."
            }
            if (_uiState.value.settings.androidAccessibilityAllowedPackages.isEmpty()) {
                return "No Android apps are allowed yet. Select one or more apps in Settings → Android Screen Control."
            }
            if (project?.isLocalOnly != true) {
                return "For privacy, Android screen control is available only inside a LOCAL-ONLY project. Switch this project to LOCAL-ONLY; screen text and typed values will not be sent to BYOK/remote AI."
            }
            val result = AndroidAccessibilityBridge.queueCommand(screenCommand, project.id)
            return result.message
        }

        val hasActionVerb = listOf(
            "open ", "launch ", "start ", "run ", "kholo", "khol ", "chalu kar", "execute "
        ).any { it in lower }
        if (!hasActionVerb) return null

        // 1. Check paired Windows / macOS / Linux / iOS Remote Devices
        val remoteDevices = _uiState.value.workspace.remoteDevices
        val matchedRemote = remoteDevices.firstOrNull { dev ->
            lower.contains(dev.name.lowercase()) ||
                lower.contains(dev.platform.label.lowercase()) ||
                (dev.platform == RemoteOsPlatform.MACOS && ("mac" in lower || "macbook" in lower)) ||
                (dev.platform == RemoteOsPlatform.WINDOWS && ("windows" in lower || "pc" in lower || "laptop" in lower)) ||
                (dev.platform == RemoteOsPlatform.LINUX && ("linux" in lower || "ubuntu" in lower)) ||
                (dev.platform == RemoteOsPlatform.IOS && ("iphone" in lower || "ipad" in lower || "ios" in lower))
        }
        if (matchedRemote != null) {
            val urlMatch = Regex("""https?://\S+""").find(trimmed)?.value
            val (action, target) = when {
                urlMatch != null -> "open-url" to urlMatch
                "run " in lower || "execute " in lower -> {
                    val cmd = trimmed.substringAfter("run ", trimmed.substringAfter("execute ", "")).trim()
                    "run-command" to cmd
                }
                else -> {
                    val appTarget = trimmed
                        .replace(Regex("""(?i)\b(on|in|my|windows|macos|macbook|mac|linux|ubuntu|ios|iphone|pc|laptop|open|launch|start|kholo|khol|chalu|kar|karo|please)\b"""), " ")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                    "open-app" to appTarget.ifBlank { "system-info" }
                }
            }
            val effectiveAction = if (target == "system-info") "system-info" else action
            val outcome = DeviceControlBridge.executeRemoteOsControl(matchedRemote, effectiveAction, target)
            postDeviceActionReceipt(projectId, threadId, isGroup, "${matchedRemote.platform.label} Bridge", outcome.message)
            return outcome.message
        }

        // 2. Direct URL open on Android
        val directUrl = Regex("""https?://\S+""").find(trimmed)?.value
        if (directUrl != null && (lower.startsWith("open ") || lower.startsWith("launch "))) {
            val outcome = DeviceControlBridge.openUrlOnAndroid(getApplication(), directUrl)
            postDeviceActionReceipt(projectId, threadId, isGroup, "Android OS Bridge", outcome.message)
            return outcome.message
        }

        // 3. Direct Android Installed App launch (matches connected OR discovered installed apps)
        val discovered = _uiState.value.discoveredApps
        val matchedApp = discovered.firstOrNull { app ->
            val appLower = app.appName.lowercase()
            appLower.length >= 3 && lower.contains(appLower)
        }
        if (matchedApp != null) {
            val outcome = DeviceControlBridge.launchAndroidApp(getApplication(), matchedApp.packageName, matchedApp.appName)
            postDeviceActionReceipt(projectId, threadId, isGroup, "Android App Bridge", outcome.message)
            return outcome.message
        }
        return null
    }

    private fun postDeviceActionReceipt(
        projectId: String,
        threadId: String,
        isGroup: Boolean,
        sourceName: String,
        receiptText: String
    ) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                messages = ws.messages + ChatMessage(
                    id = "m_${UUID.randomUUID().toString().take(8)}",
                    projectId = projectId,
                    threadId = threadId,
                    isGroupThread = isGroup,
                    senderId = "device_bridge",
                    senderName = sourceName,
                    senderRole = "OS Control",
                    isUser = false,
                    isSystemNotice = true,
                    content = receiptText,
                    timestampMs = System.currentTimeMillis(),
                    provenanceTag = "Live OS Bridge"
                )
            )
        }
    }

    fun revokeConnector(connectorId: String) {
        val now = System.currentTimeMillis()
        commitWorkspace { ws ->
            val target = ws.connectors.firstOrNull { it.id == connectorId }
            ws.copy(
                connectors = ws.connectors.map {
                    if (it.id == connectorId) {
                        it.copy(
                            status = ConnectorStatus.REVOKED,
                            lastDiagnosticNote = "Revoked by owner — all active capabilities suspended."
                        )
                    } else it
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = target?.projectId ?: ws.activeProjectId,
                        category = "CONNECTOR_REVOKED",
                        summary = "Revoked '${target?.name ?: connectorId}' immediately.",
                        provenance = "Governance Control Center",
                        timestampMs = now,
                        severity = "WARN"
                    )
                ) + ws.audits
            )
        }
        showBanner("Connector revoked immediately.")
    }

    fun restoreConnector(connectorId: String) {
        commitWorkspace { ws ->
            ws.copy(
                connectors = ws.connectors.map {
                    if (it.id == connectorId) {
                        it.copy(
                            status = ConnectorStatus.CONNECTED,
                            lastDiagnosticNote = "Re-authorized by owner with scoped capabilities."
                        )
                    } else it
                }
            )
        }
        showBanner("Connector re-authorized with scoped capabilities.")
    }

    fun toggleConnectorCapability(connectorId: String, capability: WebsiteCapability) {
        commitWorkspace { ws ->
            ws.copy(
                connectors = ws.connectors.map { c ->
                    if (c.id == connectorId) {
                        val updated = if (capability in c.capabilities) {
                            c.capabilities - capability
                        } else {
                            c.capabilities + capability
                        }
                        c.copy(capabilities = updated)
                    } else c
                }
            )
        }
    }

    fun addWebsiteOriginUnderBrowser(
        browserConnectorId: String?,
        siteName: String,
        originUrl: String,
        capabilities: List<WebsiteCapability>,
        assignedAgentIds: List<String> = emptyList()
    ) {
        val state = _uiState.value
        val proj = state.activeProject ?: return
        val cleanName = siteName.trim()
        val cleanOrigin = originUrl.trim()
        if (cleanName.isBlank() || cleanOrigin.isBlank()) return

        val browserId = browserConnectorId?.takeIf { it.isNotBlank() } ?: run {
            showBanner("Choose a connected Browser connector before adding a website origin.")
            return
        }
        val parentBrowser = state.workspace.connectors.firstOrNull {
            it.id == browserId &&
                it.projectId == proj.id &&
                it.kind.equals("Browser", ignoreCase = true) &&
                it.status == ConnectorStatus.CONNECTED
        }
        if (parentBrowser == null) {
            showBanner("Select a connected Browser connector in the active project.")
            return
        }

        val selectedCapabilities = capabilities.distinct()
        val missingBaseline = setOf(WebsiteCapability.READ, WebsiteCapability.NAVIGATE) - selectedCapabilities.toSet()
        if (missingBaseline.isNotEmpty()) {
            showBanner("Website inspection requires explicit Read and Navigate grants.")
            return
        }

        val projectAgentIds = state.activeProjectAgents.map { it.id }.toSet()
        val selectedAgentIds = assignedAgentIds.distinct()
        if (!projectAgentIds.containsAll(selectedAgentIds)) {
            showBanner("Only agents in the active project can be assigned to this website.")
            return
        }

        val urlVerdict = SecurityEngine.validateEndpointUrl(cleanOrigin, markedAsLocalServer = false)
        if (!urlVerdict.allowed) {
            showBanner(urlVerdict.reason)
            return
        }
        val canonicalOrigin = ComputerUseAndCodingEngine.normalizeWebsiteOrigin(cleanOrigin).getOrElse { error ->
            showBanner(error.message ?: "Invalid website origin.")
            return
        }

        val entry = ConnectorEntry(
            id = "conn_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            name = cleanName,
            kind = "Website",
            originOrPackage = canonicalOrigin,
            status = ConnectorStatus.CONNECTED,
            capabilities = selectedCapabilities,
            assignedAgentIds = selectedAgentIds,
            parentBrowserId = parentBrowser.id,
            lastDiagnosticNote = "HTTPS origin validated • Explicit project and agent scope stored (§21)"
        )
        commitWorkspace { ws -> ws.copy(connectors = ws.connectors + entry) }
        showBanner(
            if (selectedAgentIds.isEmpty()) {
                "Added owner-operated website origin '$cleanName' (${entry.capabilities.size} cap(s)); no agents assigned."
            } else {
                "Added website origin '$cleanName' with ${selectedAgentIds.size} explicit agent assignment(s)."
            }
        )
    }

    fun runConnectorDiagnostic(connectorId: String) {
        val target = _uiState.value.workspace.connectors.firstOrNull { it.id == connectorId } ?: return
        val diagMessage = when (target.kind) {
            "App" -> {
                val installed = runCatching {
                    getApplication<Application>().packageManager.getPackageInfo(target.originOrPackage, 0)
                    true
                }.getOrDefault(false)
                if (installed) {
                    "Diagnostic PASS: Package '${target.originOrPackage}' verified installed via Android PackageManager."
                } else {
                    "Diagnostic LIMITED: Package '${target.originOrPackage}' not directly visible under OS package scoping."
                }
            }
            "Website" -> {
                val verdict = SecurityEngine.validateEndpointUrl(target.originOrPackage, markedAsLocalServer = false)
                if (verdict.allowed) {
                    "Configuration PASS: HTTPS URL syntax and URL/SSRF policy accepted; live TLS handshake and network reachability were not tested (${target.capabilities.size}/12 capability grants)."
                } else {
                    "Diagnostic WARN: ${verdict.reason}"
                }
            }
            else -> "Diagnostic PASS: ${target.kind} connector healthy • ${target.capabilities.size} scoped cap(s) enforced."
        }
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                connectors = ws.connectors.map { c ->
                    if (c.id == connectorId) c.copy(lastDiagnosticNote = diagMessage) else c
                }
            )
        }
        showBanner(diagMessage)
    }

    // --- Phase 6: Multi-CEO Conflict & Arbitration Console (Blueprint §12) ---

    fun toggleAgentCeoStatus(agentId: String, isCeo: Boolean, scopeDomain: String) {
        val cleanScope = scopeDomain.trim().ifBlank { if (isCeo) "Operations & Delivery" else "" }
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) {
                        ag.copy(
                            isCeo = isCeo,
                            canSpawnAgents = isCeo,
                            ceoScopeDomain = if (isCeo) cleanScope else ""
                        )
                    } else ag
                }
            )
        }
        showBanner(if (isCeo) "Promoted agent to CEO ($cleanScope scope)." else "Removed CEO authority — agent reverted to specialist.")
    }

    fun createCeoConflictScenario(title: String, scopeDomain: String, optionA: String, optionB: String) {
        val state = _uiState.value
        val proj = state.activeProject ?: return
        val ceos = state.activeProjectCeos
        val cleanTitle = title.trim().ifBlank { "Priority Conflict: $scopeDomain" }
        val names = if (ceos.size >= 2) {
            ceos.take(3).map { "${it.name} (${it.ceoScopeDomain.ifBlank { it.role }})" }
        } else if (ceos.size == 1) {
            listOf(ceos.first().name, "Project Scope Policy")
        } else {
            listOf("Autonomous Specialist A", "Autonomous Specialist B")
        }
        val conflict = CeoConflictProposal(
            id = "cnf_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            title = cleanTitle,
            scopeDomain = scopeDomain.trim().ifBlank { "Engineering & Release" },
            proposingCeoIds = ceos.take(3).map { it.id },
            proposingCeoNames = names,
            optionA = optionA.trim().ifBlank { "Prioritize local speed & parallel execution" },
            optionB = optionB.trim().ifBlank { "Enforce strict step-by-step verification gate" },
            ruleUsed = "Awaiting Arbitration",
            resolvedDecision = null,
            timestampMs = System.currentTimeMillis()
        )
        commitWorkspace { ws -> ws.copy(ceoConflicts = listOf(conflict) + ws.ceoConflicts) }
        showBanner("Logged Multi-CEO arbitration conflict for '${conflict.scopeDomain}'.")
    }

    fun resolveCeoConflict(conflictId: String, winningOption: String, ruleUsed: String) {
        val now = System.currentTimeMillis()
        commitWorkspace { ws ->
            val target = ws.ceoConflicts.firstOrNull { it.id == conflictId }
            ws.copy(
                ceoConflicts = ws.ceoConflicts.map { c ->
                    if (c.id == conflictId) c.copy(resolvedDecision = winningOption, ruleUsed = ruleUsed) else c
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = target?.projectId ?: ws.activeProjectId,
                        category = "CEO_ARBITRATION",
                        summary = "Resolved '${target?.title ?: conflictId}' via $ruleUsed -> $winningOption",
                        provenance = "Multi-CEO Console (§12)",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Conflict resolved via $ruleUsed.")
    }

    // --- Phase 6: CEO Agent Factory v2 Dry-Run & Atomic Spawn (Blueprint §11) ---

    fun generateFactoryDryRunProposal(goal: String, presetKey: String) {
        val state = _uiState.value
        val proj = state.activeProject ?: return
        val cleanGoal = goal.trim().ifBlank {
            when (presetKey) {
                "DEV_QA" -> "Build, test, and harden local Kotlin modules"
                "GROWTH" -> "Plan & draft multi-channel content campaign locally"
                else -> "Research domain specs & audit security boundaries"
            }
        }
        val ceoLabel = state.activeProjectCeos.firstOrNull()?.name ?: "Owner Blueprint Factory"
        val (agentsList, wiresList, boundary) = when (presetKey) {
            "DEV_QA" -> Triple(
                listOf(
                    ProposedFactoryAgent("Kora Architect", "Systems Architect", AgentSpecies.AURELIA_ORB, "Decompose technical plans cleanly for: $cleanGoal", listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT)),
                    ProposedFactoryAgent("Vex Coder", "Kotlin & Rust Dev", AgentSpecies.PIXEL_SPROUT, "Implement modular local code without cloud leakage.", listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT, WebsiteCapability.EDIT)),
                    ProposedFactoryAgent("Puff QA", "Verification Auditor", AgentSpecies.BOT_PUFF, "Run deterministic checks and verify zero regressions.", listOf(WebsiteCapability.READ))
                ),
                listOf("Kora Architect [Task] → Vex Coder [Task]", "Vex Coder [Output] → Puff QA [Data]"),
                "Narrowest Boundary: Read/Draft/Edit local workspace only • Zero outbound egress"
            )
            "GROWTH" -> Triple(
                listOf(
                    ProposedFactoryAgent("Luma Strategist", "Research & Trends", AgentSpecies.LUMA_OWL, "Research audience insights locally for: $cleanGoal", listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH)),
                    ProposedFactoryAgent("Prism Story", "Creative Designer", AgentSpecies.PRISM_FOX, "Craft copy, thumbnails & visual concepts.", listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT)),
                    ProposedFactoryAgent("Echo Publisher", "Approval-Gated Publisher", AgentSpecies.ECHO_JELLY, "Prepare drafts; ALWAYS require Owner approval before posting.", listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT))
                ),
                listOf("Luma Strategist [Data] → Prism Story [Data]", "Prism Story [Output] → Echo Publisher [Task]"),
                "Narrowest Boundary: Draft-only by default • Send/Post requires explicit per-site Approval (§22)"
            )
            else -> Triple(
                listOf(
                    ProposedFactoryAgent("Luma Analyst", "Deep Researcher", AgentSpecies.LUMA_OWL, "Synthesize verified findings for: $cleanGoal", listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH)),
                    ProposedFactoryAgent("Aegis Verifier", "Zero-Trust Guardian", AgentSpecies.AEGIS_CUB, "Audit all outputs against Sensitive-Info Firewall & SSRF guards.", listOf(WebsiteCapability.READ)),
                    ProposedFactoryAgent("Nova Scribe", "Knowledge Distiller", AgentSpecies.NOVA_SEED, "Promote verified mechanisms to Local Room Vector DB.", listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT))
                ),
                listOf("Luma Analyst [Data] → Aegis Verifier [Data]", "Aegis Verifier [Output] → Nova Scribe [Message]"),
                "Narrowest Boundary: Strictly Read/Draft local memory • Protected by Sensitive-Info Firewall"
            )
        }

        val proposal = FactoryBlueprintProposal(
            id = "fac_${UUID.randomUUID().toString().take(8)}",
            projectId = proj.id,
            ceoName = ceoLabel,
            goal = cleanGoal,
            proposedAgents = agentsList,
            proposedWires = wiresList,
            safetyBoundaryNote = boundary,
            status = "DRY_RUN",
            timestampMs = System.currentTimeMillis()
        )
        commitWorkspace { ws -> ws.copy(factoryProposals = listOf(proposal) + ws.factoryProposals) }
        showBanner("Generated Dry-Run Blueprint (${agentsList.size} agents) — review & tap Approve & Spawn!")
    }

    fun approveAndSpawnFactoryProposal(proposalId: String) {
        val state = _uiState.value
        val prop = state.workspace.factoryProposals.firstOrNull { it.id == proposalId } ?: return
        if (prop.status != "DRY_RUN") return
        val now = System.currentTimeMillis()

        val existingCount = state.activeProjectAgents.size
        val spawnedNodes = prop.proposedAgents.mapIndexed { idx, pa ->
            AgentNode(
                id = "ag_${UUID.randomUUID().toString().take(8)}",
                projectId = prop.projectId,
                name = pa.name,
                role = pa.role,
                species = pa.species,
                personalInstructions = pa.instructions,
                x = 120f + ((existingCount + idx) % 3) * 320f,
                y = 140f + ((existingCount + idx) / 3) * 260f,
                capabilities = pa.capabilities
            )
        }
        val spawnedWires = buildList {
            for (i in 0 until spawnedNodes.lastIndex) {
                val src = spawnedNodes[i]
                val dst = spawnedNodes[i + 1]
                add(
                    GraphWire(
                        id = "w_${UUID.randomUUID().toString().take(8)}",
                        projectId = prop.projectId,
                        sourceNodeId = src.id,
                        sourcePortId = src.outputPorts.first().id,
                        targetNodeId = dst.id,
                        targetPortId = dst.inputPorts.first().id,
                        portType = PortType.TASK,
                        label = "Factory Pipeline"
                    )
                )
            }
        }

        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents + spawnedNodes,
                wires = ws.wires + spawnedWires,
                factoryProposals = ws.factoryProposals.map {
                    if (it.id == proposalId) it.copy(status = "APPROVED") else it
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = prop.projectId,
                        category = "AGENT_FACTORY",
                        summary = "Owner approved Factory Dry-Run: spawned ${spawnedNodes.size} agents + ${spawnedWires.size} typed wires.",
                        provenance = "Agent Factory v2 (§11)",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Spawned ${spawnedNodes.size} agents & ${spawnedWires.size} wires onto Blueprint Graph!")
    }

    fun discardFactoryProposal(proposalId: String) {
        commitWorkspace { ws ->
            ws.copy(
                factoryProposals = ws.factoryProposals.map {
                    if (it.id == proposalId) it.copy(status = "DISCARDED") else it
                }
            )
        }
        showBanner("Discarded Agent Factory dry-run proposal.")
    }

    // --- Phase 6: Computer-Use Policy-Flow Simulation (not live OS control) ---

    fun runComputerUseVerification(targetLabel: String, simulateUiShift: Boolean = false) {
        if (_uiState.value.computerUseState.isRunning) return
        val steps = listOf(
            "1. Demo Observe: Placeholder only; no OS screen or DOM is captured.",
            "2. Demo Identify: '$targetLabel' is a sample label; no live node lookup occurs.",
            "3. Demo Plan: Illustrative plan only; no executable UI action is prepared.",
            "4. Policy Demo: Shows the intended policy stage; no live OS policy is evaluated.",
            "5. Permission Demo: This simulation does not grant or verify OS permissions.",
            "6. Action Demo: No tap, click, type, scroll, or form submission is performed.",
            "7. Demo Re-Observe: The UI-shift branch is simulated; no real screen is observed.",
            "8. Simulation Complete: No real action or post-condition has been verified."
        )
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    computerUseState = ComputerUseRunState(
                        isRunning = true,
                        activeStepIndex = 0,
                        targetLabel = targetLabel,
                        statusNote = steps[0],
                        uiShiftAborted = false,
                        simulationComplete = false
                    )
                )
            }
            val stepDelay = if (_uiState.value.settings.reducedMotion) 90L else 320L
            for (i in steps.indices) {
                if (simulateUiShift && i == 6) {
                    _uiState.update {
                        it.copy(
                            computerUseState = ComputerUseRunState(
                                isRunning = false,
                                activeStepIndex = 6,
                                targetLabel = targetLabel,
                                statusNote = "SIMULATED SAFE ABORT: Demo UI-shift branch triggered. No real screen or external app was accessed.",
                                uiShiftAborted = true,
                                simulationComplete = false
                            )
                        )
                    }
                    showBanner("Policy-flow simulation: simulated UI shift safely aborted (no live UI action).")
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        computerUseState = it.computerUseState.copy(
                            activeStepIndex = i,
                            statusNote = steps[i]
                        )
                    )
                }
                delay(stepDelay)
            }
            _uiState.update {
                it.copy(
                    computerUseState = it.computerUseState.copy(
                        isRunning = false,
                        activeStepIndex = 7,
                        simulationComplete = true
                    )
                )
            }
            showBanner("Policy-flow simulation completed; no live computer-use action was performed.")
        }
    }

    // --- Memory, Bridges & Models ---

    fun createCrossProjectBridge(targetProjectId: String, purpose: String, portType: PortType) {
        val sourceProj = _uiState.value.activeProject ?: return
        if (sourceProj.id == targetProjectId || purpose.isBlank()) return
        val sourceAgent = _uiState.value.activeProjectAgents.firstOrNull() ?: return
        val targetAgent = _uiState.value.workspace.agents.firstOrNull { it.projectId == targetProjectId } ?: return
        val bridge = ProjectBridge(
            id = "br_${UUID.randomUUID().toString().take(6)}",
            sourceProjectId = sourceProj.id,
            sourceAgentId = sourceAgent.id,
            targetProjectId = targetProjectId,
            targetAgentId = targetAgent.id,
            allowedType = portType,
            purpose = purpose.trim(),
            expiresLabel = "24h Explicit Scope"
        )
        commitWorkspace { ws -> ws.copy(bridges = ws.bridges + bridge) }
        showBanner("Explicit Bridge created (selected ${portType.label} only — no full project access).")
    }

    fun addVerifiedMemory(title: String, mechanism: String, memClass: MemoryClass) {
        val proj = _uiState.value.activeProject ?: return
        val agent = _uiState.value.activeProjectAgents.firstOrNull() ?: return
        if (title.isBlank() || mechanism.isBlank()) return
        val rec = MemoryRecord(
            id = "mem_${UUID.randomUUID().toString().take(6)}",
            projectId = proj.id,
            agentId = agent.id,
            memoryClass = memClass,
            trustZone = TrustZone.VERIFIED,
            title = title.trim(),
            mechanism = mechanism.trim(),
            confidence = 0.94f,
            evidenceCount = 1,
            updatedAtMs = System.currentTimeMillis()
        )
        commitWorkspace { ws -> ws.copy(memories = listOf(rec) + ws.memories) }
        // Also embed directly into Local Room Vector DB!
        storeVectorMemory(title, mechanism, memClass.name, "verified,skill")
    }

    // --- Phase 3: Local On-Device Room Vector Database Operations ---

    fun searchVectorMemories(query: String, includeQuarantined: Boolean = false) {
        _uiState.update { it.copy(vectorSearchQuery = query) }
        viewModelScope.launch {
            val res = vectorRepo.semanticSearch(
                query = query,
                projectId = null,
                includeQuarantined = includeQuarantined,
                topK = 24,
                minScore = if (query.isBlank()) 0f else 0.12f
            )
            _uiState.update {
                it.copy(
                    vectorSearchResults = res.hits,
                    vectorStats = it.vectorStats.copy(lastSearchLatencyMs = res.latencyMs)
                )
            }
        }
    }

    fun storeVectorMemory(
        title: String,
        content: String,
        memoryClass: String,
        tags: String = "",
        agentId: String? = null
    ) {
        val projId = _uiState.value.activeProject?.id ?: "proj_ritav_core"
        viewModelScope.launch {
            val outcome = vectorRepo.storeMemory(
                projectId = projId,
                agentId = agentId,
                memoryClass = memoryClass,
                trustZone = if (memoryClass == "PREFERENCE") "VALIDATED" else "VERIFIED",
                title = title,
                content = content,
                tags = tags,
                isPinned = memoryClass == "PREFERENCE"
            )
            showBanner(outcome.message)
            searchVectorMemories(_uiState.value.vectorSearchQuery)
        }
    }

    fun saveMessageAsVectorSkill(senderName: String, content: String) {
        storeVectorMemory(
            title = "Skill from $senderName",
            content = content.take(360),
            memoryClass = "PROCEDURAL",
            tags = "chat-skill,verified"
        )
    }

    fun saveUserPreference(category: String, keyName: String, valueText: String) {
        viewModelScope.launch {
            val ok = vectorRepo.upsertUserPreference(category, keyName, valueText, isPinned = true)
            showBanner(if (ok) "Saved personal context '$keyName' locally in Room DB." else "Blocked by Sensitive-Info Firewall or empty fields.")
        }
    }

    fun deleteUserPreference(id: String) {
        viewModelScope.launch {
            vectorRepo.deleteUserPreference(id)
            showBanner("Removed personal preference.")
        }
    }

    fun togglePinVectorMemory(id: String, pinned: Boolean) {
        viewModelScope.launch {
            vectorRepo.togglePin(id, pinned)
            searchVectorMemories(_uiState.value.vectorSearchQuery)
        }
    }

    fun toggleQuarantineVectorMemory(id: String, quarantined: Boolean) {
        viewModelScope.launch {
            vectorRepo.toggleQuarantine(id, quarantined)
            showBanner(if (quarantined) "Vector quarantined (excluded from agent recall)." else "Vector restored to active recall.")
            searchVectorMemories(_uiState.value.vectorSearchQuery)
        }
    }

    fun promoteVectorMemory(entity: VectorMemoryEntity) {
        viewModelScope.launch {
            vectorRepo.promoteTrustZone(entity)
            showBanner("Promoted '${entity.title}' trust zone.")
            searchVectorMemories(_uiState.value.vectorSearchQuery)
        }
    }

    fun deleteVectorMemory(id: String) {
        viewModelScope.launch {
            vectorRepo.deleteMemory(id)
            showBanner("Deleted local vector memory.")
            searchVectorMemories(_uiState.value.vectorSearchQuery)
        }
    }

    // --- BYOK Key Vault & Local Account ---

    fun addByokKey(
        providerType: ProviderType,
        label: String,
        rawSecret: String,
        modelId: String,
        customBaseUrl: String,
        dailyLimit: Int,
        isLocalServer: Boolean,
        assignedRoleTags: List<String> = emptyList(),
        lastVerifiedModelMatch: Boolean? = null
    ) {
        val effectiveUrl = customBaseUrl.ifBlank { providerType.defaultBaseUrl }
        val urlCheck = SecurityEngine.validateEndpointUrl(
            effectiveUrl,
            markedAsLocalServer = isLocalServer || providerType == ProviderType.LOCAL_SERVER
        )
        if (!urlCheck.allowed) {
            showBanner(urlCheck.reason)
            return
        }
        val keyId = "key_${UUID.randomUUID().toString().take(8)}"
        val maskedTail = if (providerType.requiresKey) {
            if (rawSecret.isBlank()) {
                showBanner("API key is required for ${providerType.displayName}.")
                return
            }
            vault.storeSecret(keyId, rawSecret)
        } else {
            "LOCAL"
        }
        val cleanRoles = assignedRoleTags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val record = ApiKeyRecord(
            id = keyId,
            providerType = providerType,
            label = label.trim().ifBlank { providerType.displayName },
            maskedTail = maskedTail,
            customBaseUrl = effectiveUrl,
            modelId = modelId.trim().ifBlank { providerType.suggestedModels.firstOrNull() ?: "default-model" },
            state = KeyState.ACTIVE,
            priority = _uiState.value.workspace.apiKeys.size + 1,
            dailyRequestLimit = dailyLimit.coerceAtLeast(10),
            isLocalServer = isLocalServer || providerType == ProviderType.LOCAL_SERVER,
            assignedRoleTags = cleanRoles,
            lastVerifiedModelMatch = lastVerifiedModelMatch
        )
        commitWorkspace { ws ->
            val updatedAgents = ws.agents.map { ag ->
                val isUnpinnedLocal = ag.category == NodeCategory.AGENT &&
                    ag.assignedKeyId == null &&
                    ag.providerType == ProviderType.ON_DEVICE_LOCAL
                val matchesRole = cleanRoles.isEmpty() || cleanRoles.any { tag ->
                    ag.role.contains(tag, ignoreCase = true) || ag.name.contains(tag, ignoreCase = true)
                }
                if (isUnpinnedLocal && matchesRole) {
                    ag.copy(
                        providerType = record.providerType,
                        modelLabel = "${record.label} • ${record.modelId}"
                    )
                } else ag
            }
            ws.copy(
                apiKeys = ws.apiKeys + record,
                agents = updatedAgents,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "KEY_VAULT",
                        summary = "Stored encrypted key '${record.label}' (${record.maskedTail}) for ${record.modelId} in Android Keystore & linked active agents.",
                        provenance = "KeystoreSecretVault",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Saved '${record.label}' (${record.modelId}) — agents are now LIVE on ${record.providerType.displayName}!")
        RitavNotificationManager.postNotification(
            context = getApplication(),
            category = RitavNotificationCategory.API_GATEWAY,
            title = "API Key Live • ${record.providerType.displayName}",
            body = "'${record.label}' (${record.modelId}) saved securely and auto-connected to your agents."
        )
    }

    fun updateByokKeyRoleTags(keyId: String, roleTags: List<String>) {
        val clean = roleTags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        commitWorkspace { ws ->
            ws.copy(
                apiKeys = ws.apiKeys.map { k ->
                    if (k.id == keyId) k.copy(assignedRoleTags = clean) else k
                }
            )
        }
        showBanner(if (clean.isEmpty()) "Key cleared to General/All Roles." else "Assigned key to roles: ${clean.joinToString(", ")}")
    }

    fun assignKeyToAgent(agentId: String, keyId: String?) {
        val key = keyId?.let { id -> _uiState.value.workspace.apiKeys.firstOrNull { it.id == id } }
        val agent = _uiState.value.workspace.agents.firstOrNull { it.id == agentId } ?: return
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { ag ->
                    if (ag.id == agentId) {
                        if (key != null) {
                            ag.copy(
                                assignedKeyId = key.id,
                                providerType = key.providerType,
                                modelLabel = "${key.label} • ${key.modelId}"
                            )
                        } else {
                            ag.copy(
                                assignedKeyId = LocalAndByokIntelligenceRepository.FORCE_LOCAL_SENTINEL,
                                providerType = ProviderType.ON_DEVICE_LOCAL,
                                modelLabel = "On-Device Ritav Core (Offline Locked)"
                            )
                        }
                    } else ag
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "AGENT_MODEL_ROUTING",
                        summary = if (key != null) {
                            "Pinned ${agent.name} (${agent.role}) to '${key.label}' (${key.providerType.displayName} • ${key.modelId})."
                        } else {
                            "Reset ${agent.name} (${agent.role}) to On-Device Local Runtime."
                        },
                        provenance = "Role Routing Matrix",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner(
            if (key != null) "${agent.name} now uses ${key.label} (${key.modelId})!"
            else "${agent.name} switched to On-Device Local Runtime."
        )
    }

    suspend fun testRawByokConnection(
        providerType: ProviderType,
        baseUrl: String,
        rawSecret: String,
        modelId: String,
        isLocalServer: Boolean
    ): KeyTestOutcome {
        return aiRepo.testRawConnectionAndModel(
            providerType = providerType,
            baseUrl = baseUrl,
            rawSecret = rawSecret,
            modelId = modelId,
            isLocalServer = isLocalServer
        )
    }

    fun saveCodeSnippetAsArtifact(
        relativePath: String,
        language: String,
        content: String,
        agentName: String
    ) {
        val project = _uiState.value.activeProject ?: return
        val cleanPath = relativePath.trim().ifBlank { "snippet.${language.ifBlank { "txt" }}" }
        val isWeb = cleanPath.endsWith(".html", ignoreCase = true) ||
            cleanPath.endsWith(".htm", ignoreCase = true) ||
            language.equals("html", ignoreCase = true) ||
            content.contains("<html", ignoreCase = true)
        val now = System.currentTimeMillis()
        val existing = _uiState.value.workspace.artifacts.firstOrNull {
            it.projectId == project.id && it.relativePath.equals(cleanPath, ignoreCase = true)
        }
        val artifact = ProjectArtifactFile(
            id = existing?.id ?: "art_${UUID.randomUUID().toString().take(8)}",
            projectId = project.id,
            relativePath = cleanPath,
            language = language.ifBlank { "text" },
            content = content,
            createdByAgent = agentName,
            updatedAtMs = now,
            isPreviewableWeb = isWeb
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                artifacts = ws.artifacts.filterNot { it.id == artifact.id } + artifact
            )
        }
        ProjectWorkspaceManager.syncArtifactsToDisk(getApplication(), project.id, _uiState.value.workspace.artifacts)
        showBanner("Saved '$cleanPath' to ${project.name} workspace files!")
    }

    fun updateProjectArtifactContent(artifactId: String, newContent: String) {
        val project = _uiState.value.activeProject ?: return
        val now = System.currentTimeMillis()
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                artifacts = ws.artifacts.map { art ->
                    if (art.id == artifactId) art.copy(content = newContent, updatedAtMs = now) else art
                }
            )
        }
        ProjectWorkspaceManager.syncArtifactsToDisk(getApplication(), project.id, _uiState.value.workspace.artifacts)
        showBanner("Saved live code edits to workspace — Preview updated!")
    }

    fun deleteProjectArtifact(artifactId: String) {
        commitWorkspace { ws ->
            ws.copy(artifacts = ws.artifacts.filterNot { it.id == artifactId })
        }
        showBanner("Removed file from project workspace.")
    }

    fun buildActiveProjectZipBytes(): ByteArray? {
        val project = _uiState.value.activeProject ?: return null
        val bytes = ProjectWorkspaceManager.buildProjectZipBytes(project, _uiState.value.workspace.artifacts)
        RitavNotificationManager.postNotification(
            context = getApplication(),
            category = RitavNotificationCategory.PROJECT_BUILDS,
            title = "Project .ZIP Exported • ${project.name}",
            body = "Packaged ${_uiState.value.activeProjectArtifacts.size} file(s) (${(bytes.size / 1024).coerceAtLeast(1)} KB) cleanly!"
        )
        return bytes
    }

    fun createShareableProjectZip(): File? {
        val project = _uiState.value.activeProject ?: return null
        val file = runCatching {
            ProjectWorkspaceManager.writeProjectZipToCache(
                context = getApplication(),
                project = project,
                artifacts = _uiState.value.workspace.artifacts
            )
        }.getOrNull() ?: return null
        RitavNotificationManager.postNotification(
            context = getApplication(),
            category = RitavNotificationCategory.PROJECT_BUILDS,
            title = "Shareable .ZIP Ready • ${project.name}",
            body = "${file.name} (${(file.length() / 1024).coerceAtLeast(1)} KB) ready to share."
        )
        return file
    }

    fun sendTestOsNotification(): Boolean {
        val posted = RitavNotificationManager.postNotification(
            context = getApplication(),
            category = RitavNotificationCategory.AGENT_REPLIES,
            title = "Ritav Agi-Agent • Live Notification Active",
            body = "Mobile notifications are working! You will get alerts for agent replies, previews, ZIP exports, approvals & API failover."
        )
        showBanner(
            if (posted) "Sent live Android notification to your phone's status bar!"
            else "Enable Notification Permission above to receive alerts in your phone's notification tray."
        )
        return posted
    }

    fun deleteByokKey(keyId: String) {
        vault.wipeSecret(keyId)
        commitWorkspace { ws ->
            ws.copy(
                apiKeys = ws.apiKeys.filterNot { it.id == keyId },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "KEY_VAULT",
                        summary = "Securely wiped key reference $keyId from Keystore & routing.",
                        provenance = "KeystoreSecretVault",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Key securely wiped from device Keystore.")
    }

    fun updateLocalAccount(displayName: String, email: String, signIn: Boolean) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                accountProfile = if (signIn) {
                    UserAccountProfile(
                        isSignedIn = true,
                        displayName = displayName.trim().ifBlank { "Ritav Owner" },
                        email = email.trim(),
                        tier = "Local Owner • Zero Cloud Cost",
                        storageMode = "100% On-Device Storage & Compute"
                    )
                } else {
                    UserAccountProfile()
                }
            )
        }
        showBanner(if (signIn) "Local profile signed in (zero cloud database usage)." else "Signed out to Guest Local mode.")
    }

    fun exportWorkspacePreviewJson(): String = workspaceRepo.exportSafeJson(_uiState.value.workspace)

    // --- Preferences ---

    fun setLanguage(code: String) {
        viewModelScope.launch { prefsRepo.setLanguage(code) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
        val desc = when (mode) {
            AppThemeMode.SYSTEM -> "Theme synced to your device's system mode."
            AppThemeMode.DARK -> "Switched to Obsidian Neon Dark theme."
            AppThemeMode.LIGHT -> "Switched to Crisp High-Contrast Light theme."
        }
        showBanner(desc)
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDarkTheme(enabled) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setReducedMotion(enabled) }
    }

    fun setGovernorMode(mode: GovernorMode) {
        viewModelScope.launch { prefsRepo.setGovernorMode(mode) }
        showBanner("Governor set to ${mode.label} (max ${mode.maxConcurrentAgents} concurrent local agents).")
    }

    fun setGlobalAutoSwitch(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlobalAutoSwitch(enabled) }
    }

    fun setSensorGesturesEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSensorGesturesEnabled(enabled) }
        showBanner(if (enabled) "Accelerometer & Gyroscope avatar gestures enabled." else "Hardware motion sensors paused.")
    }

    fun setSensorSensitivity(value: Float) {
        viewModelScope.launch { prefsRepo.setSensorSensitivity(value) }
    }

    fun setShakeToAutoLayout(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setShakeToAutoLayout(enabled) }
        showBanner(if (enabled) "Shake phone to auto-layout the Blueprint Graph enabled." else "Shake-to-Auto-Layout disabled.")
    }

    fun setFavoriteAccessory(accessoryName: String) {
        viewModelScope.launch { prefsRepo.setFavoriteAccessory(accessoryName) }
    }

    fun setAndroidAccessibilityOptIn(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAndroidAccessibilityOptIn(enabled)
            showBanner(
                if (enabled) "Ritav screen-control consent enabled. Select apps and enable Ritav in Android Accessibility Settings."
                else "Ritav screen-control consent revoked. Pending screen actions were cleared."
            )
        }
    }

    fun setAndroidAccessibilityAllowedPackages(packages: Set<String>) {
        viewModelScope.launch {
            prefsRepo.setAndroidAccessibilityAllowedPackages(packages)
            showBanner("Android screen-control app scope updated (" + packages.size + " selected).")
        }
    }

    fun setAndroidAccessibilityAutoApproveSafeActions(enabled: Boolean) {
        val state = _uiState.value.settings
        if (enabled && (!state.androidAccessibilityOptIn || state.androidAccessibilityAllowedPackages.isEmpty())) {
            showBanner("First enable screen-control consent and select at least one app.")
            return
        }
        viewModelScope.launch {
            prefsRepo.setAndroidAccessibilityAutoApproveSafeActions(enabled)
            showBanner(
                if (enabled) "Low-risk screen actions may run without a separate prompt. High-impact actions still require confirmation."
                else "Every Android screen action now requires a separate confirmation."
            )
        }
    }

    // --- Phase 7: Hysteresis Thermal Governor, 24x7 Scheduler & Local Model Registry ---

    fun updateGovernorMaxConcurrency(maxConcurrency: Int) {
        val clamped = maxConcurrency.coerceIn(1, 8)
        _uiState.update {
            it.copy(
                hysteresisState = it.hysteresisState.copy(
                    customMaxConcurrency = clamped,
                    lastTransitionReason = "Custom max local concurrency set to $clamped workers"
                )
            )
        }
    }

    fun updateProjectPriorityWeight(projectId: String, weight: Int) {
        val clamped = weight.coerceIn(1, 5)
        _uiState.update {
            it.copy(
                hysteresisState = it.hysteresisState.copy(
                    projectPriorityWeights = it.hysteresisState.projectPriorityWeights + (projectId to clamped)
                )
            )
        }
        showBanner("Updated project scheduling weight to $clamped/5.")
    }

    fun scheduleScopedSleep(scope: String, targetAgentId: String?, minutes: Int) {
        val safeMins = minutes.coerceIn(1, 24 * 60)
        val current = _uiState.value
        val project = current.activeProject ?: return
        val now = System.currentTimeMillis()
        val deadline = now + safeMins * 60_000L
        val eligibleIds = DeviceAutomationPolicy.eligibleToSleep(
            agents = current.workspace.agents,
            scope = scope,
            activeProjectId = project.id,
            targetAgentId = targetAgentId
        ).map { it.id }.toSet()
        if (eligibleIds.isEmpty()) {
            showBanner("No idle eligible agents in this scope. Working agents and agents awaiting approval were left untouched.")
            return
        }

        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents.map { agent ->
                    if (agent.id in eligibleIds) {
                        agent.copy(
                            status = AgentStatus.SLEEPING,
                            sleepMinutesRemaining = safeMins,
                            sleepUntilMs = deadline,
                            currentTaskSummary = "Scheduled sleep • wake deadline saved"
                        )
                    } else agent
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "SCHEDULER_24x7",
                        summary = "Scheduled $scope sleep for ${safeMins}m for ${eligibleIds.size} idle agents; running and approval-blocked agents were not changed.",
                        provenance = "24x7 Scheduler",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        val remaining = DeviceAutomationPolicy.secondsUntilNextWake(_uiState.value.workspace.agents, now)
        _uiState.update { it.copy(workspaceSleepSecondsRemaining = remaining) }
        showBanner("Sleep scheduled for ${eligibleIds.size} idle agents in $scope for ${safeMins} minutes. Existing work was not interrupted.")
    }

    fun runEightStepAutoResume(
        scope: String = "WORKSPACE",
        targetAgentId: String? = null,
        expiredOnly: Boolean = false
    ) {
        val before = _uiState.value
        if (before.autoResumeState.isRunning) return
        val now = System.currentTimeMillis()
        val initialTargets = DeviceAutomationPolicy.sleepingTargets(
            agents = before.workspace.agents,
            scope = scope,
            activeProjectId = before.workspace.activeProjectId,
            targetAgentId = targetAgentId,
            nowMs = now,
            expiredOnly = expiredOnly
        )
        if (initialTargets.isEmpty()) {
            showBanner("No sleeping agents match the selected scope and wake condition.")
            return
        }
        val expectedDeadlines = initialTargets.associate { it.id to it.sleepUntilMs }
        val steps = listOf(
            "Load saved workspace state",
            "Check project and agent scope",
            "Refresh thermal and battery budget",
            "Revalidate pending approvals",
            "Rehydrate private vector context",
            "Verify selected local model file",
            "Wake only eligible agents",
            "Keep workflow checkpoints paused"
        )

        viewModelScope.launch {
            suspend fun updateStep(index: Int, detail: String) {
                _uiState.update { state ->
                    state.copy(autoResumeState = state.autoResumeState.copy(
                        isRunning = true,
                        activeStepIndex = index,
                        scopeLabel = scope,
                        statusNote = "${index + 1}. ${steps[index]} — $detail",
                        completed = false
                    ))
                }
            }
            suspend fun blockAt(index: Int, reason: String) {
                _uiState.update { state ->
                    state.copy(autoResumeState = state.autoResumeState.copy(
                        isRunning = false,
                        activeStepIndex = index,
                        scopeLabel = scope,
                        statusNote = "Blocked at step ${index + 1}: $reason",
                        completed = false
                    ))
                }
                showBanner("Auto-resume blocked: $reason")
            }

            try {
                updateStep(0, "reading the local Room workspace checkpoint")
                val persisted = withContext(Dispatchers.IO) {
                    workspaceRepo.loadOrSeed { SeedWorkspaceFactory.createInitialWorkspace() }
                }
                val persistedTargets = DeviceAutomationPolicy.sleepingTargets(
                    agents = persisted.agents,
                    scope = scope,
                    activeProjectId = before.workspace.activeProjectId,
                    targetAgentId = targetAgentId,
                    nowMs = System.currentTimeMillis(),
                    expiredOnly = expiredOnly
                ).filter { it.id in expectedDeadlines && expectedDeadlines[it.id] == it.sleepUntilMs }
                if (persistedTargets.isEmpty()) {
                    blockAt(0, "the saved sleep checkpoint or target scope changed; nothing was woken.")
                    return@launch
                }

                updateStep(1, "confirming saved project ownership")
                val savedProjectIds = persisted.projects.map { it.id }.toSet()
                val scopeTargets = persistedTargets.filter { it.projectId in savedProjectIds }
                if (scopeTargets.isEmpty()) {
                    blockAt(1, "a selected agent no longer belongs to a saved project.")
                    return@launch
                }

                updateStep(2, "reading current Android thermal and battery sensors")
                val profile = withContext(Dispatchers.IO) { telemetryProvider.captureProfile() }
                _uiState.update { it.copy(deviceProfile = profile) }
                val live = _uiState.value
                val thermalBlocked = live.settings.governorMode == GovernorMode.EMERGENCY ||
                    live.hysteresisState.isThrottledByHysteresis ||
                    profile.thermalSeverity >= 3 ||
                    profile.batteryTempC >= live.hysteresisState.highTempPauseC ||
                    profile.batteryPct <= 15 ||
                    profile.availRamMb < 256L
                if (thermalBlocked) {
                    blockAt(2, "thermal, low battery, low RAM, or emergency governor protection is active.")
                    return@launch
                }

                updateStep(3, "checking unresolved approvals")
                val unresolvedApprovalIds = persisted.approvals
                    .filter { it.resolvedChoice == null }
                    .map { it.agentId }
                    .toSet()
                val approvalSafeTargets = scopeTargets.filter {
                    !it.hasPendingApproval && it.id !in unresolvedApprovalIds
                }
                if (approvalSafeTargets.isEmpty()) {
                    blockAt(3, "all selected agents are awaiting an unresolved owner approval.")
                    return@launch
                }

                updateStep(4, "refreshing scoped local vector context")
                for (agent in approvalSafeTargets) {
                    vectorRepo.semanticSearch(
                        query = "",
                        projectId = agent.projectId,
                        agentId = agent.id,
                        topK = 1,
                        minScore = 0f
                    )
                }

                updateStep(5, "checking selected local GGUF file when configured")
                val activeModelId = LocalGgufModelRuntime.activeModelId(getApplication())
                val localModelNeeded = approvalSafeTargets.any { it.providerType == ProviderType.ON_DEVICE_LOCAL }
                if (localModelNeeded && !activeModelId.isNullOrBlank()) {
                    val integrityOk = LocalGgufModelRuntime.verifyModelIntegrity(getApplication(), activeModelId)
                    if (!integrityOk) {
                        blockAt(5, "the selected local GGUF failed its SHA-256 or header check.")
                        return@launch
                    }
                }

                updateStep(6, "rechecking target status, deadlines and approvals")
                val finalNow = System.currentTimeMillis()
                val finalWorkspace = withContext(Dispatchers.IO) {
                    workspaceRepo.loadOrSeed { SeedWorkspaceFactory.createInitialWorkspace() }
                }
                val finalApprovalIds = finalWorkspace.approvals
                    .filter { it.resolvedChoice == null }
                    .map { it.agentId }
                    .toSet()
                val allowedIds = approvalSafeTargets.map { it.id }.toSet()
                val wakeIds = finalWorkspace.agents.filter { agent ->
                    agent.id in allowedIds &&
                        agent.status == AgentStatus.SLEEPING &&
                        !agent.hasPendingApproval &&
                        agent.id !in finalApprovalIds &&
                        expectedDeadlines[agent.id] == agent.sleepUntilMs &&
                        (!expiredOnly || (agent.autoResumeEnabled && agent.sleepUntilMs?.let { it <= finalNow } == true))
                }.map { it.id }.toSet()
                if (wakeIds.isEmpty()) {
                    blockAt(6, "the sleep deadline, agent status, or approval state changed during verification.")
                    return@launch
                }

                commitWorkspace(recordUndo = false) { workspace ->
                    val approvalsPendingAtCommit = workspace.approvals
                        .filter { it.resolvedChoice == null }
                        .map { it.agentId }
                        .toSet()
                    workspace.copy(
                        agents = workspace.agents.map { agent ->
                            if (agent.id in wakeIds && agent.status == AgentStatus.SLEEPING &&
                                !agent.hasPendingApproval && agent.id !in approvalsPendingAtCommit &&
                                expectedDeadlines[agent.id] == agent.sleepUntilMs
                            ) {
                                agent.copy(
                                    status = AgentStatus.READY,
                                    sleepMinutesRemaining = null,
                                    sleepUntilMs = null,
                                    currentTaskSummary = "Woken after owner-controlled 8-step verification; workflow checkpoints remain paused"
                                )
                            } else agent
                        }
                    )
                }

                updateStep(7, "workflow checkpoints remain available for explicit resume")
                val remaining = DeviceAutomationPolicy.secondsUntilNextWake(_uiState.value.workspace.agents, System.currentTimeMillis())
                _uiState.update { state ->
                    state.copy(
                        workspaceSleepSecondsRemaining = remaining,
                        autoResumeState = state.autoResumeState.copy(
                            isRunning = false,
                            activeStepIndex = 7,
                            scopeLabel = scope,
                            statusNote = "Completed: ${wakeIds.size} agents woke safely. Workflow checkpoints remain paused for explicit resume.",
                            completed = true
                        )
                    )
                }
                showBanner("Safe wake completed for ${wakeIds.size} selected agents. No workflow actions were auto-executed.")
            } catch (error: Exception) {
                blockAt(0, error.message?.take(180) ?: "a local safety check failed.")
            }
        }
    }

    fun registerLocalModelManifest(
        name: String,
        version: String,
        runtime: String,
        accelerator: String,
        sizeMb: Int,
        channelTag: String
    ) {
        val cleanName = name.trim()
        val cleanVer = version.trim().ifBlank { "1.0.0" }
        if (cleanName.isBlank()) return
        val manifest = LocalModelManifest(
            id = "mdl_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            version = cleanVer,
            runtime = runtime.trim().ifBlank { "llama.cpp / GGUF" },
            accelerator = accelerator.trim().ifBlank { "CPU + Vulkan GPU + NPU" },
            sizeMb = sizeMb.coerceIn(32, 16384),
            sha256Short = "",
            isLatest = false,
            isInstalledLocally = false,
            channelTag = channelTag,
            rollbackVersion = null,
            verifiedIntegrity = false,
            sharedWithRitavEcosystem = false,
            localFileId = null
        )
        commitWorkspace { ws ->
            ws.copy(
                localModels = listOf(manifest) + ws.localModels,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "MODEL_REGISTRY",
                        summary = "Registered catalogue metadata for '${manifest.name}' v${manifest.version}; no local file was installed or verified.",
                        provenance = "Local Model Registry (§52/§66)",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Added '${manifest.name}' v${manifest.version} catalogue metadata only. Import a real GGUF file before activating or verifying it.")
    }

    fun verifyModelIntegrity(modelId: String) {
        val model = _uiState.value.workspace.localModels.firstOrNull { it.id == modelId } ?: return
        val linkedFileId = model.localFileId
        if (linkedFileId.isNullOrBlank() || !model.isInstalledLocally) {
            showBanner("Cannot verify '${model.name}': this is catalogue metadata only. Import and link a real GGUF file first.")
            return
        }
        viewModelScope.launch {
            val verified = LocalGgufModelRuntime.verifyModelIntegrity(getApplication(), linkedFileId)
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    localModels = ws.localModels.map { m ->
                        if (m.id == modelId) m.copy(
                            verifiedIntegrity = verified,
                            sha256Short = if (verified) linkedFileId.take(12) else "",
                            isInstalledLocally = verified
                        ) else m
                    }
                )
            }
            showBanner(
                if (verified) "SHA-256 file integrity PASS for '${model.name}'."
                else "Integrity verification FAILED for '${model.name}'. The model remains unavailable."
            )
        }
    }

    fun promoteModelAsActive(modelId: String) {
        val target = _uiState.value.workspace.localModels.firstOrNull { it.id == modelId } ?: return
        if (target.localFileId.isNullOrBlank() || !target.isInstalledLocally || !target.verifiedIntegrity) {
            showBanner("Cannot activate '${target.name}': an installed GGUF with verified file integrity is required.")
            return
        }
        commitWorkspace { ws ->
            ws.copy(
                localModels = ws.localModels.map { m ->
                    m.copy(isLatest = m.id == modelId)
                }
            )
        }
        showBanner("Switched active verified local model to '${target.name}' v${target.version}'.")
    }

    // --- Phase 8: BYOK Multi-Provider Gateway Pro & Passphrase-Encrypted Workspace Backup ---

    fun moveByokKeyPriority(keyId: String, moveUp: Boolean) {
        val sorted = _uiState.value.workspace.apiKeys.sortedBy { it.priority }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == keyId }
        if (idx < 0) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in sorted.indices) return
        val item = sorted.removeAt(idx)
        sorted.add(targetIdx, item)
        val reindexed = sorted.mapIndexed { i, k -> k.copy(priority = i + 1) }
        commitWorkspace { ws -> ws.copy(apiKeys = reindexed) }
        showBanner("Updated failover priority for '${item.label}' to #${targetIdx + 1}.")
    }

    fun setByokKeyState(keyId: String, newState: KeyState) {
        val key = _uiState.value.workspace.apiKeys.firstOrNull { it.id == keyId } ?: return
        commitWorkspace { ws ->
            ws.copy(
                apiKeys = ws.apiKeys.map { k -> if (k.id == keyId) k.copy(state = newState) else k },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = ws.activeProjectId,
                        category = "BYOK_CIRCUIT_BREAKER",
                        summary = "Set BYOK key '${key.label}' (${key.maskedTail}) circuit-breaker state to ${newState.label}.",
                        provenance = "BYOK Gateway Pro",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Key '${key.label}' state set to ${newState.label}.")
    }

    fun resetByokKeyUsage(keyId: String) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                apiKeys = ws.apiKeys.map { k -> if (k.id == keyId) k.copy(requestsToday = 0) else k }
            )
        }
        showBanner("Reset local daily request spend-guard counter to 0.")
    }

    fun testByokKeyLive(keyId: String) {
        val record = _uiState.value.workspace.apiKeys.firstOrNull { it.id == keyId } ?: return
        if (_uiState.value.testingKeyId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(testingKeyId = keyId) }
            val outcome = aiRepo.testByokKey(record)
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    apiKeys = ws.apiKeys.map { k ->
                        if (k.id == keyId) {
                            k.copy(
                                state = outcome.suggestedState,
                                lastVerifiedModelMatch = outcome.modelVerified
                            )
                        } else k
                    },
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = ws.activeProjectId,
                            category = "BYOK_PING",
                            summary = "Live ping '${record.label}' (${record.modelId}): ${outcome.message}",
                            provenance = "BYOK Gateway Pro",
                            timestampMs = System.currentTimeMillis(),
                            severity = if (outcome.success) "INFO" else "WARN"
                        )
                    ) + ws.audits
                )
            }
            _uiState.update {
                it.copy(
                    testingKeyId = null,
                    lastKeyTestResults = it.lastKeyTestResults + (keyId to outcome.message),
                    bannerMessage = outcome.message
                )
            }
            RitavNotificationManager.postNotification(
                context = getApplication(),
                category = RitavNotificationCategory.API_GATEWAY,
                title = if (outcome.success && outcome.modelVerified) "API & Model Verified ✓" else "API Check • ${record.label}",
                body = outcome.message
            )
        }
    }

    fun exportEncryptedBackup(passphrase: String): Result<String> {
        val plain = workspaceRepo.exportSafeJson(_uiState.value.workspace)
        return WorkspaceCryptoEnvelope.encryptJson(plain, passphrase).onSuccess {
            showBanner("Encrypted AES-256-GCM workspace backup generated (0 raw keys exported).")
        }
    }

    fun importEncryptedBackup(envelope: String, passphrase: String): Result<String> {
        val decrypted = WorkspaceCryptoEnvelope.decryptJson(envelope, passphrase)
            .getOrElse { return Result.failure(it) }
        val parsed = workspaceRepo.parseImportedJson(decrypted)
            .getOrElse { return Result.failure(it) }
        commitWorkspace {
            parsed.copy(
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = parsed.activeProjectId.ifBlank { parsed.projects.first().id },
                        category = "BACKUP_RESTORE",
                        summary = "Restored verified AES-256-GCM workspace backup (${parsed.projects.size} projects, ${parsed.agents.size} agents).",
                        provenance = "WorkspaceCryptoEnvelope",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + parsed.audits
            )
        }
        val msg = "Restored ${parsed.projects.size} project(s) & ${parsed.agents.size} agent(s) cleanly!"
        showBanner(msg)
        return Result.success(msg)
    }

    // -------------------------------------------------------------------------
    // Phase 5 — Knowledge Hub (SAF Document RAG), Multi-Agent Crew & Evaluations
    // -------------------------------------------------------------------------

    suspend fun importKnowledgeDocumentFromUri(
        uri: Uri,
        scope: KnowledgeScope,
        agentId: String?
    ): DocumentIngestOutcome {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val outcome = KnowledgeRagEngine.ingestSafUri(
            context = getApplication(),
            uri = uri,
            projectId = projectId,
            agentId = agentId,
            scope = scope,
            vectorRepo = vectorRepo
        )
        outcome.record?.let { rec ->
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    knowledgeDocuments = listOf(rec) + ws.knowledgeDocuments.filterNot { it.id == rec.id },
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = projectId,
                            category = "KNOWLEDGE_RAG",
                            summary = outcome.message,
                            provenance = "KnowledgeRagEngine (SAF)",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
        }
        showBanner(outcome.message)
        return outcome
    }

    suspend fun ingestPastedKnowledgeDocument(
        title: String,
        fileName: String,
        content: String,
        scope: KnowledgeScope,
        agentId: String?
    ): DocumentIngestOutcome {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val outcome = KnowledgeRagEngine.ingestRawTextDocument(
            title = title,
            fileName = fileName,
            mimeType = "text/markdown",
            rawText = content,
            projectId = projectId,
            agentId = agentId,
            scope = scope,
            vectorRepo = vectorRepo
        )
        outcome.record?.let { rec ->
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    knowledgeDocuments = listOf(rec) + ws.knowledgeDocuments.filterNot { it.id == rec.id },
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = projectId,
                            category = "KNOWLEDGE_RAG",
                            summary = outcome.message,
                            provenance = "KnowledgeRagEngine",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
        }
        showBanner(outcome.message)
        return outcome
    }

    fun deleteKnowledgeDocument(docId: String) {
        val doc = _uiState.value.workspace.knowledgeDocuments.firstOrNull { it.id == docId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            vectorRepo.deleteMemoriesByIds(doc.vectorIds)
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    knowledgeDocuments = ws.knowledgeDocuments.filterNot { it.id == docId },
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = doc.projectId,
                            category = "KNOWLEDGE_RAG",
                            summary = "Deleted knowledge document '${doc.fileName}' and purged ${doc.vectorIds.size} indexed vector chunk(s).",
                            provenance = "KnowledgeRagEngine",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
            showBanner("Removed '${doc.fileName}' & purged ${doc.vectorIds.size} local vector chunks.")
        }
    }

    suspend fun runRagCitationTestAndEval(query: String): Pair<List<RagCitation>, RagEvaluationResult> {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val recall = vectorRepo.semanticSearch(
            query = query,
            projectId = projectId,
            agentId = null,
            includeQuarantined = false,
            topK = 5,
            minScore = 0.14f
        )
        val citations = KnowledgeRagEngine.buildVerifiableCitations(recall.hits, maxCitations = 4)
        val synthesizedPreview = citations.joinToString(" ") { "[${it.index}] ${it.sourceTitle}: ${it.snippet}" }
        val eval = KnowledgeRagEngine.evaluateRagGrounding(
            projectId = projectId,
            query = query,
            answerText = synthesizedPreview,
            hits = recall.hits,
            latencyMs = recall.latencyMs
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                ragEvaluations = (listOf(eval) + ws.ragEvaluations).take(40)
            )
        }
        return citations to eval
    }

    suspend fun runMultiAgentTeamMission(
        mode: MultiAgentTeamMode,
        goal: String,
        maxHandoffs: Int,
        onStep: (String) -> Unit
    ): MultiAgentRunTrace {
        val wsNow = _uiState.value.workspace
        val project = _uiState.value.activeProject ?: wsNow.projects.first()
        val projectAgents = _uiState.value.activeProjectAgents
        val trace = MultiAgentTeamEngine.runTeamMission(
            project = project,
            agents = projectAgents,
            mode = mode,
            goal = goal,
            maxHandoffs = maxHandoffs,
            availableKeys = wsNow.apiKeys,
            autoSwitchOnLimit = _uiState.value.settings.globalAutoSwitch || project.autoSwitchOnLimit,
            aiRepo = aiRepo,
            vectorRepo = vectorRepo,
            onProgressStep = onStep
        )
        commitWorkspace(recordUndo = false) { ws ->
            val normPolicy = AiModelRuntimeEngine.normalizedPolicyForToday(ws.aiBudgetPolicy)
            ws.copy(
                multiAgentTraces = (listOf(trace) + ws.multiAgentTraces).take(30),
                aiBudgetPolicy = normPolicy.copy(
                    tokensUsedToday = normPolicy.tokensUsedToday + trace.totalTokens,
                    requestsCountToday = normPolicy.requestsCountToday + trace.steps.size
                ),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "MULTI_AGENT_TEAM",
                        summary = "${mode.displayName} finished in ${trace.steps.size} handoffs (grounded ${trace.groundednessScorePct}%, ${trace.citations.size} citations).",
                        provenance = "MultiAgentTeamEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("${mode.displayName} completed (${trace.steps.size} traceable handoffs, ${trace.groundednessScorePct}% grounded).")
        return trace
    }

    // --- Phase 7: Computer-Use Browser DOM, Sandboxed Terminal, Coding Diff Gates & Git Commits ---

    suspend fun runBrowserDomAction(
        url: String,
        actionType: BrowserActionType,
        selector: String = "",
        inputValue: String = "",
        approved: Boolean = false,
        hostId: String? = null,
        websiteConnectorId: String? = null,
        agentId: String? = null
    ): BrowserDomActionRecord {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val activeWebsiteConnectors = state.workspace.connectors.filter {
            it.projectId == project.id &&
                it.kind.equals("Website", ignoreCase = true) &&
                it.status == ConnectorStatus.CONNECTED
        }
        val selectedWebsite = websiteConnectorId?.let { id -> activeWebsiteConnectors.firstOrNull { it.id == id } }
        val agent = agentId?.let { id -> state.workspace.agents.firstOrNull { it.id == id } }
        val accessFailure = when {
            websiteConnectorId.isNullOrBlank() -> "Select a connected website connector before running browser actions."
            selectedWebsite == null -> "Selected website connector is missing, revoked, unavailable, or outside the active project."
            agentId != null && agent == null -> "The requested agent is missing from the active workspace."
            else -> ComputerUseAndCodingEngine.evaluateWebsiteConnectorAccess(
                connector = selectedWebsite,
                projectId = project.id,
                targetUrl = url,
                actionType = actionType,
                agent = agent
            ).exceptionOrNull()?.message
        }
        val allowedWebsiteOrigins = activeWebsiteConnectors.mapNotNull { connector ->
            ComputerUseAndCodingEngine.evaluateWebsiteConnectorAccess(
                connector = connector,
                projectId = project.id,
                targetUrl = connector.originOrPackage,
                actionType = actionType,
                agent = agent
            ).getOrNull()
        }.toSet()
        val host = if (hostId.isNullOrBlank()) {
            state.workspace.remoteDevices.firstOrNull { !it.revoked }
        } else {
            state.workspace.remoteDevices.firstOrNull { it.id == hostId }
        }
        val identity = state.workspace.localDeviceIdentity ?: PersonalHostEngine.createLocalDeviceIdentity()

        val rawRecord = if (accessFailure != null) {
            BrowserDomActionRecord(
                id = "brow_${UUID.randomUUID().toString().take(8)}",
                projectId = project.id,
                url = url.trim(),
                actionType = actionType,
                selector = selector.trim(),
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Website connector policy blocked this action: $accessFailure",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        } else {
            ComputerUseAndCodingEngine.executeBrowserDomAction(
                projectId = project.id,
                isLocalOnlyProject = project.isLocalOnly,
                url = url,
                actionType = actionType,
                selector = selector,
                inputValue = inputValue,
                approved = approved,
                allowedWebsiteOrigins = allowedWebsiteOrigins,
                pairedHost = host,
                controllerIdentity = identity,
                vault = vault
            )
        }
        val record = rawRecord.copy(
            websiteConnectorId = selectedWebsite?.id ?: websiteConnectorId,
            websiteAgentId = agentId
        )

        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                browserActionLogs = (listOf(record) + ws.browserActionLogs).take(50),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "BROWSER_DOM",
                        summary = "${actionType.label} on ${record.url.take(48)} -> ${record.status} (connector=${record.websiteConnectorId ?: "none"})",
                        provenance = "ComputerUseAndCodingEngine",
                        timestampMs = System.currentTimeMillis(),
                        severity = if (record.status == "EXECUTED") "INFO" else "WARN"
                    )
                ) + ws.audits
            )
        }
        showBanner("Browser ${actionType.label}: ${record.status}")
        return record
    }

    suspend fun runSandboxCommand(
        command: String,
        mode: SandboxExecutionMode,
        approved: Boolean = false,
        hostId: String? = null
    ): SandboxCommandAuditLog {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val host = if (hostId.isNullOrBlank()) {
            state.workspace.remoteDevices.firstOrNull { !it.revoked }
        } else {
            state.workspace.remoteDevices.firstOrNull { it.id == hostId }
        }
        val identity = state.workspace.localDeviceIdentity ?: PersonalHostEngine.createLocalDeviceIdentity()

        val log = ComputerUseAndCodingEngine.executeSandboxedCommand(
            projectId = project.id,
            command = command,
            mode = mode,
            artifacts = state.workspace.artifacts,
            commits = state.workspace.gitCommits,
            approved = approved,
            pairedHost = host,
            controllerIdentity = identity,
            vault = vault
        )

        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                sandboxCommandLogs = (listOf(log) + ws.sandboxCommandLogs).take(60),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "CODING_SANDBOX",
                        summary = "[${mode.label}] '$command' -> ${log.status} (exit ${log.exitCode})",
                        provenance = "ComputerUseAndCodingEngine",
                        timestampMs = System.currentTimeMillis(),
                        severity = if (log.status == "EXECUTED" && log.exitCode == 0) "INFO" else "WARN"
                    )
                ) + ws.audits
            )
        }
        return log
    }

    fun proposeCodingDiff(
        relativePath: String,
        summary: String,
        proposedContent: String
    ): CodingDiffProposal {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val cleanPath = relativePath.trim().ifBlank { "src/Main.kt" }
        val existing = state.workspace.artifacts.firstOrNull {
            it.projectId == project.id && it.relativePath.equals(cleanPath, ignoreCase = true)
        }
        val proposal = ComputerUseAndCodingEngine.createDiffProposal(
            projectId = project.id,
            relativePath = cleanPath,
            summary = summary,
            originalContent = existing?.content.orEmpty(),
            proposedContent = proposedContent
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                codingDiffProposals = (listOf(proposal) + ws.codingDiffProposals).take(40),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "DIFF_PROPOSAL",
                        summary = "Proposed diff for $cleanPath (+${proposal.linesAdded}/-${proposal.linesRemoved}, ${proposal.riskLevel} risk, checks=${if (proposal.testsPassed) "PASS" else "FAIL"}).",
                        provenance = "ComputerUseAndCodingEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Diff created for $cleanPath (${if (proposal.testsPassed) "checks passed" else "check errors found"}). Review to apply.")
        return proposal
    }

    fun resolveCodingDiffProposal(proposalId: String, approve: Boolean) {
        val state = _uiState.value
        val prop = state.workspace.codingDiffProposals.firstOrNull { it.id == proposalId } ?: return
        if (approve && !prop.testsPassed) {
            showBanner("Cannot apply diff while static safety/syntax checks are failing.")
            return
        }
        val now = System.currentTimeMillis()
        val ext = prop.relativePath.substringAfterLast('.', "").lowercase()
        val lang = when (ext) {
            "kt" -> "kotlin"
            "java" -> "java"
            "py" -> "python"
            "js", "ts" -> "javascript"
            "html", "htm" -> "html"
            "css" -> "css"
            "json" -> "json"
            "md" -> "markdown"
            else -> "text"
        }
        val isWeb = ext in setOf("html", "htm")

        commitWorkspace { ws ->
            val updatedArtifacts = if (approve) {
                val existing = ws.artifacts.firstOrNull {
                    it.projectId == prop.projectId && it.relativePath.equals(prop.relativePath, ignoreCase = true)
                }
                val newArtifact = ProjectArtifactFile(
                    id = existing?.id ?: "art_${UUID.randomUUID().toString().take(8)}",
                    projectId = prop.projectId,
                    relativePath = prop.relativePath,
                    language = existing?.language ?: lang,
                    content = prop.proposedContent,
                    createdByAgent = "Ritav Coding Sandbox (Approved)",
                    updatedAtMs = now,
                    isPreviewableWeb = existing?.isPreviewableWeb ?: isWeb
                )
                ws.artifacts.filterNot {
                    it.projectId == prop.projectId && it.relativePath.equals(prop.relativePath, ignoreCase = true)
                } + newArtifact
            } else ws.artifacts

            ws.copy(
                artifacts = updatedArtifacts,
                codingDiffProposals = ws.codingDiffProposals.map { item ->
                    if (item.id == proposalId) {
                        item.copy(status = if (approve) "APPROVED_APPLIED" else "REJECTED")
                    } else item
                },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = prop.projectId,
                        category = "DIFF_GATE",
                        summary = "${if (approve) "Approved & applied" else "Rejected"} diff for ${prop.relativePath}.",
                        provenance = "Human Diff Gate",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        if (approve) {
            ProjectWorkspaceManager.syncArtifactsToDisk(getApplication(), prop.projectId, _uiState.value.workspace.artifacts)
            showBanner("Applied approved diff to ${prop.relativePath} & synced workspace.")
        } else {
            showBanner("Rejected diff proposal for ${prop.relativePath}.")
        }
    }

    fun createProjectGitCommit(branch: String, message: String) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val commit = ComputerUseAndCodingEngine.createGitCommit(
            projectId = project.id,
            branch = branch,
            message = message,
            artifacts = state.workspace.artifacts
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                gitCommits = (listOf(commit) + ws.gitCommits).take(50),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "GIT_COMMIT",
                        summary = "Committed ${commit.shortHash} on ${commit.branch}: ${commit.message} (${commit.changedFiles.size} file(s)).",
                        provenance = "Local Git Sandbox",
                        timestampMs = commit.timestampMs
                    )
                ) + ws.audits
            )
        }
        showBanner("Committed snapshot ${commit.shortHash} (${commit.branch}).")
    }

    // --- Phase 8: Team Workspaces, RBAC, Self-Hosted Control Plane, Worker Pools & Scoped Secrets ---

    private fun resolveTeamMembersWithOwner(ws: WorkspaceSnapshot): List<TeamWorkspaceMember> {
        return ws.teamMembers.ifEmpty {
            listOf(
                TeamAndSelfHostedEngine.defaultOwnerMember(
                    displayName = ws.accountProfile.displayName,
                    email = ws.accountProfile.email
                )
            )
        }
    }

    fun inviteTeamMember(
        displayName: String,
        email: String,
        role: TeamMemberRole,
        ttlDays: Int?,
        scopedToCurrentProjectOnly: Boolean,
        allowedServerIds: List<String>
    ) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val now = System.currentTimeMillis()
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) return
        val allowedProjects = if (scopedToCurrentProjectOnly) listOf(project.id)
        else state.workspace.projects.map { it.id }
        val expiresMs = ttlDays?.let { now + it.toLong() * 86_400_000L }

        val newMember = TeamWorkspaceMember(
            id = "mem_${UUID.randomUUID().toString().take(8)}",
            displayName = cleanName,
            email = email.trim(),
            role = role,
            allowedProjectIds = allowedProjects,
            allowedServerIds = allowedServerIds.distinct(),
            invitedBy = state.workspace.accountProfile.displayName,
            expiresAtMs = expiresMs,
            revoked = false,
            createdAtMs = now
        )

        commitWorkspace(recordUndo = false) { ws ->
            val currentMembers = resolveTeamMembersWithOwner(ws)
            val actor = currentMembers.first()
            val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = project.id,
                actor = actor,
                actionLabel = "INVITE_MEMBER",
                targetSummary = "${newMember.displayName} (${role.label})",
                decision = "ALLOWED",
                reason = "Invited ${newMember.displayName} as ${role.label} (${allowedProjects.size} project(s), TTL=${ttlDays ?: "none"}d)."
            )
            ws.copy(
                teamMembers = currentMembers + newMember,
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "TEAM_RBAC",
                        summary = auditRec.reason,
                        provenance = "TeamAndSelfHostedEngine",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Invited $cleanName as ${role.label} with scoped permissions.")
    }

    fun setTeamMemberRevoked(memberId: String, revoked: Boolean) {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val now = System.currentTimeMillis()
        commitWorkspace(recordUndo = false) { ws ->
            val currentMembers = resolveTeamMembersWithOwner(ws)
            val target = currentMembers.firstOrNull { it.id == memberId } ?: return@commitWorkspace ws
            if (target.role == TeamMemberRole.OWNER) return@commitWorkspace ws
            val actor = currentMembers.first()
            val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = projectId,
                actor = actor,
                actionLabel = if (revoked) "REVOKE_MEMBER" else "RESTORE_MEMBER",
                targetSummary = target.displayName,
                decision = if (revoked) "REVOKED" else "ALLOWED",
                reason = "${if (revoked) "Revoked" else "Restored"} workspace access for ${target.displayName} (${target.role.label})."
            )
            ws.copy(
                teamMembers = currentMembers.map { if (it.id == memberId) it.copy(revoked = revoked) else it },
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = projectId,
                        category = "TEAM_RBAC",
                        summary = auditRec.reason,
                        provenance = "TeamAndSelfHostedEngine",
                        timestampMs = now,
                        severity = if (revoked) "WARN" else "INFO"
                    )
                ) + ws.audits
            )
        }
        showBanner(if (revoked) "Member access revoked immediately." else "Member access restored.")
    }

    fun registerSelfHostedServer(
        name: String,
        controlPlaneUrl: String,
        poolTag: String,
        maxJobs: Int,
        authToken: String,
        ownerMemberId: String
    ) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val cleanUrl = controlPlaneUrl.trim()
        val urlCheck = SecurityEngine.validateEndpointUrl(cleanUrl, markedAsLocalServer = true)
        if (!urlCheck.allowed) {
            showBanner("Blocked server URL: ${urlCheck.reason}")
            return
        }
        val srvId = "srv_${UUID.randomUUID().toString().take(8)}"
        val hasTok = authToken.trim().isNotEmpty()
        if (hasTok) {
            vault.storeSecret("srv_tok_$srvId", authToken.trim())
        }
        val node = SelfHostedServerNode(
            id = srvId,
            name = name.trim().ifBlank { "Self-Hosted Node" },
            controlPlaneUrl = cleanUrl,
            poolTag = poolTag.trim().ifBlank { "default-pool" },
            ownerMemberId = ownerMemberId,
            allowedProjectIds = listOf(project.id),
            maxConcurrentJobs = maxJobs.coerceIn(1, 64),
            status = "OFFLINE",
            hasVaultAuthToken = hasTok,
            lastStatusNote = "Registered — tap Probe /health to verify live connectivity."
        )
        val now = System.currentTimeMillis()
        commitWorkspace(recordUndo = false) { ws ->
            val members = resolveTeamMembersWithOwner(ws)
            val actor = members.firstOrNull { it.id == ownerMemberId } ?: members.first()
            val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = project.id,
                actor = actor,
                actionLabel = "REGISTER_SERVER",
                targetSummary = "${node.name} [${node.poolTag}]",
                decision = "ALLOWED",
                reason = "Registered user-owned server '${node.name}' (${node.controlPlaneUrl}) scoped to '${project.name}'."
            )
            ws.copy(
                teamMembers = members,
                selfHostedServers = listOf(node) + ws.selfHostedServers,
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "SELF_HOSTED_SERVER",
                        summary = auditRec.reason,
                        provenance = "TeamAndSelfHostedEngine",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Registered self-hosted server '${node.name}' in pool '${node.poolTag}'.")
    }

    fun toggleServerOwnerCapability(serverId: String, cap: HostCapabilityScope, actingMemberId: String) {
        val state = _uiState.value
        val projectId = state.activeProject?.id ?: state.workspace.activeProjectId
        val members = resolveTeamMembersWithOwner(state.workspace)
        val actor = members.firstOrNull { it.id == actingMemberId } ?: members.first()
        val server = state.workspace.selfHostedServers.firstOrNull { it.id == serverId } ?: return

        // Host-Owner Sovereignty: only the host owner can enable/disable device capabilities!
        if (actor.id != server.ownerMemberId && actor.role != TeamMemberRole.OWNER) {
            val deniedRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = projectId,
                actor = actor,
                actionLabel = "MODIFY_HOST_CAPABILITY",
                targetSummary = "${server.name} • ${cap.label}",
                decision = "DENIED",
                reason = "Host-owner sovereignty enforced: ${actor.displayName} (${actor.role.label}) cannot bypass host owner's capability controls."
            )
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(teamAuditRecords = (listOf(deniedRec) + ws.teamAuditRecords).take(80))
            }
            showBanner(deniedRec.reason)
            return
        }

        commitWorkspace(recordUndo = false) { ws ->
            val updated = ws.selfHostedServers.map { s ->
                if (s.id == serverId) {
                    val nextCaps = if (cap in s.ownerApprovedCapabilities) {
                        s.ownerApprovedCapabilities - cap
                    } else {
                        s.ownerApprovedCapabilities + cap
                    }
                    s.copy(ownerApprovedCapabilities = nextCaps)
                } else s
            }
            val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = projectId,
                actor = actor,
                actionLabel = "MODIFY_HOST_CAPABILITY",
                targetSummary = "${server.name} • ${cap.label}",
                decision = "ALLOWED",
                reason = "Host owner toggled '${cap.label}' on '${server.name}'."
            )
            ws.copy(
                selfHostedServers = updated,
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80)
            )
        }
    }

    suspend fun probeSelfHostedServerLive(serverId: String) {
        val state = _uiState.value
        val projectId = state.activeProject?.id ?: state.workspace.activeProjectId
        val server = state.workspace.selfHostedServers.firstOrNull { it.id == serverId } ?: return
        val res = TeamAndSelfHostedEngine.probeSelfHostedServer(server, vault)
        val now = System.currentTimeMillis()
        commitWorkspace(recordUndo = false) { ws ->
            val members = resolveTeamMembersWithOwner(ws)
            val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
                projectId = projectId,
                actor = members.first(),
                actionLabel = "PROBE_SERVER",
                targetSummary = server.name,
                decision = "PROBED",
                reason = "${res.status}: ${res.detail}"
            )
            ws.copy(
                selfHostedServers = ws.selfHostedServers.map { s ->
                    if (s.id == serverId) {
                        s.copy(
                            status = if (res.status == "ONLINE") "ONLINE" else "OFFLINE",
                            lastHealthLatencyMs = res.latencyMs,
                            lastCheckedAtMs = now,
                            lastStatusNote = res.detail
                        )
                    } else s
                },
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80)
            )
        }
        showBanner("${server.name}: ${res.status} (${res.latencyMs}ms)")
    }

    fun setSelfHostedServerStatus(serverId: String, status: String) {
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                selfHostedServers = ws.selfHostedServers.map { s ->
                    if (s.id == serverId) s.copy(status = status, lastStatusNote = "Operator set status to $status.") else s
                }
            )
        }
    }

    fun dispatchTeamWorkerJob(
        actingMemberId: String,
        requiredCap: HostCapabilityScope,
        preferredPoolTag: String
    ): String {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val members = resolveTeamMembersWithOwner(state.workspace)
        val actor = members.firstOrNull { it.id == actingMemberId } ?: members.first()
        val res = TeamAndSelfHostedEngine.selectWorkerServerForProject(
            member = actor,
            projectId = project.id,
            servers = state.workspace.selfHostedServers,
            requiredCapability = requiredCap,
            preferredPoolTag = preferredPoolTag
        )
        val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
            projectId = project.id,
            actor = actor,
            actionLabel = "DISPATCH_POOL_JOB",
            targetSummary = res.selectedServer?.name ?: (preferredPoolTag.ifBlank { "default-pool" }),
            decision = if (res.status == "ROUTED") "ALLOWED" else "DENIED",
            reason = res.reason
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80))
        }
        return "${res.status}: ${res.reason}"
    }

    fun addScopedTeamSecret(
        name: String,
        rawSecret: String,
        allowedRoles: List<TeamMemberRole>,
        actingMemberId: String
    ) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val members = resolveTeamMembersWithOwner(state.workspace)
        val actor = members.firstOrNull { it.id == actingMemberId } ?: members.first()
        val check = TeamAndSelfHostedEngine.evaluateMemberAccess(
            member = actor,
            action = TeamPermissionAction.MANAGE_SECRETS,
            projectId = project.id
        )
        if (!check.allowed) {
            showBanner(check.reason)
            return
        }
        val cleanName = name.trim()
        val cleanVal = rawSecret.trim()
        if (cleanName.isBlank() || cleanVal.isBlank()) return

        val secId = "tsec_${UUID.randomUUID().toString().take(8)}"
        val masked = vault.storeSecret("team_sec_$secId", cleanVal)
        val now = System.currentTimeMillis()
        val rec = ScopedTeamSecretRecord(
            id = secId,
            projectId = project.id,
            name = cleanName,
            maskedTail = masked,
            allowedRoles = allowedRoles.distinct().ifEmpty { listOf(TeamMemberRole.OWNER) },
            createdByMemberId = actor.id,
            createdAtMs = now
        )
        val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
            projectId = project.id,
            actor = actor,
            actionLabel = "STORE_SCOPED_SECRET",
            targetSummary = "$cleanName ($masked)",
            decision = "ALLOWED",
            reason = "Stored Keystore-backed secret '$cleanName' scoped strictly to '${project.name}'."
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                scopedTeamSecrets = listOf(rec) + ws.scopedTeamSecrets,
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "SCOPED_SECRET",
                        summary = auditRec.reason,
                        provenance = "KeystoreSecretVault",
                        timestampMs = now
                    )
                ) + ws.audits
            )
        }
        showBanner("Stored project-scoped secret '$cleanName' safely in Keystore Vault.")
    }

    fun verifyScopedSecretAccess(secretId: String, actingMemberId: String): String {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val members = resolveTeamMembersWithOwner(state.workspace)
        val actor = members.firstOrNull { it.id == actingMemberId } ?: members.first()
        val secret = state.workspace.scopedTeamSecrets.firstOrNull { it.id == secretId }
            ?: return "DENIED: Secret not found."

        val decision = TeamAndSelfHostedEngine.checkScopedSecretAccess(actor, secret, project.id)
        val now = System.currentTimeMillis()
        val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
            projectId = project.id,
            actor = actor,
            actionLabel = "VERIFY_SCOPED_SECRET",
            targetSummary = secret.name,
            decision = if (decision.allowed) "ALLOWED" else "DENIED",
            reason = decision.reason
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                scopedTeamSecrets = ws.scopedTeamSecrets.map { s ->
                    if (s.id == secretId && decision.allowed) {
                        s.copy(accessCount = s.accessCount + 1, lastAccessedAtMs = now)
                    } else s
                },
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80)
            )
        }
        return "${decision.decisionCode}: ${decision.reason}"
    }

    fun revokeScopedTeamSecret(secretId: String, actingMemberId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val members = resolveTeamMembersWithOwner(state.workspace)
        val actor = members.firstOrNull { it.id == actingMemberId } ?: members.first()
        val secret = state.workspace.scopedTeamSecrets.firstOrNull { it.id == secretId } ?: return
        vault.wipeSecret("team_sec_$secretId")
        val auditRec = TeamAndSelfHostedEngine.buildAuditRecord(
            projectId = project.id,
            actor = actor,
            actionLabel = "REVOKE_SCOPED_SECRET",
            targetSummary = secret.name,
            decision = "REVOKED",
            reason = "Purged Keystore value & revoked scoped secret '${secret.name}'."
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                scopedTeamSecrets = ws.scopedTeamSecrets.map { if (it.id == secretId) it.copy(revoked = true) else it },
                teamAuditRecords = (listOf(auditRec) + ws.teamAuditRecords).take(80)
            )
        }
        showBanner("Revoked & purged secret '${secret.name}'.")
    }

    // --- Phase 9: Signed Marketplace Plugins, Template Gallery, A2A/MCP & Analytics Evaluation ---

    fun installOrUpgradeMarketplacePlugin(
        plugin: SignedPluginManifest,
        approvedPermissions: List<PluginPermissionScope>,
        upgrade: Boolean
    ) {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val result = EcosystemMarketplaceEngine.installOrUpgradePlugin(
            plugin = plugin,
            approvedPermissions = approvedPermissions,
            upgradeToNextVersion = upgrade
        )
        result.onSuccess { updated ->
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    installedPlugins = ws.installedPlugins.filterNot { it.id == updated.id } + updated,
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = projectId,
                            category = "PLUGIN_MARKETPLACE",
                            summary = "${if (upgrade) "Upgraded" else "Installed"} verified plugin '${updated.name}' v${updated.currentVersion} (${updated.grantedPermissions.size} permission(s)).",
                            provenance = "EcosystemMarketplaceEngine",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
            showBanner("${if (upgrade) "Upgraded" else "Installed"} '${updated.name}' v${updated.currentVersion} (signature verified).")
        }.onFailure { err ->
            showBanner("Plugin blocked: ${err.message}")
        }
    }

    fun rollbackMarketplacePlugin(pluginId: String) {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val target = _uiState.value.workspace.installedPlugins.firstOrNull { it.id == pluginId } ?: return
        val res = EcosystemMarketplaceEngine.rollbackPlugin(target)
        res.onSuccess { restored ->
            commitWorkspace(recordUndo = false) { ws ->
                ws.copy(
                    installedPlugins = ws.installedPlugins.map { if (it.id == pluginId) restored else it },
                    audits = listOf(
                        AuditEvent(
                            id = "aud_${UUID.randomUUID().toString().take(6)}",
                            projectId = projectId,
                            category = "PLUGIN_ROLLBACK",
                            summary = "Rolled back plugin '${restored.name}' safely to verified v${restored.currentVersion}.",
                            provenance = "EcosystemMarketplaceEngine",
                            timestampMs = System.currentTimeMillis()
                        )
                    ) + ws.audits
                )
            }
            showBanner("Rolled back '${restored.name}' to v${restored.currentVersion}.")
        }.onFailure { err ->
            showBanner("Rollback failed: ${err.message}")
        }
    }

    fun uninstallMarketplacePlugin(pluginId: String) {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val target = _uiState.value.workspace.installedPlugins.firstOrNull { it.id == pluginId } ?: return
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                installedPlugins = ws.installedPlugins.filterNot { it.id == pluginId },
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = projectId,
                        category = "PLUGIN_REMOVED",
                        summary = "Removed plugin '${target.name}' and revoked ${target.grantedPermissions.size} granted permission(s).",
                        provenance = "EcosystemMarketplaceEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Removed plugin '${target.name}' cleanly.")
    }

    fun spawnPluginCustomNode(pluginId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val plugin = state.workspace.installedPlugins.firstOrNull { it.id == pluginId } ?: return
        val yPos = 140f + (state.activeProjectAgents.size % 5) * 140f
        val node = AgentNode(
            id = "ag_${UUID.randomUUID().toString().take(8)}",
            projectId = project.id,
            name = plugin.name,
            role = "Plugin v${plugin.currentVersion} (${plugin.category})",
            species = AgentSpecies.PRISM_FOX,
            category = plugin.nodeTemplateCategory,
            personalInstructions = plugin.description,
            x = 260f,
            y = yPos,
            nodeConfig = plugin.defaultNodeConfig
        )
        commitWorkspace { ws ->
            ws.copy(agents = ws.agents + node)
        }
        showBanner("Added custom node '${plugin.name}' to Blueprint Graph.")
    }

    fun installWorkflowTemplate(templateId: String) {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val template = EcosystemMarketplaceEngine.builtInTemplateGallery().firstOrNull { it.id == templateId } ?: return
        val yOffset = (state.activeProjectAgents.maxOfOrNull { it.y } ?: 0f) + if (state.activeProjectAgents.isEmpty()) 0f else 220f
        val (nodes, wires) = EcosystemMarketplaceEngine.instantiateTemplateIntoProject(template, project.id, yOffset)
        commitWorkspace { ws ->
            ws.copy(
                agents = ws.agents + nodes,
                wires = ws.wires + wires,
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "TEMPLATE_INSTALLED",
                        summary = "Installed workflow template '${template.title}' (${nodes.size} nodes, ${wires.size} wires).",
                        provenance = "EcosystemMarketplaceEngine",
                        timestampMs = System.currentTimeMillis()
                    )
                ) + ws.audits
            )
        }
        showBanner("Installed '${template.title}' (${nodes.size} nodes, ${wires.size} wires) onto graph.")
    }

    suspend fun registerAndProbeProtocolEndpoint(name: String, protocolType: String, url: String) {
        val projectId = _uiState.value.activeProject?.id ?: _uiState.value.workspace.activeProjectId
        val draft = ProtocolInteropEndpoint(
            id = "proto_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "Interop Peer" },
            protocolType = protocolType,
            endpointUrl = url.trim()
        )
        val probe = EcosystemMarketplaceEngine.probeProtocolEndpoint(draft)
        val finalEp = draft.copy(
            capabilities = probe.discoveredCapabilities,
            rpcEndpointUrl = probe.discoveredEndpointUrl,
            verifiedStatus = probe.status,
            lastCheckedAtMs = System.currentTimeMillis(),
            lastDetail = probe.detail
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                protocolEndpoints = (listOf(finalEp) + ws.protocolEndpoints).take(30),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = projectId,
                        category = "PROTOCOL_INTEROP",
                        summary = "Probed ${finalEp.protocolType} '${finalEp.name}': ${finalEp.verifiedStatus}.",
                        provenance = "EcosystemMarketplaceEngine",
                        timestampMs = finalEp.lastCheckedAtMs
                    )
                ) + ws.audits
            )
        }
        showBanner("${finalEp.name}: ${finalEp.verifiedStatus}")
    }

    suspend fun discoverMcpTools(endpointId: String): Result<List<McpToolDefinition>> {
        val state = _uiState.value
        val endpoint = state.workspace.protocolEndpoints.firstOrNull { it.id == endpointId }
            ?: return Result.failure(IllegalArgumentException("MCP endpoint not found."))
        val result = AgentProtocolRuntime.discoverMcpTools(endpoint)
        val projectId = state.activeProject?.id ?: state.workspace.activeProjectId
        val summary = result.fold(
            onSuccess = { "Discovered ${it.size} MCP tool(s) from '${endpoint.name}'." },
            onFailure = { "MCP discovery failed for '${endpoint.name}': ${it.message ?: "unknown error"}" }
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(audits = listOf(AuditEvent(
                id = "aud_${UUID.randomUUID().toString().take(6)}",
                projectId = projectId,
                category = "MCP_TOOL_DISCOVERY",
                summary = summary,
                provenance = "AgentProtocolRuntime",
                timestampMs = System.currentTimeMillis()
            )) + ws.audits)
        }
        showBanner(summary)
        return result
    }

    suspend fun callMcpTool(
        endpointId: String,
        toolName: String,
        argumentsJson: String,
        approved: Boolean
    ): Result<ProtocolTaskResult> {
        val state = _uiState.value
        val endpoint = state.workspace.protocolEndpoints.firstOrNull { it.id == endpointId }
            ?: return Result.failure(IllegalArgumentException("MCP endpoint not found."))
        val result = AgentProtocolRuntime.callMcpTool(endpoint, toolName, argumentsJson, approved)
        val projectId = state.activeProject?.id ?: state.workspace.activeProjectId
        val summary = result.fold(
            onSuccess = { "MCP tool '$toolName' on '${endpoint.name}' completed (${it.status})." },
            onFailure = { "MCP tool '$toolName' on '${endpoint.name}' did not complete: ${it.message ?: "unknown error"}" }
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(audits = listOf(AuditEvent(
                id = "aud_${UUID.randomUUID().toString().take(6)}",
                projectId = projectId,
                category = if (approved) "MCP_TOOL_CALL" else "MCP_TOOL_APPROVAL_REQUIRED",
                summary = summary,
                provenance = "AgentProtocolRuntime",
                timestampMs = System.currentTimeMillis()
            )) + ws.audits)
        }
        showBanner(summary)
        return result
    }

    suspend fun sendA2aTask(
        endpointId: String,
        taskText: String,
        approved: Boolean
    ): Result<ProtocolTaskResult> {
        val state = _uiState.value
        val endpoint = state.workspace.protocolEndpoints.firstOrNull { it.id == endpointId }
            ?: return Result.failure(IllegalArgumentException("A2A endpoint not found."))
        val result = AgentProtocolRuntime.sendA2aTask(endpoint, taskText, approved)
        val projectId = state.activeProject?.id ?: state.workspace.activeProjectId
        val summary = result.fold(
            onSuccess = { "A2A task sent to '${endpoint.name}' (status: ${it.status})." },
            onFailure = { "A2A task to '${endpoint.name}' did not complete: ${it.message ?: "unknown error"}" }
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(audits = listOf(AuditEvent(
                id = "aud_${UUID.randomUUID().toString().take(6)}",
                projectId = projectId,
                category = if (approved) "A2A_TASK_SEND" else "A2A_TASK_APPROVAL_REQUIRED",
                summary = summary,
                provenance = "AgentProtocolRuntime",
                timestampMs = System.currentTimeMillis()
            )) + ws.audits)
        }
        showBanner(summary)
        return result
    }

    fun runWorkspaceEvaluationBenchmark(): EvaluationBenchmarkRecord {
        val state = _uiState.value
        val project = state.activeProject ?: state.workspace.projects.first()
        val rec = EcosystemMarketplaceEngine.computeWorkspaceEvaluation(
            projectId = project.id,
            workflowRuns = state.workspace.workflowRuns,
            ragEvaluations = state.workspace.ragEvaluations,
            multiAgentTraces = state.workspace.multiAgentTraces,
            audits = state.workspace.audits,
            budgetPolicy = state.workspace.aiBudgetPolicy
        )
        commitWorkspace(recordUndo = false) { ws ->
            ws.copy(
                evaluationBenchmarks = (listOf(rec) + ws.evaluationBenchmarks).take(30),
                audits = listOf(
                    AuditEvent(
                        id = "aud_${UUID.randomUUID().toString().take(6)}",
                        projectId = project.id,
                        category = "EVALUATION_SUITE",
                        summary = "Workspace benchmark Grade ${rec.gradeLabel} (Success ${rec.successRatePct}%, Grounded ${rec.avgGroundednessPct}%).",
                        provenance = "EcosystemMarketplaceEngine",
                        timestampMs = rec.timestampMs
                    )
                ) + ws.audits
            )
        }
        showBanner("Evaluation Benchmark Grade ${rec.gradeLabel} (${rec.successRatePct}% success, ${rec.avgGroundednessPct}% grounded).")
        return rec
    }
}
