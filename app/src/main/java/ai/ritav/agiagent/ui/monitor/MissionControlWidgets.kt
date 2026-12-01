package ai.ritav.agiagent.ui.monitor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.AutoResumeChecklistState
import ai.ritav.agiagent.domain.DeviceCapabilityProfile
import ai.ritav.agiagent.domain.GovernorMode
import ai.ritav.agiagent.domain.HysteresisGovernorState
import ai.ritav.agiagent.domain.LocalModelManifest
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.TelemetrySample
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.IndigoAura
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlin.math.roundToInt

/**
 * Real-time Rolling Telemetry Sparklines (RAM %, Battery Temp °C with Hysteresis Thresholds, Concurrency)
 * combined with hardware capability profile bars.
 */
@Composable
fun RollingTelemetrySparklinesCard(
    title: String,
    profile: DeviceCapabilityProfile,
    history: List<TelemetrySample>,
    hysteresis: HysteresisGovernorState,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Memory,
            title = title,
            subtitle = "${profile.deviceModel} • ${profile.osVersion} • ${profile.cpuCores} cores (${profile.primaryAbi})",
            tint = glass.neonMint,
            trailing = {
                LiveStatusBeacon(
                    label = "${history.size} PTS",
                    tint = if (hysteresis.isThrottledByHysteresis) glass.neonCoral else glass.neonCyan,
                    reducedMotion = reducedMotion
                )
            }
        )

        SpatialGlassCard(
            accentColor = if (hysteresis.isThrottledByHysteresis) glass.neonCoral else glass.neonCyan,
            modifier = Modifier.fillMaxWidth().testTag("telemetry_sparklines_card")
        ) {
            Text(
                text = profile.acceleratorHint,
                style = MaterialTheme.typography.labelMedium,
                color = glass.neonCyan
            )

            // 3 Live Rolling Sparklines Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ramSeries = history.map { it.ramUsedPct }.ifEmpty { listOf(42f) }
                SparklineTile(
                    label = "RAM USED",
                    valueText = "${ramSeries.last().roundToInt()}%",
                    values = ramSeries,
                    minVal = 0f,
                    maxVal = 100f,
                    lineColor = glass.neonCyan,
                    modifier = Modifier.weight(1f)
                )

                val tempSeries = history.map { it.batteryTempC }.ifEmpty { listOf(profile.batteryTempC) }
                val latestTemp = tempSeries.last()
                val tempColor = when {
                    latestTemp >= hysteresis.highTempPauseC -> glass.neonCoral
                    latestTemp >= hysteresis.lowTempResumeC -> glass.neonAmber
                    else -> glass.neonMint
                }
                SparklineTile(
                    label = "THERMAL",
                    valueText = "${String.format("%.1f", latestTemp)}°C",
                    values = tempSeries,
                    minVal = 20f,
                    maxVal = 50f,
                    lineColor = tempColor,
                    highGuard = hysteresis.highTempPauseC,
                    lowGuard = hysteresis.lowTempResumeC,
                    modifier = Modifier.weight(1f)
                )

                val concSeries = history.map { it.activeConcurrency.toFloat() }.ifEmpty { listOf(1f) }
                SparklineTile(
                    label = "WORKERS",
                    valueText = "${concSeries.last().roundToInt()}/${hysteresis.customMaxConcurrency}",
                    values = concSeries,
                    minVal = 0f,
                    maxVal = 8f,
                    lineColor = glass.neonIndigo,
                    highGuard = hysteresis.customMaxConcurrency.toFloat(),
                    modifier = Modifier.weight(1f)
                )
            }

            // RAM & Storage Live Bars
            val usedRamRatio = ((profile.totalRamMb - profile.availRamMb).toFloat() / profile.totalRamMb.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            HardwareBarRow(
                icon = Icons.Default.Memory,
                label = "RAM (${profile.availRamMb} MB free / ${profile.totalRamMb} MB)",
                progress = usedRamRatio,
                color = glass.neonCyan
            )

            val usedStorageRatio = ((profile.totalStorageGb - profile.freeStorageGb).toFloat() / profile.totalStorageGb.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            HardwareBarRow(
                icon = Icons.Default.Storage,
                label = "Local Storage (${profile.freeStorageGb} GB free / ${profile.totalStorageGb} GB)",
                progress = usedStorageRatio,
                color = glass.neonMint
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BatteryChargingFull, null, tint = glass.neonAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Battery ${profile.batteryPct}% (${String.format("%.1f", profile.batteryTempC)}°C)", style = MaterialTheme.typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Thermostat,
                        null,
                        tint = if (profile.thermalSeverity >= 3) glass.neonCoral else glass.neonMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(profile.thermalStatusLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun SparklineTile(
    label: String,
    valueText: String,
    values: List<Float>,
    minVal: Float,
    maxVal: Float,
    lineColor: Color,
    highGuard: Float? = null,
    lowGuard: Float? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.75.dp, lineColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(valueText, style = MaterialTheme.typography.labelSmall, color = lineColor, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                val range = (maxVal - minVal).coerceAtLeast(1f)
                fun yFor(v: Float): Float {
                    val norm = ((v - minVal) / range).coerceIn(0f, 1f)
                    return size.height - norm * (size.height - 6f) - 3f
                }

                // Optional Hysteresis High/Low threshold guide lines
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                if (highGuard != null) {
                    val gy = yFor(highGuard)
                    drawLine(BiolumCoral.copy(alpha = 0.6f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.4f, pathEffect = dash)
                }
                if (lowGuard != null) {
                    val ly = yFor(lowGuard)
                    drawLine(VerifiedMint.copy(alpha = 0.5f), Offset(0f, ly), Offset(size.width, ly), strokeWidth = 1.2f, pathEffect = dash)
                }

                val pts = if (values.size == 1) {
                    val y = yFor(values[0])
                    listOf(Offset(0f, y), Offset(size.width, y))
                } else {
                    val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                    values.mapIndexed { i, v -> Offset(i * stepX, yFor(v)) }
                }

                val strokePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                }
                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(pts.last().x, size.height)
                    lineTo(pts.first().x, size.height)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.30f), Color.Transparent))
                )
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(color = Color.White, radius = 3.2f, center = pts.last())
                drawCircle(color = lineColor, radius = 5.4f, center = pts.last(), style = Stroke(width = 1.6f))
            }
        }
    }
}

