package ai.ritav.agiagent.ui.chat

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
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

/**
 * Pro-Max Phase 5 Chat Bubble supporting:
 * - Rich structured rendering (fenced code blocks with Copy button, interactive-styled checklists, @mention highlighting)
 * - Auto-Memory Retrieval Citation strip from Local Room Vector DB
 * - Interactive Wrong-Task / Wrong-Agent Mismatch & One-Tap Reroute Card (Blueprint §14)
 * - One-tap "+ Save Skill" promotion to Local Vector DB
 */
@Composable
fun ProMaxChatBubble(
    msg: ChatMessage,
    availableAgents: List<AgentNode>,
    reducedMotion: Boolean,
    onSaveAsSkill: (() -> Unit)? = null,
    onRerouteTask: ((messageId: String, targetAgentId: String) -> Unit)? = null,
    onOpenVectorStudio: (() -> Unit)? = null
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
                Text(msg.content, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    val glass = LocalRitavGlass.current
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

        Surface(
            shape = RoundedCornerShape(
                topStart = if (msg.isUser) 20.dp else 6.dp,
                topEnd = if (msg.isUser) 6.dp else 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            ),
            color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f) else glass.glassTop,
            border = BorderStroke(
                1.dp,
                if (msg.isUser) glass.neonCyan.copy(alpha = 0.45f) else glass.specularRimStart
            ),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${msg.senderName} • ${msg.senderRole}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else glass.neonCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                RichMessageContent(
                    content = msg.content,
                    textColor = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )

                // Local Room Vector DB Citations Banner inside Agent Reply
                if (msg.citedMemories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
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

                Spacer(modifier = Modifier.height(7.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg.provenanceTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (onSaveAsSkill != null) {
                        Text(
                            text = "+ Save Skill",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.neonMint,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSaveAsSkill() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("save_skill_btn_${msg.id}")
                        )
                    }
                }
            }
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
                style = MaterialTheme.typography.bodySmall
            )

            // Preserved Task Payload Box (always dark-surface contrast)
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
 * Renders fenced code blocks, checklist items (`- [x]`, `- [ ]`), and @mention highlights cleanly.
 */
@Composable
private fun RichMessageContent(
    content: String,
    textColor: Color
) {
    val glass = LocalRitavGlass.current
    val segments = remember(content) { parseRichSegments(content) }
    val clipboard = LocalClipboardManager.current

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        segments.forEach { seg ->
            when (seg) {
                is RichSegment.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianCanvas.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Code, null, tint = ElectricCyan, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = seg.lang.ifBlank { "code" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { clipboard.setText(AnnotatedString(seg.code)) }
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy code", tint = SolarAmber, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Copy", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = seg.code,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFE2F1F8),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
                is RichSegment.CheckItem -> {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (seg.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (seg.checked) glass.neonMint else glass.neonAmber,
                            modifier = Modifier.padding(top = 2.dp).size(15.dp)
                        )
                        Text(
                            text = highlightMentions(seg.text, glass.neonAmber),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor
                        )
                    }
                }
                is RichSegment.Paragraph -> {
                    Text(
                        text = highlightMentions(seg.text, glass.neonAmber),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor
                    )
                }
            }
        }
    }
}

private sealed interface RichSegment {
    data class Paragraph(val text: String) : RichSegment
    data class CheckItem(val checked: Boolean, val text: String) : RichSegment
    data class CodeBlock(val lang: String, val code: String) : RichSegment
}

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
        if (trimmed.startsWith("```")) {
            flushPara()
            val lang = trimmed.removePrefix("```").trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            result.add(RichSegment.CodeBlock(lang, codeBuf.toString()))
        } else if (trimmed.startsWith("- [x] ", ignoreCase = true)) {
            flushPara()
            result.add(RichSegment.CheckItem(true, trimmed.drop(6)))
        } else if (trimmed.startsWith("- [ ] ")) {
            flushPara()
            result.add(RichSegment.CheckItem(false, trimmed.drop(6)))
        } else if (trimmed.isEmpty()) {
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

private fun highlightMentions(text: String, mentionColor: Color): AnnotatedString = buildAnnotatedString {
    val regex = Regex("""@[A-Za-z0-9_\-]+""")
    var lastEnd = 0
    for (m in regex.findAll(text)) {
        if (m.range.first > lastEnd) {
            append(text.substring(lastEnd, m.range.first))
        }
        withStyle(SpanStyle(color = mentionColor, fontWeight = FontWeight.Bold)) {
            append(m.value)
        }
        lastEnd = m.range.last + 1
    }
    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}
