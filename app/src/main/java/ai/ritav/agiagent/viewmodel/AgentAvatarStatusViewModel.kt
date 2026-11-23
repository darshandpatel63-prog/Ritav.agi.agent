package ai.ritav.agiagent.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.NodeCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Explicit real-time processing status reflected by the cute animated Ritavino agent avatars.
 */
enum class AgentProcessingStatus(
    val label: String,
    val defaultCaption: String
) {
    IDLE("Idle", "Calm standby • ready for your next prompt"),
    THINKING("Thinking", "Reasoning with local Room Vector DB context…"),
    EXECUTING("Executing", "Running local blueprint task step…"),
    WAITING("Waiting", "Paused for explicit user approval"),
    SLEEPING("Sleeping", "Atomic checkpoint saved • cozy sleep mode"),
    COMPLETED("Done", "Verified output delivered cleanly"),
    ERROR("Attention", "Halted safely by Zero-Trust guard")
}

data class AgentAvatarUiState(
    val agentId: String,
    val agentName: String,
    val role: String,
    val species: AgentSpecies,
    val processingStatus: AgentProcessingStatus = AgentProcessingStatus.IDLE,
    val statusCaption: String = AgentProcessingStatus.IDLE.defaultCaption,
    val progress: Float = 0f,
    val isLiveFlowRunning: Boolean = false
)

data class AgentAvatarDeckState(
    val avatars: List<AgentAvatarUiState> = emptyList(),
    val featuredAgentId: String = ""
) {
    val featuredAvatar: AgentAvatarUiState?
        get() = avatars.firstOrNull { it.agentId == featuredAgentId } ?: avatars.firstOrNull()
}

/**
 * Dedicated ViewModel managing live animated processing statuses ('Idle', 'Thinking', 'Executing', etc.)
 * for Ritavino cute animated agent avatars.
 */
class AgentAvatarStatusViewModel : ViewModel() {

    private val _deckState = MutableStateFlow(AgentAvatarDeckState())
    val deckState: StateFlow<AgentAvatarDeckState> = _deckState.asStateFlow()

    // Keeps user-triggered preview overrides intact unless cleared or live streaming starts
    private val manualOverrides = mutableMapOf<String, Pair<AgentProcessingStatus, String>>()
    private var demoFlowJob: Job? = null

    fun syncFromWorkspaceAgents(
        agents: List<AgentNode>,
        streamingAgentId: String?,
        streamingStageLabel: String = ""
    ) {
        val realAgents = agents.filter { it.category == NodeCategory.AGENT }
        if (realAgents.isEmpty()) return

        _deckState.update { current ->
            val mapped = realAgents.map { ag ->
                val liveStatus = when {
                    streamingAgentId == ag.id && streamingStageLabel.contains("Recall", ignoreCase = true) ->
                        AgentProcessingStatus.THINKING to "Recalling semantic memories from local Room Vector DB…"
                    streamingAgentId == ag.id && streamingStageLabel.contains("Plan", ignoreCase = true) ->
                        AgentProcessingStatus.THINKING to "Planning multi-step response locally…"
                    streamingAgentId == ag.id ->
                        AgentProcessingStatus.EXECUTING to (streamingStageLabel.ifBlank { "Streaming live agent output…" })
                    manualOverrides.containsKey(ag.id) -> manualOverrides[ag.id]!!
                    else -> mapAgentStatus(ag)
                }

                val existing = current.avatars.firstOrNull { it.agentId == ag.id }
                AgentAvatarUiState(
                    agentId = ag.id,
                    agentName = ag.name,
                    role = ag.role,
                    species = ag.species,
                    processingStatus = liveStatus.first,
                    statusCaption = liveStatus.second,
                    progress = when (liveStatus.first) {
                        AgentProcessingStatus.EXECUTING -> if (existing?.isLiveFlowRunning == true) existing.progress else ag.progress.coerceIn(0.18f, 0.92f)
                        AgentProcessingStatus.THINKING -> 0.35f
                        AgentProcessingStatus.COMPLETED -> 1f
                        else -> 0f
                    },
                    isLiveFlowRunning = existing?.isLiveFlowRunning == true
                )
            }
            val nextFeatured = if (mapped.any { it.agentId == current.featuredAgentId }) {
                current.featuredAgentId
            } else {
                streamingAgentId?.takeIf { id -> mapped.any { it.agentId == id } } ?: mapped.first().agentId
            }
            current.copy(avatars = mapped, featuredAgentId = nextFeatured)
        }
    }

    fun selectFeaturedAgent(agentId: String) {
        _deckState.update { it.copy(featuredAgentId = agentId) }
    }

    fun setProcessingStatus(
        agentId: String,
        status: AgentProcessingStatus,
        caption: String? = null
    ) {
        demoFlowJob?.cancel()
        val resolvedCaption = caption ?: status.defaultCaption
        if (status == AgentProcessingStatus.IDLE) {
            manualOverrides.remove(agentId)
        } else {
            manualOverrides[agentId] = status to resolvedCaption
        }
        _deckState.update { state ->
            state.copy(
                avatars = state.avatars.map { av ->
                    if (av.agentId == agentId) {
                        av.copy(
                            processingStatus = status,
                            statusCaption = resolvedCaption,
                            progress = when (status) {
                                AgentProcessingStatus.THINKING -> 0.36f
                                AgentProcessingStatus.EXECUTING -> 0.68f
                                AgentProcessingStatus.COMPLETED -> 1f
                                else -> 0f
                            },
                            isLiveFlowRunning = false
                        )
                    } else av
                }
            )
        }
    }

