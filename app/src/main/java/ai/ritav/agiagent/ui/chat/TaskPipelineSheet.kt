package ai.ritav.agiagent.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.TaskItem
import ai.ritav.agiagent.domain.TaskLifecycleState
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

private val CANONICAL_STAGES = listOf(
    TaskLifecycleState.CREATED to "1.Created",
    TaskLifecycleState.UNDERSTANDING to "2.Understand",
    TaskLifecycleState.PLANNING to "3.Plan",
    TaskLifecycleState.WAITING_PERMISSION to "4.Wait",
    TaskLifecycleState.EXECUTING to "5.Execute",
    TaskLifecycleState.VERIFYING to "6.Verify",
    TaskLifecycleState.DELIVERING to "7.Deliver",
    TaskLifecycleState.LEARNING to "8.Learn",
    TaskLifecycleState.COMPLETED to "9.Done"
)

/**
 * Full-Screen Phase 5 Durable 10-Stage Task Runtime Studio (Blueprint §16–§17).
 * - Visual 10-stage stepper per task
 * - Durable local SQLite checkpoint trail inspector
 * - Dependency & Approval-Gate non-blocking proof banner
 * - Create new durable tasks with optional dependency & approval gate
 */
@Composable
fun TaskPipelineDialog(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val tasks = uiState.activeProjectTasks
    val agents = uiState.activeProjectAgents.filter { it.category == NodeCategory.AGENT }

    var showCreateForm by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var selectedAgentId by remember(agents) { mutableStateOf(agents.firstOrNull()?.id.orEmpty()) }
    var selectedDepId by remember { mutableStateOf<String?>(null) }
    var armApprovalGate by remember { mutableStateOf(false) }

    val waitingCount = tasks.count {
        it.state == TaskLifecycleState.WAITING_PERMISSION || it.state == TaskLifecycleState.WAITING_DEPENDENCY
    }
    val activeRunningCount = tasks.count {
        it.state in setOf(
            TaskLifecycleState.CREATED,
            TaskLifecycleState.UNDERSTANDING,
            TaskLifecycleState.PLANNING,
            TaskLifecycleState.EXECUTING,
            TaskLifecycleState.VERIFYING,
            TaskLifecycleState.DELIVERING,
            TaskLifecycleState.LEARNING
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .testTag("task_pipeline_studio_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = glass.dockFill,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ProMaxSectionHeader(
                            icon = Icons.Default.FastForward,
                            title = "10-Stage Durable Task Runtime",
                            subtitle = "${tasks.size} local checkpointed tasks • §16-§17 non-blocking engine",
                            tint = ElectricCyan
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_task_pipeline_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Close Task Studio")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Blueprint §17 Non-Blocking Execution Proof Strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (waitingCount > 0) SolarAmber.copy(alpha = 0.12f) else VerifiedMint.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, if (waitingCount > 0) SolarAmber.copy(alpha = 0.55f) else VerifiedMint.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (waitingCount > 0) {
                                    "Non-Blocking Proof: $waitingCount waiting • $activeRunningCount peer(s) running freely"
                                } else {
                                    "All local durable queues healthy ($activeRunningCount active, ${tasks.count { it.state == TaskLifecycleState.COMPLETED }} done)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (waitingCount > 0) SolarAmber else VerifiedMint,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Waiting tasks save SQLite checkpoints and never stall unrelated agents.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = { showCreateForm = !showCreateForm },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("toggle_new_task_form_btn")
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(if (showCreateForm) "Hide" else "New Task")
                        }
                    }
                }

                // Inline New Durable Task Composer
                if (showCreateForm) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SpatialGlassCard(accentColor = ElectricCyan, modifier = Modifier.fillMaxWidth()) {
                        Text("Dispatch New Durable Task", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Task Objective *") },
                            placeholder = { Text("e.g., Audit offline Room vectors & generate summary") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("new_durable_task_input")
                        )
                        Text("Assign Specialist Agent:", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            agents.forEach { ag ->
                                FilterChip(
                                    selected = ag.id == selectedAgentId,
                                    onClick = { selectedAgentId = ag.id },
                                    label = { Text("${ag.name} (${ag.role})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (tasks.isNotEmpty()) {
                            Text("Optional Dependency (runs after):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedDepId == null,
                                    onClick = { selectedDepId = null },
                                    label = { Text("None", style = MaterialTheme.typography.labelSmall) }
                                )
                                tasks.filter { it.state != TaskLifecycleState.COMPLETED }.take(5).forEach { dep ->
                                    FilterChip(
                                        selected = selectedDepId == dep.id,
                                        onClick = { selectedDepId = dep.id },
                                        label = { Text(dep.title.take(22), style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { armApprovalGate = !armApprovalGate }
                        ) {
                            Checkbox(checked = armApprovalGate, onCheckedChange = { armApprovalGate = it })
                            Text("Require Owner Approval Gate before Stage 5 (Executing)", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                viewModel.createDurableTask(
                                    agentId = selectedAgentId,
                                    title = newTitle,
                                    dependsOnTaskId = selectedDepId,
                                    requiresApprovalGate = armApprovalGate
                                )
                                newTitle = ""
                                selectedDepId = null
                                armApprovalGate = false
                                showCreateForm = false
                            },
                            enabled = newTitle.isNotBlank() && selectedAgentId.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("submit_durable_task_btn")
                        ) {
                            Text("Queue Checkpointed Task")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Task Cards List
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (tasks.isEmpty()) {
                        item {
                            SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text("No durable tasks queued in this project yet.", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Tap '+ New Task' above to watch a task progress through all 10 durable stages with checkpoints and auto-learning!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(tasks, key = { it.id }) { task ->
                            val agent = agents.firstOrNull { it.id == task.assignedAgentId }
                            val depTitle = task.dependsOnTaskId?.let { id -> tasks.firstOrNull { it.id == id }?.title }
                            DurableTaskCard(
                                task = task,
                                agent = agent,
                                dependencyTitle = depTitle,
                                reducedMotion = uiState.settings.reducedMotion,
                                onRunAuto = { viewModel.runAutoTaskPipeline(task.id) },
                                onNextStage = { viewModel.advanceTaskStage(task.id) },
                                onTogglePause = { viewModel.toggleTaskPauseResume(task.id) },
                                onGrantPermission = { viewModel.resolveWaitingTaskPermission(task.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurableTaskCard(
    task: TaskItem,
    agent: AgentNode?,
    dependencyTitle: String?,
    reducedMotion: Boolean,
    onRunAuto: () -> Unit,
    onNextStage: () -> Unit,
    onTogglePause: () -> Unit,
    onGrantPermission: () -> Unit
) {
    var expandedHistory by remember { mutableStateOf(false) }
    val accent = when (task.state) {
        TaskLifecycleState.COMPLETED -> VerifiedMint
        TaskLifecycleState.WAITING_PERMISSION, TaskLifecycleState.WAITING_DEPENDENCY -> SolarAmber
        TaskLifecycleState.FAILED, TaskLifecycleState.CANCELLED -> BiolumCoral
        else -> ElectricCyan
    }

    SpatialGlassCard(
        accentColor = accent,
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth().testTag("durable_task_card_${task.id}")
    ) {
        // Title & Assigned Agent Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (agent != null) {
                    AgentSpiritAvatar(
                        species = agent.species,
                        status = agent.status,
                        size = 38.dp,
                        reducedMotion = reducedMotion,
                        interactive = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column {
                    Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${agent?.name ?: "Agent"} • ${task.expectedRole}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }
            LiveStatusBeacon(
                label = task.state.label.uppercase(),
                tint = accent,
                reducedMotion = reducedMotion
            )
        }

        // Dependency Badge
        if (dependencyTitle != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Link, null, tint = SolarAmber, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Depends on: $dependencyTitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = SolarAmber
                )
            }
        }

        // Visual 10-Stage Horizontal Stepper
        TenStageStepperRow(currentState = task.state)

        // Progress Bar
        LinearProgressIndicator(
            progress = { task.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
            color = accent,
            trackColor = ObsidianCanvas.copy(alpha = 0.65f)
        )

        // Current Checkpoint & Next Step
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Checkpoint: ${task.checkpoint}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Next: ${task.nextStep}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Action Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (task.state) {
                TaskLifecycleState.WAITING_PERMISSION -> {
                    Button(
                        onClick = onGrantPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = ObsidianCanvas),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("grant_task_perm_btn_${task.id}")
                    ) {
                        Icon(Icons.Default.VerifiedUser, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Grant Permission", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                TaskLifecycleState.COMPLETED -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = VerifiedMint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Verified & Saved to Room Vector DB", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                    }
                }
                else -> {
                    Button(
                        onClick = onRunAuto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("run_task_auto_btn_${task.id}")
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Run", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onNextStage,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("step_task_btn_${task.id}")
                    ) {
                        Icon(Icons.Default.FastForward, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Step", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onTogglePause,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            if (task.state == TaskLifecycleState.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                            null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(if (task.state == TaskLifecycleState.PAUSED) "Resume" else "Pause", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expandedHistory = !expandedHistory }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Default.History, null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "Log (${task.checkpointHistory.size.coerceAtLeast(1)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }

        // Durable Checkpoint Trail Inspector
        if (expandedHistory) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianCanvas.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, null, tint = VerifiedMint, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Durable Local Checkpoint Trail", style = MaterialTheme.typography.labelSmall, color = VerifiedMint, fontWeight = FontWeight.Bold)
                    }
                    val entries = task.checkpointHistory.ifEmpty { listOf(task.checkpoint) }
                    entries.forEachIndexed { idx, entry ->
                        Text(
                            text = "#${idx + 1} $entry",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD5E6F2)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TenStageStepperRow(currentState: TaskLifecycleState) {
    val activeIdx = when (currentState) {
        TaskLifecycleState.CREATED -> 0
        TaskLifecycleState.UNDERSTANDING -> 1
        TaskLifecycleState.PLANNING -> 2
        TaskLifecycleState.WAITING_PERMISSION, TaskLifecycleState.WAITING_DEPENDENCY -> 3
        TaskLifecycleState.EXECUTING, TaskLifecycleState.PAUSED, TaskLifecycleState.RECOVERING -> 4
        TaskLifecycleState.VERIFYING -> 5
        TaskLifecycleState.DELIVERING -> 6
        TaskLifecycleState.LEARNING -> 7
        TaskLifecycleState.COMPLETED -> 8
        else -> 0
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CANONICAL_STAGES.forEachIndexed { idx, (_, label) ->
            val passed = idx < activeIdx
            val current = idx == activeIdx
            val chipColor = when {
                current && (currentState == TaskLifecycleState.WAITING_PERMISSION || currentState == TaskLifecycleState.WAITING_DEPENDENCY) -> SolarAmber
                current -> ElectricCyan
                passed -> VerifiedMint
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(chipColor.copy(alpha = if (current) 0.24f else if (passed) 0.14f else 0.08f))
                    .border(
                        width = if (current) 1.2.dp else 0.8.dp,
                        color = chipColor.copy(alpha = if (current || passed) 0.85f else 0.35f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(chipColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (current || passed) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