@Composable
private fun HardwareBarRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    progress: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surface
        )
    }
}

/**
 * Hysteresis & Cooldown Thermal Governor + Custom Max Concurrency + Per-Project Priority Weights
 */
@Composable
fun HysteresisGovernorCard(
    title: String,
    currentMode: GovernorMode,
    hysteresis: HysteresisGovernorState,
    projects: List<Project>,
    reducedMotion: Boolean,
    onSelectMode: (GovernorMode) -> Unit,
    onMaxConcurrencyChange: (Int) -> Unit,
    onProjectWeightChange: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Speed,
            title = title,
            subtitle = "Pause ≥ ${hysteresis.highTempPauseC}°C • Resume ≤ ${hysteresis.lowTempResumeC}°C • 45s Cooldown",
            tint = glass.neonAmber,
            trailing = {
                LiveStatusBeacon(
                    label = if (hysteresis.isThrottledByHysteresis) "COOL ${hysteresis.cooldownSecondsRemaining}s" else "ARMED",
                    tint = if (hysteresis.isThrottledByHysteresis) glass.neonCoral else glass.neonMint,
                    reducedMotion = reducedMotion
                )
            }
        )

        SpatialGlassCard(
            accentColor = if (hysteresis.isThrottledByHysteresis) glass.neonCoral else glass.neonAmber,
            modifier = Modifier.fillMaxWidth().testTag("hysteresis_governor_card")
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GovernorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = currentMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text("${mode.label} (${mode.maxConcurrentAgents})") },
                        modifier = Modifier.testTag("governor_${mode.name}")
                    )
                }
            }

            Text(
                text = currentMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val hystTint = if (hysteresis.isThrottledByHysteresis) glass.neonCoral else glass.neonMint
            Surface(
                color = hystTint.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.75.dp, hystTint.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = hysteresis.lastTransitionReason,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = hystTint
                )
            }

            // Custom Max Local Concurrency Slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Custom Local Worker Concurrency Cap", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text("${hysteresis.customMaxConcurrency} concurrent agents", style = MaterialTheme.typography.labelMedium, color = glass.neonCyan, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = hysteresis.customMaxConcurrency.toFloat(),
                    onValueChange = { onMaxConcurrencyChange(it.roundToInt()) },
                    valueRange = 1f..8f,
                    steps = 6,
                    colors = SliderDefaults.colors(thumbColor = glass.neonCyan, activeTrackColor = glass.neonCyan),
                    modifier = Modifier.testTag("governor_concurrency_slider")
                )
            }

            // Per-Project Scheduling Priority Weights (1..5)
            if (projects.isNotEmpty()) {
                Text("Project Scheduling Priority Weights", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                projects.take(4).forEach { proj ->
                    val weight = hysteresis.projectPriorityWeights[proj.id] ?: 3
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = proj.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..5).forEach { w ->
                                FilterChip(
                                    selected = weight == w,
                                    onClick = { onProjectWeightChange(proj.id, w) },
                                    label = { Text("$w") },
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 24x7 Autonomous Scheduler & 8-Step Safe Auto-Resume Checklist (Blueprint §33 & §34)
 */
@Composable
fun Scheduler24x7Card(
    agents: List<AgentNode>,
    sleepSecondsRemaining: Int,
    autoResumeState: AutoResumeChecklistState,
    reducedMotion: Boolean,
    onScheduleSleep: (scope: String, targetAgentId: String?, minutes: Int) -> Unit,
    onRunAutoResume: (scope: String, targetAgentId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val realAgents = remember(agents) { agents.filter { it.category == NodeCategory.AGENT } }
    var selectedScope by remember { mutableStateOf("PROJECT") }
    var targetAgentId by remember(realAgents) { mutableStateOf(realAgents.firstOrNull()?.id) }

    val eightSteps = remember {
        listOf(
            "Saved State",
            "Project Scope",
            "Thermal Budget",
            "Approvals",
            "Vector Context",
            "Model File",
            "Wake Targets",
            "Keep Queues Paused"
        )
    }

    val sleepingCount = remember(realAgents) { realAgents.count { it.status == AgentStatus.SLEEPING } }
    val formattedTimer = remember(sleepSecondsRemaining) {
        val mins = sleepSecondsRemaining / 60
        val secs = sleepSecondsRemaining % 60
        String.format("%02d:%02d", mins, secs)
    }

    val glass = LocalRitavGlass.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Schedule,
            title = "24×7 Scheduler & Auto-Resume (§33/§34)",
            subtitle = "Atomic checkpoints • Scoped sleep • 8-step safe wake verification",
            tint = glass.neonIndigo,
            trailing = {
                LiveStatusBeacon(
                    label = when {
                        sleepSecondsRemaining > 0 -> "SLEEP $formattedTimer"
                        sleepingCount > 0 -> "$sleepingCount SLEEPING"
                        else -> "ACTIVE 24×7"
                    },
                    tint = if (sleepSecondsRemaining > 0 || sleepingCount > 0) glass.neonIndigo else glass.neonMint,
                    reducedMotion = reducedMotion
                )
            }
        )

        SpatialGlassCard(
            accentColor = glass.neonIndigo,
            modifier = Modifier.fillMaxWidth().testTag("scheduler_24x7_card")
        ) {
            // Scope Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("AGENT" to "Single Agent", "PROJECT" to "Active Project", "WORKSPACE" to "Workspace").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedScope == key,
                        onClick = { selectedScope = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("sleep_scope_$key")
                    )
                }
            }

            if (selectedScope == "AGENT" && realAgents.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    realAgents.forEach { ag ->
                        FilterChip(
                            selected = targetAgentId == ag.id,
                            onClick = { targetAgentId = ag.id },
                            label = { Text(ag.name) }
                        )
                    }
                }
            }

            // Duration Quick Pills
            Text("Schedule Scoped Sleep (Atomic Checkpoint Saved):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15 to "15m", 60 to "1h", 240 to "4h", 480 to "8h").forEach { (mins, label) ->
                    OutlinedButton(
                        onClick = { onScheduleSleep(selectedScope, targetAgentId, mins) },
                        modifier = Modifier.weight(1f).testTag("sleep_duration_$label")
                    ) {
                        Icon(Icons.Default.Bedtime, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(label, maxLines = 1)
                    }
                }
            }

            // 8-Step Safe Auto-Resume Checklist Visualizer
            Text("8-Step Safe Auto-Resume Checklist (§34)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = glass.neonCyan)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                eightSteps.forEachIndexed { idx, stepLabel ->
                    val done = autoResumeState.completed || (autoResumeState.activeStepIndex > idx)
                    val active = autoResumeState.isRunning && autoResumeState.activeStepIndex == idx
                    val chipColor = when {
                        done -> glass.neonMint
                        active -> glass.neonCyan
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    }
                    Surface(
                        color = chipColor.copy(alpha = if (done || active) 0.16f else 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.85.dp, chipColor.copy(alpha = if (done || active) 0.65f else 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (done) {
                                Icon(Icons.Default.CheckCircle, null, tint = glass.neonMint, modifier = Modifier.size(13.dp))
                            }
                            Text(
                                text = "${idx + 1}. $stepLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (done || active) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Text(
                text = autoResumeState.statusNote,
                style = MaterialTheme.typography.bodySmall,
                color = if (autoResumeState.completed) glass.neonMint else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = { onRunAutoResume(selectedScope, if (selectedScope == "AGENT") targetAgentId else null) },
                enabled = !autoResumeState.isRunning,
                modifier = Modifier.fillMaxWidth().testTag("run_8step_auto_resume_btn")
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (autoResumeState.isRunning) "Verifying 8-Step Checkpoint..." else "Wake Selected Agents (8-Step Safety Check)")
            }
        }
    }
}

/**
 * Shared Local Model Registry Pro (Blueprint §52 & §66 Dual-Install Ecosystem)
 */
@Composable
fun SharedLocalModelRegistrySection(
    models: List<LocalModelManifest>,
    reducedMotion: Boolean,
    onVerifyDigest: (String) -> Unit,
    onPromoteActive: (String) -> Unit,
    onOpenRegisterDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.DeviceHub,
            title = "Shared Local Model Registry (§52 & §66)",
            subtitle = "Catalogue entries • import a local GGUF before file verification",
            tint = glass.neonCyan,
            trailing = {
                TextButton(
                    onClick = onOpenRegisterDialog,
                    modifier = Modifier.testTag("register_local_model_btn")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Text("Register")
                }
            }
        )

        Surface(
            color = glass.neonMint.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.85.dp, glass.neonMint.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.DeviceHub, null, tint = glass.neonCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Catalogue metadata only • ecosystem sharing requires a verified file link",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.neonMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LiveStatusBeacon(
                    label = "${models.size} ENTRIES",
                    tint = glass.neonCyan,
                    reducedMotion = reducedMotion
                )
            }
        }

        models.forEach { model ->
            SpatialGlassCard(
                accentColor = if (model.isLatest) glass.neonCyan else null,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth().testTag("local_model_${model.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(model.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${model.runtime} • ${model.accelerator} • ${model.sizeMb} MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val channelTint = when (model.channelTag.lowercase()) {
                            "canary" -> glass.neonAmber
                            "lts" -> glass.neonIndigo
                            else -> glass.neonMint
                        }
                        Surface(
                            color = channelTint.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = model.channelTag.uppercase(),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = channelTint,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = if (model.isLatest) glass.neonCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (model.isLatest) "ACTIVE v${model.version}" else "v${model.version}",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (model.isLatest) glass.neonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Text(
                    text = if (model.localFileId.isNullOrBlank() || !model.isInstalledLocally) {
                        "File integrity: Not verified • Catalogue metadata only"
                    } else {
                        "SHA-256: ${model.sha256Short}… • ${if (model.verifiedIntegrity) "Integrity Verified" else "Unverified"}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (model.verifiedIntegrity && !model.localFileId.isNullOrBlank()) glass.neonMint else glass.neonAmber
                )
                model.rollbackVersion?.let { rb ->
                    Text(
                        text = "Instant Rollback Pointer: $rb (zero re-download)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onVerifyDigest(model.id) },
                        enabled = model.isInstalledLocally && !model.localFileId.isNullOrBlank(),
                        modifier = Modifier.weight(1f).testTag("verify_model_${model.id}")
                    ) {
                        Icon(Icons.Default.Security, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Verify SHA-256", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onPromoteActive(model.id) },
                        enabled = !model.isLatest && model.isInstalledLocally && model.verifiedIntegrity && !model.localFileId.isNullOrBlank(),
                        modifier = Modifier.weight(1f).testTag("activate_model_${model.id}")
                    ) {
                        Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (model.isLatest) "Active Default" else "Activate / Rollback", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun RegisterLocalModelDialog(
    onRegister: (name: String, version: String, runtime: String, accelerator: String, sizeMb: Int, channelTag: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("2.2.0") }
    var runtime by remember { mutableStateOf("llama.cpp / GGUF Q4_K_M") }
    var accelerator by remember { mutableStateOf("CPU + Vulkan GPU + NPU") }
    var sizeText by remember { mutableStateOf("1450") }
    var channel by remember { mutableStateOf("stable") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Shared Local Model (§52)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This adds catalogue metadata only. It does not download, install, verify, or share model weights. Import a GGUF under AI Models first.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("stable", "canary", "lts").forEach { tag ->
                        FilterChip(
                            selected = channel == tag,
                            onClick = { channel = tag },
                            label = { Text(tag.uppercase()) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Model Name *") },
                    placeholder = { Text("e.g., Ritav Nano-3B Instruct") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = version,
                        onValueChange = { version = it },
                        label = { Text("Version") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sizeText,
                        onValueChange = { sizeText = it.filter(Char::isDigit) },
                        label = { Text("Size (MB)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = runtime,
                    onValueChange = { runtime = it },
                    label = { Text("Runtime Engine") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accelerator,
                    onValueChange = { accelerator = it },
                    label = { Text("Hardware Accelerator") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onRegister(
                        name,
                        version,
                        runtime,
                        accelerator,
                        sizeText.toIntOrNull() ?: 1200,
                        channel
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank()
            ) {
                Text("Add Catalogue Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