    /**
     * Smoothly demonstrates the full live cognitive cycle:
     * Idle -> Thinking -> Executing (0%..100%) -> Done -> Idle.
     */
    fun triggerLiveCycleDemo(agentId: String) {
        demoFlowJob?.cancel()
        demoFlowJob = viewModelScope.launch {
            updateSingle(agentId, AgentProcessingStatus.THINKING, "Thinking • Searching local 128-dim Vector DB…", 0.22f, true)
            delay(1_400L)
            updateSingle(agentId, AgentProcessingStatus.THINKING, "Thinking • Building zero-trust execution plan…", 0.44f, true)
            delay(1_200L)
            updateSingle(agentId, AgentProcessingStatus.EXECUTING, "Executing • Running local task graph step 1/2…", 0.68f, true)
            delay(1_300L)
            updateSingle(agentId, AgentProcessingStatus.EXECUTING, "Executing • Verifying output & saving checkpoint…", 0.92f, true)
            delay(1_200L)
            updateSingle(agentId, AgentProcessingStatus.COMPLETED, "Done • Verified result delivered locally!", 1.0f, false)
            delay(1_600L)
            manualOverrides.remove(agentId)
            updateSingle(agentId, AgentProcessingStatus.IDLE, AgentProcessingStatus.IDLE.defaultCaption, 0f, false)
        }
    }

    private fun updateSingle(
        agentId: String,
        status: AgentProcessingStatus,
        caption: String,
        progress: Float,
        running: Boolean
    ) {
        manualOverrides[agentId] = status to caption
        _deckState.update { state ->
            state.copy(
                avatars = state.avatars.map { av ->
                    if (av.agentId == agentId) {
                        av.copy(
                            processingStatus = status,
                            statusCaption = caption,
                            progress = progress,
                            isLiveFlowRunning = running
                        )
                    } else av
                }
            )
        }
    }

    private fun mapAgentStatus(ag: AgentNode): Pair<AgentProcessingStatus, String> = when (ag.status) {
        AgentStatus.READY -> AgentProcessingStatus.IDLE to ag.currentTaskSummary.ifBlank { AgentProcessingStatus.IDLE.defaultCaption }
        AgentStatus.WORKING -> if (ag.progress < 0.35f) {
            AgentProcessingStatus.THINKING to ag.currentTaskSummary
        } else {
            AgentProcessingStatus.EXECUTING to ag.currentTaskSummary
        }
        AgentStatus.WAITING_PERMISSION, AgentStatus.WAITING_DEPENDENCY -> AgentProcessingStatus.WAITING to ag.currentTaskSummary
        AgentStatus.SLEEPING -> AgentProcessingStatus.SLEEPING to ag.currentTaskSummary
        AgentStatus.COMPLETED -> AgentProcessingStatus.COMPLETED to ag.currentTaskSummary
        AgentStatus.ERROR -> AgentProcessingStatus.ERROR to ag.currentTaskSummary
        AgentStatus.RECOVERING -> AgentProcessingStatus.THINKING to "Recovering from atomic checkpoint…"
        AgentStatus.PAUSED, AgentStatus.OFFLINE -> AgentProcessingStatus.IDLE to ag.currentTaskSummary
    }

    companion object {
        fun fromAgentStatus(status: AgentStatus): AgentProcessingStatus = when (status) {
            AgentStatus.READY, AgentStatus.PAUSED, AgentStatus.OFFLINE -> AgentProcessingStatus.IDLE
            AgentStatus.RECOVERING -> AgentProcessingStatus.THINKING
            AgentStatus.WORKING -> AgentProcessingStatus.EXECUTING
            AgentStatus.WAITING_PERMISSION, AgentStatus.WAITING_DEPENDENCY -> AgentProcessingStatus.WAITING
            AgentStatus.SLEEPING -> AgentProcessingStatus.SLEEPING
            AgentStatus.COMPLETED -> AgentProcessingStatus.COMPLETED
            AgentStatus.ERROR -> AgentProcessingStatus.ERROR
        }

        fun toSpiritStatus(status: AgentProcessingStatus): AgentStatus = when (status) {
            AgentProcessingStatus.IDLE -> AgentStatus.READY
            AgentProcessingStatus.THINKING -> AgentStatus.RECOVERING
            AgentProcessingStatus.EXECUTING -> AgentStatus.WORKING
            AgentProcessingStatus.WAITING -> AgentStatus.WAITING_PERMISSION
            AgentProcessingStatus.SLEEPING -> AgentStatus.SLEEPING
            AgentProcessingStatus.COMPLETED -> AgentStatus.COMPLETED
            AgentProcessingStatus.ERROR -> AgentStatus.ERROR
        }
    }
}
