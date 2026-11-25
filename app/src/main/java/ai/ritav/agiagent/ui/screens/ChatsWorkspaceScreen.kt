package ai.ritav.agiagent.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.LocalAndByokIntelligenceRepository
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.KeyState
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.domain.TaskLifecycleState
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.ui.chat.GroupWarRoomPermissionsDialog
import ai.ritav.agiagent.ui.chat.ProMaxChatBubble
import ai.ritav.agiagent.ui.chat.ProjectArtifactsAndPreviewDialog
import ai.ritav.agiagent.ui.chat.StreamingAgentBubble
import ai.ritav.agiagent.ui.chat.TaskPipelineDialog
import ai.ritav.agiagent.ui.chat.WorkspaceStudioTab
import ai.ritav.agiagent.ui.knowledge.KnowledgeHubAndTeamDialog
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.CuteProcessingAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.processingStatusColor
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.AgentAvatarStatusViewModel
import ai.ritav.agiagent.viewmodel.AgentProcessingStatus
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

@Composable
fun ChatsWorkspaceScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val agents = remember(uiState.activeProjectAgents) {
        uiState.activeProjectAgents.filter { it.category == NodeCategory.AGENT }
    }
    val groups = uiState.activeProjectGroups
    val projectTasks = uiState.activeProjectTasks
    val projectArtifacts = uiState.activeProjectArtifacts

    var showCreateGroup by remember { mutableStateOf(false) }
    var showWarRoomPermissions by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showAgentInspector by remember { mutableStateOf(false) }
    var showVectorStudio by remember { mutableStateOf(false) }
    var showKnowledgeHub by remember { mutableStateOf(false) }
    var showTaskPipeline by remember { mutableStateOf(false) }

    var showArtifactsPreviewDialog by remember { mutableStateOf(false) }
    var previewDialogInitialTab by remember { mutableStateOf(WorkspaceStudioTab.LIVE_PREVIEW) }
    var previewHtmlOverride by remember { mutableStateOf<String?>(null) }

    var messageInput by remember { mutableStateOf("") }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var lastAutoSpokenId by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        ttsEngine = instance
        onDispose {
            instance?.stop()
            instance?.shutdown()
            ttsEngine = null
        }
    }

    fun speakMessage(msgId: String, textToRead: String) {
        val engine = ttsEngine
        if (speakingMessageId == msgId) {
            engine?.stop()
            speakingMessageId = null
            return
        }
        if (engine != null && ttsReady) {
            val cleaned = textToRead
                .replace(Regex("""```[\s\S]*?```"""), " Code block attached. ")
                .replace(Regex("""[#*`>|_]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(1200)
            if (cleaned.isNotBlank()) {
                speakingMessageId = msgId
                engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, msgId)
            }
        } else {
            viewModel.showBanner("Device Text-to-Speech engine is initializing.")
        }
    }

    val voiceInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                if (uiState.voiceDuetEnabled) {
                    viewModel.sendChatMessage(spoken)
                } else {
                    messageInput = if (messageInput.isBlank()) spoken else "$messageInput $spoken"
                }
            }
        }
    }

    val activeAgent = if (!uiState.activeChatIsGroup) {
        agents.firstOrNull { it.id == uiState.activeChatThreadId } ?: agents.firstOrNull()
    } else null
    val activeGroup = if (uiState.activeChatIsGroup) {
        groups.firstOrNull { it.id == uiState.activeChatThreadId }
    } else null

    val effectiveThreadId = activeGroup?.id ?: activeAgent?.id.orEmpty()
    val threadMessages = remember(uiState.workspace.messages, effectiveThreadId) {
        uiState.workspace.messages.filter { it.threadId == effectiveThreadId }
    }
    val latestAssistantId = remember(threadMessages) {
        threadMessages.lastOrNull { !it.isUser && !it.isSystemNotice && it.reroutePayload == null }?.id
    }
    val isStreamingHere = uiState.streamingAgentId != null &&
        uiState.streamingAgentSpecies != null &&
        uiState.streamingThreadId == effectiveThreadId

    val highlightTask = remember(projectTasks, activeAgent) {
        val scoped = if (activeAgent != null) {
            projectTasks.filter { it.assignedAgentId == activeAgent.id }
        } else projectTasks
        scoped.firstOrNull { it.state != TaskLifecycleState.COMPLETED }
            ?: projectTasks.firstOrNull { it.state != TaskLifecycleState.COMPLETED }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val isImeOpen = WindowInsets.ime.getBottom(density) > 0
    LaunchedEffect(threadMessages.size, uiState.streamingPartialText.length, isImeOpen) {
        val total = threadMessages.size + if (isStreamingHere) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LaunchedEffect(latestAssistantId, uiState.voiceDuetEnabled) {
        if (uiState.voiceDuetEnabled && latestAssistantId != null && latestAssistantId != lastAutoSpokenId) {
            val newest = threadMessages.firstOrNull { it.id == latestAssistantId }
            if (newest != null) {
                lastAutoSpokenId = latestAssistantId
                val bodyOnly = newest.content.replace(Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE), "").trim()
                speakMessage(newest.id, bodyOnly)
            }
        }
    }

    val effectiveByokKey = remember(activeAgent, uiState.workspace.apiKeys, uiState.activeProject?.isLocalOnly) {
        val ag = activeAgent
        if (ag == null || uiState.activeProject?.isLocalOnly == true) {
            null
        } else if (ag.assignedKeyId == LocalAndByokIntelligenceRepository.FORCE_LOCAL_SENTINEL) {
            null
        } else {
            val activeKeys = uiState.workspace.apiKeys
                .filter { it.state != KeyState.DISABLED && it.state != KeyState.INVALID }
                .sortedBy { it.priority }
            ag.assignedKeyId?.let { id -> activeKeys.firstOrNull { it.id == id } }
                ?: activeKeys.firstOrNull { k ->
                    k.assignedRoleTags.isNotEmpty() && k.assignedRoleTags.any { tag ->
                        ag.role.contains(tag, ignoreCase = true) || ag.name.contains(tag, ignoreCase = true)
                    }
                }
                ?: activeKeys.firstOrNull { it.providerType == ag.providerType }
                ?: activeKeys.firstOrNull()
        }
    }

    val glass = LocalRitavGlass.current
    Column(modifier = Modifier.fillMaxSize()) {
        // Pro-Max Frosted Glass Thread Switcher & War-Room Command Header
        Surface(
            color = glass.dockFill,
            border = BorderStroke(1.dp, glass.dockBorder),
            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
            shadowElevation = if (glass.isDark) 10.dp else 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { showCreateGroup = true },
                        label = { Text("+ Group", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Default.Groups, null, modifier = Modifier.size(16.dp), tint = glass.neonAmber) },
                        modifier = Modifier.testTag("create_group_chip")
                    )

                    groups.forEach { grp ->
                        val selected = uiState.activeChatIsGroup && grp.id == effectiveThreadId
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.openChatThread(grp.id, isGroup = true) },
                            label = { Text("${grp.name} (${grp.memberAgentIds.size})", maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Groups, null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("group_tab_${grp.id}")
                        )
                    }

                    agents.forEach { ag ->
                        val selected = !uiState.activeChatIsGroup && ag.id == effectiveThreadId
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { viewModel.openChatThread(ag.id, isGroup = false) }
                                .testTag("chat_tab_${ag.id}"),
                            color = if (selected) glass.neonCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (selected) glass.neonCyan else MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AgentSpiritAvatar(
                                    species = ag.species,
                                    status = ag.status,
                                    size = 28.dp,
                                    reducedMotion = uiState.settings.reducedMotion,
                                    interactive = false
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(ag.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
                                    Text(ag.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Active Thread Header + Live Cute Processing Avatar (Idle / Thinking / Executing)
                val activeProcessingStatus = remember(activeAgent?.status, isStreamingHere, uiState.streamingStageLabel) {
                    if (isStreamingHere) {
                        val lower = uiState.streamingStageLabel.lowercase()
                        if ("recall" in lower || "vector" in lower || "think" in lower || "plan" in lower) {
                            AgentProcessingStatus.THINKING
                        } else {
                            AgentProcessingStatus.EXECUTING
                        }
                    } else if (activeAgent != null) {
                        AgentAvatarStatusViewModel.fromAgentStatus(activeAgent.status)
                    } else {
                        AgentProcessingStatus.IDLE
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeAgent != null) {
                        CuteProcessingAvatar(
                            species = activeAgent.species,
                            processingStatus = activeProcessingStatus,
                            size = 40.dp,
                            reducedMotion = uiState.settings.reducedMotion,
                            enableSwipeGestures = false,
                            modifier = Modifier.testTag("chat_header_processing_avatar")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = activeGroup?.name ?: (activeAgent?.let { "${it.name} • ${it.role}" } ?: "Select Thread"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeAgent != null) {
                                LiveStatusBeacon(
                                    label = activeProcessingStatus.label.uppercase(),
                                    tint = processingStatusColor(activeProcessingStatus),
                                    reducedMotion = uiState.settings.reducedMotion
                                )
                            }
                        }
                        Text(
                            text = when {
                                activeGroup != null -> "War-Room • ${activeGroup.canPostAgentIds.size} Post / ${activeGroup.memberAgentIds.size} Members"
                                effectiveByokKey != null -> "LIVE API • ${effectiveByokKey.providerType.displayName} (${effectiveByokKey.modelId})"
                                else -> activeAgent?.modelLabel ?: "On-Device Local Runtime"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (effectiveByokKey != null) glass.neonMint else glass.neonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeAgent != null) {
                        IconButton(onClick = { showAgentInspector = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Info, contentDescription = "Agent Mind Inspector", tint = glass.neonAmber)
                        }
                    }
                }

                // Horizontally scrollable Pro-Max Command Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            previewHtmlOverride = null
                            previewDialogInitialTab = if (projectArtifacts.any { it.isPreviewableWeb }) {
                                WorkspaceStudioTab.LIVE_PREVIEW
                            } else {
                                WorkspaceStudioTab.FILES
                            }
                            showArtifactsPreviewDialog = true
                        },
                        label = { Text("Preview & Files (${projectArtifacts.size})", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.Web, null, tint = glass.neonMint, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("chat_open_preview_files_chip")
                    )
                    AssistChip(
                        onClick = {
                            previewHtmlOverride = null
                            previewDialogInitialTab = WorkspaceStudioTab.EXPORT_ZIP
                            showArtifactsPreviewDialog = true
                        },
                        label = { Text("Download .ZIP", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.FolderZip, null, tint = glass.neonAmber, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("chat_open_zip_chip")
                    )
                    AssistChip(
                        onClick = { showTaskPipeline = true },
                        label = { Text("Tasks (${projectTasks.size})", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.FastForward, null, tint = glass.neonCyan, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("chat_open_tasks_chip")
                    )
                    AssistChip(
                        onClick = { showVectorStudio = true },
                        label = { Text("VecDB (${uiState.vectorStats.totalVectors})", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.Memory, null, tint = glass.neonMint, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("chat_open_vector_studio_chip")
                    )
                    AssistChip(
                        onClick = { showKnowledgeHub = true },
                        label = { Text("Knowledge (${uiState.activeProjectKnowledgeDocs.size})", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.AutoStories, null, tint = glass.neonCyan, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.testTag("chat_open_knowledge_hub_chip")
                    )
                    if (activeGroup != null) {
                        AssistChip(
                            onClick = { showWarRoomPermissions = true },
                            label = { Text("War-Room Matrix", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.AdminPanelSettings, null, tint = glass.neonAmber, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("open_war_room_matrix_chip")
                        )
                    }
                    if (activeAgent != null) {
                        AssistChip(
                            onClick = { showModelPicker = true },
                            label = { Text("Switch AI / Key", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("mid_chat_model_switch")
                        )
                    }
                }
            }
        }

        // Compact Live 10-Stage Task Progress Strip
        if (highlightTask != null) {
            val isWaiting = highlightTask.state == TaskLifecycleState.WAITING_PERMISSION ||
                highlightTask.state == TaskLifecycleState.WAITING_DEPENDENCY
            val stripAccent = if (isWaiting) glass.neonAmber else glass.neonCyan
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = stripAccent.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, stripAccent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .clickable { showTaskPipeline = true }
                    .testTag("active_task_strip")
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Task [${highlightTask.state.label}]: ${highlightTask.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = stripAccent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("10-Stage ›", style = MaterialTheme.typography.labelSmall, color = stripAccent)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { highlightTask.progress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                        color = stripAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LiveStatusBeacon(
                    label = if (effectiveByokKey != null) {
                        "LIVE BYOK • ${effectiveByokKey.modelId}"
                    } else {
                        "LOCAL ENGINE • ₹0/$0 CLOUD"
                    },
                    tint = if (effectiveByokKey != null) glass.neonCyan else glass.neonMint,
                    reducedMotion = uiState.settings.reducedMotion
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, null, tint = glass.neonMint, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("OTP & Card Firewall Active", style = MaterialTheme.typography.labelSmall, color = glass.neonMint)
                }
            }
        }

        // Message Feed + Live Streaming Bubble
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(threadMessages, key = { _, it -> it.id }) { _, msg ->
                ProMaxChatBubble(
                    msg = msg,
                    availableAgents = agents,
                    reducedMotion = uiState.settings.reducedMotion,
                    isLatestAssistantMessage = msg.id == latestAssistantId,
                    onSaveAsSkill = if (!msg.isUser && !msg.isSystemNotice && msg.reroutePayload == null) {
                        { viewModel.saveMessageAsVectorSkill(msg.senderName, msg.content) }
                    } else null,
                    onRerouteTask = { msgId, targetId -> viewModel.rerouteMismatchedMessage(msgId, targetId) },
                    onOpenVectorStudio = { showVectorStudio = true },
                    onOpenLivePreview = { htmlOverride ->
                        previewHtmlOverride = htmlOverride
                        previewDialogInitialTab = WorkspaceStudioTab.LIVE_PREVIEW
                        showArtifactsPreviewDialog = true
                    },
                    onOpenZipExport = {
                        previewHtmlOverride = null
                        previewDialogInitialTab = WorkspaceStudioTab.EXPORT_ZIP
                        showArtifactsPreviewDialog = true
                    },
                    onSaveCodeFile = { fname, lang, code ->
                        viewModel.saveCodeSnippetAsArtifact(fname, lang, code, msg.senderName)
                    },
                    onRegenerate = { viewModel.regenerateLastReply() },
                    onQuickFollowUp = { prompt -> viewModel.sendChatMessage(prompt) },
                    isSpeakingThisMessage = speakingMessageId == msg.id,
                    onToggleSpeak = { cleanText -> speakMessage(msg.id, cleanText) }
                )
            }
            if (isStreamingHere && uiState.streamingAgentSpecies != null) {
                item(key = "streaming_bubble") {
                    StreamingAgentBubble(
                        agentName = uiState.streamingAgentName,
                        agentRole = uiState.streamingAgentRole,
                        species = uiState.streamingAgentSpecies,
                        stageLabel = uiState.streamingStageLabel,
                        partialText = uiState.streamingPartialText,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            }
        }

        // @AgentName Mention Chips (in Group War-Room) OR Smart Multi-Domain Quick Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeGroup != null) {
                val memberAgents = agents.filter { it.id in activeGroup.memberAgentIds }
                val canPostSet = activeGroup.canPostAgentIds.toSet()
                memberAgents.forEach { ag ->
                    val canPost = ag.id in canPostSet
                    val mentionTag = "@${ag.name.split(" ").first()}"
                    AssistChip(
                        onClick = {
                            val sep = if (messageInput.isBlank() || messageInput.endsWith(" ")) "" else " "
                            messageInput = "$messageInput$sep$mentionTag "
                        },
                        label = {
                            Text(
                                text = if (canPost) mentionTag else "$mentionTag (RO)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (canPost) glass.neonAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.testTag("mention_chip_${ag.id}")
                    )
                }
            } else {
                FilterChip(
                    selected = uiState.thinkModeEnabled,
                    onClick = { viewModel.toggleThinkMode() },
                    label = { Text("Think", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.Psychology, null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.testTag("chat_think_mode_chip")
                )
                FilterChip(
                    selected = uiState.deepResearchEnabled,
                    onClick = { viewModel.toggleDeepResearchMode() },
                    label = { Text("Deep Research", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.TravelExplore, null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.testTag("chat_deep_research_chip")
                )
                FilterChip(
                    selected = uiState.voiceDuetEnabled,
                    onClick = {
                        viewModel.toggleVoiceDuetMode()
                        if (uiState.voiceDuetEnabled) {
                            ttsEngine?.stop()
                            speakingMessageId = null
                        }
                    },
                    label = { Text("Voice Duet", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.RecordVoiceOver, null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.testTag("chat_voice_duet_chip")
                )
                val quickPrompts = remember(activeAgent?.role) {
                    listOf(
                        "Build Web App" to "Build an interactive responsive web app dashboard with live tasks & preview",
                        "Backend API" to "Design a clean REST API backend with validation and unit tests",
                        "Business Plan" to "Create a 4-week product launch strategy with milestone table and KPIs",
                        "Draft Email" to "Write a crisp professional client proposal email with clear call to action"
                    )
                }
                quickPrompts.forEach { (label, prompt) ->
                    AssistChip(
                        onClick = { messageInput = prompt },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        // Pro-Max Frosted Glass Composer Bar with Voice Input + Send
        Surface(
            color = glass.dockFill,
            border = BorderStroke(1.dp, glass.dockBorder),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ${activeAgent?.name ?: "Ritav Agent"}...")
                            }
                            voiceInputLauncher.launch(intent)
                        }.onFailure {
                            viewModel.showBanner("Voice recognition service is unavailable on this device.")
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (uiState.voiceDuetEnabled) glass.neonAmber.copy(alpha = 0.22f)
                            else glass.neonCyan.copy(alpha = 0.12f)
                        )
                        .testTag("chat_voice_mic_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice input",
                        tint = if (uiState.voiceDuetEnabled) glass.neonAmber else glass.neonCyan
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    placeholder = {
                        Text(
                            text = if (activeGroup != null) "Message War-Room (use @Name to mention)..." else strings.typeMessage,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_composer_input"),
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val toSend = messageInput
                        messageInput = ""
                        viewModel.sendChatMessage(toSend)
                    },
                    enabled = messageInput.isNotBlank() && !uiState.isGeneratingReply,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = strings.send,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }

    if (showArtifactsPreviewDialog && uiState.activeProject != null) {
        ProjectArtifactsAndPreviewDialog(
            project = uiState.activeProject!!,
            artifacts = projectArtifacts,
            initialTab = previewDialogInitialTab,
            focusedHtmlOverride = previewHtmlOverride,
            reducedMotion = uiState.settings.reducedMotion,
            onBuildZipBytes = { viewModel.buildActiveProjectZipBytes() },
            onCreateShareableZip = { viewModel.createShareableProjectZip() },
            onSaveEditedArtifact = { artId, newCode -> viewModel.updateProjectArtifactContent(artId, newCode) },
            onDeleteArtifact = { artId -> viewModel.deleteProjectArtifact(artId) },
            onDismiss = { showArtifactsPreviewDialog = false }
        )
    }

    if (showCreateGroup) {
        CreateGroupChatDialog(
            agents = agents,
            onDismiss = { showCreateGroup = false },
            onCreate = { name, instr, ids ->
                viewModel.createChatGroup(name, instr, ids)
                showCreateGroup = false
            }
        )
    }

    if (showWarRoomPermissions && activeGroup != null) {
        GroupWarRoomPermissionsDialog(
            group = activeGroup,
            projectAgents = agents,
            reducedMotion = uiState.settings.reducedMotion,
            onSave = { instr, members, canPost ->
                viewModel.updateGroupWarRoomSettings(activeGroup.id, instr, members, canPost)
                showWarRoomPermissions = false
            },
            onDismiss = { showWarRoomPermissions = false }
        )
    }

    if (showModelPicker && activeAgent != null) {
        MidChatModelSwitchDialog(
            agent = activeAgent,
            isLocalOnlyProject = uiState.activeProject?.isLocalOnly == true,
            autoSwitchEnabled = uiState.settings.globalAutoSwitch,
            savedKeys = uiState.workspace.apiKeys,
            onToggleAutoSwitch = { viewModel.setGlobalAutoSwitch(it) },
            onPinSavedKey = { keyId ->
                viewModel.assignKeyToAgent(activeAgent.id, keyId)
                showModelPicker = false
            },
            onSelectProvider = { provider, label ->
                viewModel.switchAgentProviderMidChat(activeAgent.id, provider, label)
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false }
        )
    }

    if (showAgentInspector && activeAgent != null) {
        AgentMindInspectorDialog(
            agent = activeAgent,
            tasks = uiState.workspace.tasks.filter { it.assignedAgentId == activeAgent.id },
            memories = uiState.workspace.memories.filter { it.agentId == activeAgent.id },
            onUpdateInstructions = { viewModel.updateAgentInstructions(activeAgent.id, it) },
            onSetSleepTimer = { mins -> viewModel.setAgentSleepTimer(activeAgent.id, mins) },
            onDismiss = { showAgentInspector = false }
        )
    }

    if (showVectorStudio) {
        VectorMemoryStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showVectorStudio = false }
        )
    }

    if (showKnowledgeHub) {
        KnowledgeHubAndTeamDialog(
            projectName = uiState.activeProject?.name ?: strings.appTitle,
            activeAgents = uiState.activeProjectAgents,
            documents = uiState.activeProjectKnowledgeDocs,
            traces = uiState.activeProjectMultiAgentTraces,
            evaluations = uiState.activeProjectRagEvaluations,
            onImportSafDocument = { uri, scope, agId ->
                viewModel.importKnowledgeDocumentFromUri(uri, scope, agId)
            },
            onIngestPastedDocument = { title, file, content, scope, agId ->
                viewModel.ingestPastedKnowledgeDocument(title, file, content, scope, agId)
            },
            onDeleteDocument = { docId -> viewModel.deleteKnowledgeDocument(docId) },
            onTestRagQuery = { q -> viewModel.runRagCitationTestAndEval(q) },
            onRunMultiAgentMission = { mode, goal, maxH, onStep ->
                viewModel.runMultiAgentTeamMission(mode, goal, maxH, onStep)
            },
            onDismiss = { showKnowledgeHub = false }
        )
    }

    if (showTaskPipeline) {
        TaskPipelineDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showTaskPipeline = false }
        )
    }
}

@Composable
private fun CreateGroupChatDialog(
    agents: List<AgentNode>,
    onDismiss: () -> Unit,
    onCreate: (String, String, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(agents.take(2).map { it.id }.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group War-Room (§9)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Collaborate with multiple agents in one project-scoped War-Room. Configure Read-Only vs Post permissions anytime.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Group Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Group Instructions") }, modifier = Modifier.fillMaxWidth())
                Text("Participants (Owner always included):", style = MaterialTheme.typography.labelLarge)
                agents.forEach { ag ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedIds = if (ag.id in selectedIds) selectedIds - ag.id else selectedIds + ag.id
                        }
                    ) {
                        Checkbox(checked = ag.id in selectedIds, onCheckedChange = {
                            selectedIds = if (it) selectedIds + ag.id else selectedIds - ag.id
                        })
                        Text("${ag.name} (${ag.role})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, instructions, selectedIds.toList()) }, enabled = name.isNotBlank() && selectedIds.isNotEmpty()) {
                Text("Create War-Room")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MidChatModelSwitchDialog(
    agent: AgentNode,
    isLocalOnlyProject: Boolean,
    autoSwitchEnabled: Boolean,
    savedKeys: List<ApiKeyRecord>,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onPinSavedKey: (String?) -> Unit,
    onSelectProvider: (ProviderType, String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val orderedKeys = remember(savedKeys) { savedKeys.sortedBy { it.priority } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Switch AI / API Key for ${agent.name}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Pin any saved API key directly to ${agent.name} (${agent.role}), or switch providers mid-thread while keeping full history intact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-switch on key limit", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = autoSwitchEnabled, onCheckedChange = onToggleAutoSwitch)
                }

                if (orderedKeys.isNotEmpty()) {
                    Text(
                        text = "Your Saved API Keys (${orderedKeys.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.neonCyan,
                        fontWeight = FontWeight.Bold
                    )
                    orderedKeys.forEach { key ->
                        val blocked = isLocalOnlyProject && !key.isLocalServer && key.providerType != ProviderType.LOCAL_SERVER
                        val selected = agent.assignedKeyId == key.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !blocked) { onPinSavedKey(key.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) glass.neonMint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (selected) BorderStroke(1.dp, glass.neonMint) else null
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${key.label} • ${key.modelId}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (blocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${key.providerType.displayName} • ${key.state.label}${if (key.assignedRoleTags.isNotEmpty()) " • Roles: ${key.assignedRoleTags.joinToString(",")}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (blocked) glass.neonCoral else glass.neonCyan
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Or Select Provider Runtime:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                val options = listOf(
                    ProviderType.ON_DEVICE_LOCAL to "On-Device Ritav Core (CPU/GPU/NPU • Offline)",
                    ProviderType.GEMINI to "★ BYOK Google Gemini API",
                    ProviderType.LOCAL_SERVER to "Local Ollama / llama.cpp (127.0.0.1)",
                    ProviderType.OPENAI_COMPAT to "BYOK OpenAI (GPT-4o / o3)",
                    ProviderType.ANTHROPIC to "BYOK Anthropic Claude",
                    ProviderType.GROQ to "BYOK Groq Ultra-Fast",
                    ProviderType.MISTRAL to "BYOK Mistral AI",
                    ProviderType.OPENROUTER to "BYOK OpenRouter Multi-Model"
                )
                options.forEach { (provider, label) ->
                    val blocked = isLocalOnlyProject && provider != ProviderType.ON_DEVICE_LOCAL && provider != ProviderType.LOCAL_SERVER
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !blocked) {
                            if (provider == ProviderType.ON_DEVICE_LOCAL) onPinSavedKey(null)
                            else onSelectProvider(provider, label)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (agent.providerType == provider && agent.assignedKeyId == null) glass.neonCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (blocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            if (blocked) {
                                Text("Blocked by LOCAL-ONLY project isolation", style = MaterialTheme.typography.labelSmall, color = glass.neonCoral)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun AgentMindInspectorDialog(
    agent: AgentNode,
    tasks: List<ai.ritav.agiagent.domain.TaskItem>,
    memories: List<ai.ritav.agiagent.domain.MemoryRecord>,
    onUpdateInstructions: (String) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var editedInstructions by remember(agent.id) { mutableStateOf(agent.personalInstructions) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${agent.name} • Independent Mind (§67)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AgentSpiritAvatar(species = agent.species, status = agent.status, size = 54.dp, enableSwipeGestures = true)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(agent.role, style = MaterialTheme.typography.titleSmall, color = glass.neonCyan)
                        Text("Status: ${agent.status.label}", style = MaterialTheme.typography.bodySmall)
                        Text("Scope: ${agent.memoryScope}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                OutlinedTextField(
                    value = editedInstructions,
                    onValueChange = { editedInstructions = it },
                    label = { Text("Private Instructions (Isolated)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { onUpdateInstructions(editedInstructions) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save Private Instructions")
                }

                Text("Sleep Timer & Auto-Resume (§33-34)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 120, 240).forEach { mins ->
                        AssistChip(onClick = { onSetSleepTimer(mins) }, label = { Text("${mins / 60.0}h".replace(".0", "")) })
                    }
                }

                Text("Task Queue (${tasks.size})", style = MaterialTheme.typography.labelLarge)
                if (tasks.isEmpty()) {
                    Text("No active queued tasks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    tasks.forEach { t ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                Text("${t.title} [${t.state.label}]", style = MaterialTheme.typography.labelLarge)
                                Text("Checkpoint: ${t.checkpoint}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Text("Private Verified Memories (${memories.size})", style = MaterialTheme.typography.labelLarge)
                memories.forEach { m ->
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Memory, null, tint = glass.neonMint, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("${m.title} (${m.memoryClass.label})", style = MaterialTheme.typography.labelMedium)
                                Text(m.mechanism, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
