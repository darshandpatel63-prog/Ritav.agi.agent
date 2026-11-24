package ai.ritav.agiagent.ui.chat

import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.ChatMessage
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.delay

/**
 * Premium Multi-Domain Chat Bubble (ChatGPT & Claude-surpassing presentation):
 * - Rich Markdown rendering across ALL tasks (Coding, Web Apps, Business, Writing, Research, Planning):
 *   Headings, Bold/Italic/Inline Code, Styled Tables, Numbered & Bullet Lists, Callout Cards, Checklists
 * - Enhanced Code Blocks with Filename/Language badge, Copy ("Copied ✓"), Save File & ▶ Live Preview
 * - Response Action Toolbar: Copy Full Answer, Share, Preview, Export .ZIP, Regenerate & Save Skill
 * - Contextual Quick Follow-up Chips on the latest assistant message
 */
@Composable
fun ProMaxChatBubble(
    msg: ChatMessage,
    availableAgents: List<AgentNode>,
    reducedMotion: Boolean,
    isLatestAssistantMessage: Boolean = false,
    onSaveAsSkill: (() -> Unit)? = null,
    onRerouteTask: ((messageId: String, targetAgentId: String) -> Unit)? = null,
    onOpenVectorStudio: (() -> Unit)? = null,
    onOpenLivePreview: ((htmlOverride: String?) -> Unit)? = null,
    onOpenZipExport: (() -> Unit)? = null,
    onSaveCodeFile: ((fileName: String, lang: String, code: String) -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onQuickFollowUp: ((String) -> Unit)? = null,
    isSpeakingThisMessage: Boolean = false,
    onToggleSpeak: ((cleanText: String) -> Unit)? = null
) {
    if (msg.reroutePayload != null) {
        WrongTaskRerouteCard(
            msg = msg,
            availableAgents = availableAgents,
            reducedMotion = reducedMotion,
            onRerouteTask = onRerouteTask
        )
        return
    }

    if (msg.isSystemNotice) {
        val isAlert = msg.senderId == "firewall"
        val tint = if (isAlert) BiolumCoral else SolarAmber
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = tint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.72f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(11.dp)) {
                Text(
                    text = "${msg.senderName} • ${msg.provenanceTag}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(msg.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        return
    }

    val glass = LocalRitavGlass.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var copiedFull by remember(msg.id) { mutableStateOf(false) }
    LaunchedEffect(copiedFull) {
        if (copiedFull) {
            delay(1800L)
            copiedFull = false
        }
    }

    val (thinkingTrace, cleanAnswerBody) = remember(msg.content) { splitThinkBlock(msg.content) }
    var thinkExpanded by remember(msg.id) { mutableStateOf(false) }
    val segments = remember(cleanAnswerBody) { parseRichSegments(cleanAnswerBody) }
    val codeBlocks = remember(segments) { segments.filterIsInstance<RichSegment.CodeBlock>() }
    val firstHtmlBlock = remember(codeBlocks) {
        codeBlocks.firstOrNull { block ->
            block.lang.equals("html", ignoreCase = true) ||
                block.fileName?.endsWith(".html", ignoreCase = true) == true ||
                block.code.contains("<!DOCTYPE html", ignoreCase = true) ||
                block.code.contains("<html", ignoreCase = true)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!msg.isUser && msg.senderSpecies != null) {
            AgentSpiritAvatar(
                species = msg.senderSpecies,
                status = AgentStatus.READY,
                size = 40.dp,
                reducedMotion = reducedMotion,
                enableSwipeGestures = true
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f, fill = false)) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = if (msg.isUser) 20.dp else 6.dp,
                    topEnd = if (msg.isUser) 6.dp else 20.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp
                ),
                color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f) else glass.glassTop,
                border = BorderStroke(
                    1.dp,
                    if (msg.isUser) glass.neonCyan.copy(alpha = 0.48f) else glass.specularRimStart
                )
            ) {
                Column(modifier = Modifier.padding(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${msg.senderName} • ${msg.senderRole}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else glass.neonCyan,
                            fontWeight = FontWeight.Bold
                        )
                        if (!msg.isUser && firstHtmlBlock != null && onOpenLivePreview != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = glass.neonMint.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, glass.neonMint.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onOpenLivePreview(firstHtmlBlock.code) }
                                    .testTag("bubble_live_preview_pill_${msg.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, tint = glass.neonMint, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Live Preview", style = MaterialTheme.typography.labelSmall, color = glass.neonMint, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (!msg.isUser && !thinkingTrace.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = glass.neonIndigo.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, glass.neonIndigo.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { thinkExpanded = !thinkExpanded }
                                .testTag("think_trace_card_${msg.id}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Default.Psychology, null, tint = glass.neonAmber, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = if (thinkExpanded) "Thought Process (Tap to collapse)" else "Thought Process (${thinkingTrace.lines().size} steps)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = glass.neonAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Icon(
                                        imageVector = if (thinkExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Toggle thought process",
                                        tint = glass.neonAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (thinkExpanded) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = thinkingTrace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    RichMessageContent(
                        segments = segments,
                        textColor = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        onOpenLivePreview = onOpenLivePreview,
                        onSaveCodeFile = onSaveCodeFile
                    )

                    // Local Room Vector DB Citations Banner inside Agent Reply
                    if (msg.citedMemories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(9.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.neonMint.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, glass.neonMint.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = onOpenVectorStudio != null) { onOpenVectorStudio?.invoke() }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Memory, null, tint = glass.neonMint, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Local Room Vector Recall (${msg.citedMemories.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.neonMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                msg.citedMemories.forEach { cite ->
                                    Text(
                                        text = "• $cite",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = msg.provenanceTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Premium Response Action Toolbar (Copy, Share, Preview, ZIP, Regenerate, Save Skill)
                    if (!msg.isUser) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ResponseActionPill(
                                icon = if (copiedFull) Icons.Default.Check else Icons.Default.ContentCopy,
                                label = if (copiedFull) "Copied ✓" else "Copy",
                                tint = if (copiedFull) glass.neonMint else glass.neonCyan,
                                onClick = {
                                    clipboard.setText(AnnotatedString(cleanAnswerBody))
                                    copiedFull = true
                                },
                                modifier = Modifier.testTag("copy_msg_btn_${msg.id}")
                            )
                            if (onToggleSpeak != null) {
                                ResponseActionPill(
                                    icon = if (isSpeakingThisMessage) Icons.Default.Stop else Icons.Default.VolumeUp,
                                    label = if (isSpeakingThisMessage) "Stop Voice" else "Speak",
                                    tint = if (isSpeakingThisMessage) BiolumCoral else glass.neonAmber,
                                    onClick = { onToggleSpeak(cleanAnswerBody) },
                                    modifier = Modifier.testTag("speak_msg_btn_${msg.id}")
                                )
                            }
                            ResponseActionPill(
                                icon = Icons.Default.Share,
                                label = "Share",
                                tint = glass.neonIndigo,
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${msg.senderName} • Ritav Agi-Agent")
                                            putExtra(Intent.EXTRA_TEXT, msg.content)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Response"))
                                    }
                                }
                            )
                            if (firstHtmlBlock != null && onOpenLivePreview != null) {
                                ResponseActionPill(
                                    icon = Icons.Default.PlayArrow,
                                    label = "Preview App",
                                    tint = glass.neonMint,
                                    onClick = { onOpenLivePreview(firstHtmlBlock.code) }
                                )
                            }
                            if (codeBlocks.isNotEmpty() && onOpenZipExport != null) {
                                ResponseActionPill(
                                    icon = Icons.Default.FolderZip,
                                    label = "Export .ZIP",
                                    tint = glass.neonAmber,
                                    onClick = { onOpenZipExport() }
                                )
                            }
                            if (isLatestAssistantMessage && onRegenerate != null) {
                                ResponseActionPill(
                                    icon = Icons.Default.Refresh,
                                    label = "Regenerate",
                                    tint = glass.neonCyan,
                                    onClick = onRegenerate
                                )
                            }
                            if (onSaveAsSkill != null) {
                                ResponseActionPill(
                                    icon = Icons.Default.BookmarkAdd,
                                    label = "Save Skill",
                                    tint = glass.neonMint,
                                    onClick = onSaveAsSkill,
                                    modifier = Modifier.testTag("save_skill_btn_${msg.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Contextual Quick Follow-Up Chips under the latest Assistant response
            if (!msg.isUser && isLatestAssistantMessage && onQuickFollowUp != null) {
                val followUps = remember(firstHtmlBlock != null, codeBlocks.isNotEmpty()) {
                    buildList {
                        if (firstHtmlBlock != null) {
                            add("Add Dark/Light Toggle" to "Upgrade the web app with a Dark/Light theme toggle and polished animations")
                        }
                        if (codeBlocks.isNotEmpty()) {
                            add("Add Unit Tests" to "Write clean unit tests and error handling for the code above")
                        }
                        add("Explain in Gujarati" to "Explain the above response clearly in simple Gujarati with bullet points")
                        add("Make Shorter" to "Summarize the above answer into 5 crisp executive bullet points")
                        add("Action Plan Table" to "Convert this into a step-by-step milestone table with timelines and owners")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    followUps.forEach { (chipLabel, promptText) ->
                        AssistChip(
                            onClick = { onQuickFollowUp(promptText) },
                            leadingIcon = {
                                Icon(Icons.Default.AutoAwesome, null, tint = glass.neonCyan, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponseActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(0.75.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(13.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Interactive Blueprint §14 Wrong-Task / Wrong-Agent Mismatch & One-Tap Reroute Card.
 */
@Composable
fun WrongTaskRerouteCard(
    msg: ChatMessage,
    availableAgents: List<AgentNode>,
    reducedMotion: Boolean,
    onRerouteTask: ((messageId: String, targetAgentId: String) -> Unit)?
) {
    val glass = LocalRitavGlass.current
    val candidates = remember(availableAgents, msg.senderId) {
        availableAgents.filter { it.category == NodeCategory.AGENT && it.id != msg.senderId }
    }
    var selectedTargetId by remember(msg.id, msg.suggestedAgentId) {
        mutableStateOf(msg.suggestedAgentId ?: candidates.firstOrNull()?.id)
    }
    val selectedTarget = candidates.firstOrNull { it.id == selectedTargetId }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glass.neonCoral.copy(alpha = 0.11f),
        border = BorderStroke(1.2.dp, if (msg.reroutedDone) glass.neonMint.copy(alpha = 0.7f) else glass.neonCoral.copy(alpha = 0.78f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wrong_task_reroute_card_${msg.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (msg.senderSpecies != null) {
                    AgentSpiritAvatar(
                        species = msg.senderSpecies,
                        status = if (msg.reroutedDone) AgentStatus.READY else AgentStatus.WAITING_PERMISSION,
                        size = 40.dp,
                        reducedMotion = reducedMotion,
                        interactive = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (msg.reroutedDone) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (msg.reroutedDone) glass.neonMint else glass.neonCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (msg.reroutedDone) "Task Safely Rerouted (§14)" else "Wrong-Agent Mismatch Caught (§14)",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (msg.reroutedDone) glass.neonMint else glass.neonCoral,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${msg.senderName} (${msg.senderRole})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = msg.rerouteReason ?: msg.content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianCanvas.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.50f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(
                        text = "PRESERVED TASK PAYLOAD (ZERO LOSS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "\"${msg.reroutePayload.orEmpty()}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }

            if (!msg.reroutedDone && candidates.isNotEmpty()) {
                Text(
                    text = "Select specialist to reroute:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    candidates.forEach { ag ->
                        val isSuggested = ag.id == msg.suggestedAgentId
                        FilterChip(
                            selected = ag.id == selectedTargetId,
                            onClick = { selectedTargetId = ag.id },
                            label = {
                                Text(
                                    text = if (isSuggested) "★ ${ag.name} (${ag.role})" else "${ag.name} (${ag.role})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                if (selectedTarget != null && onRerouteTask != null) {
                    Button(
                        onClick = { onRerouteTask(msg.id, selectedTarget.id) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_tap_reroute_btn_${msg.id}")
                    ) {
                        Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reroute to ${selectedTarget.name}", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (msg.reroutedDone) {
                Text(
                    text = "Transferred cleanly to ${msg.suggestedAgentName ?: "specialist"} without losing context.",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.neonMint
                )
            }
        }
    }
}

/**
 * Live Streaming Agent Typing Bubble showing real-time stage progress & pulsing cursor.
 */
@Composable
fun StreamingAgentBubble(
    agentName: String,
    agentRole: String,
    species: AgentSpecies,
    stageLabel: String,
    partialText: String,
    reducedMotion: Boolean
) {
    val glass = LocalRitavGlass.current
    val infinite = rememberInfiniteTransition(label = "streamCursor")
    val cursorAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
        label = "cursorAlpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("streaming_agent_bubble"),
        verticalAlignment = Alignment.Top
    ) {
        AgentSpiritAvatar(
            species = species,
            status = AgentStatus.WORKING,
            size = 40.dp,
            reducedMotion = reducedMotion,
            interactive = false
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            color = glass.glassTop,
            border = BorderStroke(1.dp, glass.neonCyan.copy(alpha = 0.65f)),
            modifier = Modifier.weight(1f)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$agentName • $agentRole",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.neonCyan,
                        fontWeight = FontWeight.Bold
                    )
                    LiveStatusBeacon(
                        label = "STREAMING",
                        tint = glass.neonCyan,
                        reducedMotion = reducedMotion
                    )
                }
                Text(
                    text = stageLabel.ifBlank { "Thinking locally on-device..." },
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.neonAmber
                )
                if (partialText.isNotBlank()) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = partialText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 3.dp, bottom = 3.dp)
                                .size(width = 7.dp, height = 14.dp)
                                .alpha(if (reducedMotion) 1f else cursorAlpha)
                                .background(glass.neonCyan, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full Rich Markdown Renderer: Headings, Tables, Callouts, Bullet/Numbered Lists, Checklists,
 * Inline Formatting (**bold**, *italic*, `code`, @mentions) & Enhanced Code Blocks.
 */
@Composable
private fun RichMessageContent(
    segments: List<RichSegment>,
    textColor: Color,
    onOpenLivePreview: ((String?) -> Unit)?,
    onSaveCodeFile: ((String, String, String) -> Unit)?
) {
    val glass = LocalRitavGlass.current
    val clipboard = LocalClipboardManager.current

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        segments.forEach { seg ->
            when (seg) {
                is RichSegment.Heading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                            style = when (seg.level) {
                                1 -> MaterialTheme.typography.titleMedium
                                2 -> MaterialTheme.typography.titleSmall
                                else -> MaterialTheme.typography.labelLarge
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = if (seg.level <= 2) glass.neonCyan else textColor
                        )
                        if (seg.level <= 2) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(2.dp)
                                    .background(glass.neonCyan.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                is RichSegment.Callout -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = glass.neonIndigo.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, glass.neonIndigo.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .background(glass.neonCyan, RoundedCornerShape(2.dp))
                            )
                            Text(
                                text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is RichSegment.MarkdownTable -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, glass.neonCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            // Header row
                            Row(
                                modifier = Modifier
                                    .background(glass.neonCyan.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                seg.headers.forEach { header ->
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = glass.neonCyan,
                                        modifier = Modifier.width(126.dp)
                                    )
                                }
                            }
                            seg.rows.forEachIndexed { rowIdx, rowCells ->
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                Row(
                                    modifier = Modifier
                                        .background(
                                            if (rowIdx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowCells.forEach { cell ->
                                        Text(
                                            text = parseInlineMarkdown(cell, glass.neonCyan, glass.neonAmber),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = textColor,
                                            modifier = Modifier.width(126.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is RichSegment.BulletItem -> {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .background(glass.neonCyan, CircleShape)
                        )
                        Text(
                            text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is RichSegment.NumberedItem -> {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = glass.neonCyan.copy(alpha = 0.16f),
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            Text(
                                text = seg.number,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.neonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is RichSegment.CheckItem -> {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(
                            imageVector = if (seg.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (seg.checked) glass.neonMint else glass.neonAmber,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is RichSegment.CodeBlock -> {
                    var copiedBlock by remember(seg.code) { mutableStateOf(false) }
                    LaunchedEffect(copiedBlock) {
                        if (copiedBlock) {
                            delay(1600L)
                            copiedBlock = false
                        }
                    }
                    val isHtml = seg.lang.equals("html", ignoreCase = true) ||
                        seg.fileName?.endsWith(".html", ignoreCase = true) == true ||
                        seg.code.contains("<!DOCTYPE html", ignoreCase = true) ||
                        seg.code.contains("<html", ignoreCase = true)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianCanvas.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Code, null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = seg.fileName ?: seg.lang.ifBlank { "code" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (isHtml && onOpenLivePreview != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(VerifiedMint.copy(alpha = 0.16f))
                                                .clickable { onOpenLivePreview(seg.code) }
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Live Preview", tint = VerifiedMint, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("Preview", style = MaterialTheme.typography.labelSmall, color = VerifiedMint, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (onSaveCodeFile != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    val fname = seg.fileName ?: "snippet.${seg.lang.ifBlank { "txt" }}"
                                                    onSaveCodeFile(fname, seg.lang.ifBlank { "text" }, seg.code)
                                                }
                                                .padding(horizontal = 5.dp, vertical = 3.dp)
                                        ) {
                                            Icon(Icons.Default.Save, contentDescription = "Save to project", tint = ElectricCyan, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("Save", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                clipboard.setText(AnnotatedString(seg.code))
                                                copiedBlock = true
                                            }
                                            .padding(horizontal = 5.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (copiedBlock) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = "Copy code",
                                            tint = if (copiedBlock) VerifiedMint else SolarAmber,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = if (copiedBlock) "Copied ✓" else "Copy",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (copiedBlock) VerifiedMint else SolarAmber
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = seg.code,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFE6F4FF),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }

                is RichSegment.Paragraph -> {
                    Text(
                        text = parseInlineMarkdown(seg.text, glass.neonCyan, glass.neonAmber),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                }
            }
        }
    }
}

private sealed interface RichSegment {
    data class Heading(val level: Int, val text: String) : RichSegment
    data class Paragraph(val text: String) : RichSegment
    data class Callout(val text: String) : RichSegment
    data class BulletItem(val text: String) : RichSegment
    data class NumberedItem(val number: String, val text: String) : RichSegment
    data class CheckItem(val checked: Boolean, val text: String) : RichSegment
    data class MarkdownTable(val headers: List<String>, val rows: List<List<String>>) : RichSegment
    data class CodeBlock(val lang: String, val fileName: String?, val code: String) : RichSegment
}

private val THINK_BLOCK_REGEX = Regex("""<think>([\s\S]*?)</think>""", RegexOption.IGNORE_CASE)

private fun splitThinkBlock(raw: String): Pair<String?, String> {
    val match = THINK_BLOCK_REGEX.find(raw) ?: return null to raw
    val trace = match.groupValues[1].trim()
    val remainder = raw.removeRange(match.range).trim()
    return trace.takeIf { it.isNotBlank() } to remainder.ifBlank { raw }
}

private val NUMBERED_LIST_REGEX = Regex("""^(\d{1,2})\.\s+(.+)$""")
private val TABLE_DIVIDER_REGEX = Regex("""^\|?[\s:\-|]+\|?$""")

private fun parseRichSegments(raw: String): List<RichSegment> {
    val result = mutableListOf<RichSegment>()
    val lines = raw.lines()
    var i = 0
    val paraBuffer = StringBuilder()

    fun flushPara() {
        val text = paraBuffer.toString().trim()
        if (text.isNotEmpty()) result.add(RichSegment.Paragraph(text))
        paraBuffer.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // 1. Fenced code block (supports ```html:index.html or ```kotlin)
        if (trimmed.startsWith("```")) {
            flushPara()
            val header = trimmed.removePrefix("```").trim()
            val (lang, fileName) = if (":" in header) {
                val p = header.split(":", limit = 2)
                p[0].trim() to p[1].trim().takeIf { it.isNotBlank() }
            } else if ("." in header && !header.contains(" ")) {
                header.substringAfterLast('.') to header
            } else {
                header to null
            }
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            result.add(RichSegment.CodeBlock(lang, fileName, codeBuf.toString()))
        }
        // 2. Markdown Table (| H1 | H2 |)
        else if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 3) {
            flushPara()
            val tableLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith("|") && lines[i].trim().contains("|")) {
                tableLines.add(lines[i].trim())
                i++
            }
            i-- // counterbalance loop increment
            val parsedRows = tableLines
                .filterNot { TABLE_DIVIDER_REGEX.matches(it) && it.contains("---") }
                .map { row ->
                    row.trim('|').split('|').map { it.trim() }
                }
            if (parsedRows.size >= 2) {
                result.add(RichSegment.MarkdownTable(parsedRows.first(), parsedRows.drop(1)))
            } else {
                tableLines.forEach { result.add(RichSegment.Paragraph(it)) }
            }
        }
        // 3. Headings (#, ##, ###)
        else if (trimmed.startsWith("### ")) {
            flushPara()
            result.add(RichSegment.Heading(3, trimmed.removePrefix("### ").trim()))
        } else if (trimmed.startsWith("## ")) {
            flushPara()
            result.add(RichSegment.Heading(2, trimmed.removePrefix("## ").trim()))
        } else if (trimmed.startsWith("# ")) {
            flushPara()
            result.add(RichSegment.Heading(1, trimmed.removePrefix("# ").trim()))
        }
        // 4. Callout / Blockquote (> ...)
        else if (trimmed.startsWith("> ")) {
            flushPara()
            val quoteBuf = StringBuilder(trimmed.removePrefix("> ").trim())
            while (i + 1 < lines.size && lines[i + 1].trim().startsWith("> ")) {
                i++
                quoteBuf.append('\n').append(lines[i].trim().removePrefix("> ").trim())
            }
            result.add(RichSegment.Callout(quoteBuf.toString()))
        }
        // 5. Checklists (- [x] / - [ ])
        else if (trimmed.startsWith("- [x] ", ignoreCase = true)) {
            flushPara()
            result.add(RichSegment.CheckItem(true, trimmed.drop(6)))
        } else if (trimmed.startsWith("- [ ] ")) {
            flushPara()
            result.add(RichSegment.CheckItem(false, trimmed.drop(6)))
        }
        // 6. Bullet lists (- / * / •)
        else if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            flushPara()
            result.add(RichSegment.BulletItem(trimmed.drop(2).trim()))
        }
        // 7. Numbered lists (1. / 2. / ...)
        else if (NUMBERED_LIST_REGEX.matches(trimmed)) {
            flushPara()
            val match = NUMBERED_LIST_REGEX.matchEntire(trimmed)!!
            result.add(RichSegment.NumberedItem(match.groupValues[1], match.groupValues[2].trim()))
        }
        // 8. Empty line or paragraph continuation
        else if (trimmed.isEmpty()) {
            flushPara()
        } else {
            if (paraBuffer.isNotEmpty()) paraBuffer.append('\n')
            paraBuffer.append(line)
        }
        i++
    }
    flushPara()
    return result
}

private val INLINE_TOKEN_REGEX = Regex("""(\*\*[^*]+\*\*|`[^`]+`|\*[^*\n]+\*|@[A-Za-z0-9_\-]+)""")

private fun parseInlineMarkdown(
    text: String,
    codeAccent: Color,
    mentionAccent: Color
): AnnotatedString = buildAnnotatedString {
    var lastEnd = 0
    for (m in INLINE_TOKEN_REGEX.findAll(text)) {
        if (m.range.first > lastEnd) {
            append(text.substring(lastEnd, m.range.first))
        }
        val tok = m.value
        when {
            tok.startsWith("**") && tok.endsWith("**") && tok.length > 4 -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(tok.substring(2, tok.length - 2))
                }
            }
            tok.startsWith("`") && tok.endsWith("`") && tok.length > 2 -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = codeAccent,
                        background = codeAccent.copy(alpha = 0.14f),
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(" ${tok.substring(1, tok.length - 1)} ")
                }
            }
            tok.startsWith("*") && tok.endsWith("*") && tok.length > 2 -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(tok.substring(1, tok.length - 1))
                }
            }
            tok.startsWith("@") -> {
                withStyle(SpanStyle(color = mentionAccent, fontWeight = FontWeight.Bold)) {
                    append(tok)
                }
            }
            else -> append(tok)
        }
        lastEnd = m.range.last + 1
    }
    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}
