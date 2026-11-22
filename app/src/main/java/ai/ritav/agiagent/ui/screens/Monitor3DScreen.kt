package ai.ritav.agiagent.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.GovernorMode
import ai.ritav.agiagent.domain.MemoryClass
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive 3D Rotating Agent Constellation + Real Device Hardware Telemetry (CPU/GPU/NPU/RAM/Storage/Thermal)
 * + Thermal Governor + Local Model Registry + Verified Memory Trust Zones.
 */
@Composable
fun Monitor3DScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val motion = LocalDeviceMotionState.current
    val agents = uiState.workspace.agents
    val profile = uiState.deviceProfile
    var userYaw by remember { mutableFloatStateOf(0f) }
    var userPitch by remember { mutableFloatStateOf(0.28f) }
    var showAddMemory by remember { mutableStateOf(false) }
    var showVectorStudio by remember { mutableStateOf(false) }
    var showAvatarStudio by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "constellation3d")
    val autoSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "autoSpin"
    )
    val tiltYawOffset = if (uiState.settings.reducedMotion) 0f else motion.tiltX * 0.42f
    val tiltPitchOffset = if (uiState.settings.reducedMotion) 0f else motion.tiltY * 0.28f
    val yaw = (if (uiState.settings.reducedMotion) 0f else autoSpin) + userYaw + tiltYawOffset
    val pitch = (userPitch + tiltPitchOffset).coerceIn(-1.1f, 1.1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("monitor_3d_screen"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Interactive 3D Rotating Agent Constellation Viewport
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.DeviceHub,
                title = strings.monitorTitle,
                subtitle = "Drag to orbit in 3D • 100% local device compute (₹0/$0 cloud cost)",
                tint = ElectricCyan,
                trailing = {
                    LiveStatusBeacon(
                        label = "${agents.size} LIVE",
                        tint = VerifiedMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .graphicsLayer {
                        rotationX = if (uiState.settings.reducedMotion) 0f else (pitch * 5f).coerceIn(-8f, 8f)
                        rotationY = if (uiState.settings.reducedMotion) 0f else (motion.tiltX * 6f).coerceIn(-8f, 8f)
                        cameraDistance = 14f * density
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            userYaw += drag.x * 0.008f
                            userPitch = (userPitch + drag.y * 0.006f).coerceIn(-1.1f, 1.1f)
                        }
                    }
                    .testTag("constellation_3d_canvas")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF0E233E), ObsidianCanvas, Color(0xFF050810))
                            )
                        )
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = minOf(size.width, size.height) * 0.36f
                        val fov = 460f

                        // 3D Latitude / Longitude wireframe shell
                        for (lat in -2..2) {
                            val phi = lat * 0.42f
                            val ringR = radius * cos(phi)
                            val yBase = radius * sin(phi)
                            var prev: Offset? = null
                            for (step in 0..36) {
                                val theta = (step / 36f) * (2 * PI).toFloat() + yaw
                                val x0 = cos(theta) * ringR
                                val z0 = sin(theta) * ringR
                                val y1 = yBase * cos(pitch) - z0 * sin(pitch)
                                val z1 = yBase * sin(pitch) + z0 * cos(pitch)
                                val scale = fov / (fov + z1 + 180f)
                                val pt = Offset(cx + x0 * scale, cy + y1 * scale)
                                if (prev != null) {
                                    drawLine(
                                        ElectricCyan.copy(alpha = (0.09f + scale * 0.14f).coerceIn(0.05f, 0.32f)),
                                        prev,
                                        pt,
                                        strokeWidth = 1.2f * scale
                                    )
                                }
                                prev = pt
                            }
                        }

                        // Project every agent onto a 3D Fibonacci sphere & depth-sort
                        data class ProjectedAgent(val x: Float, val y: Float, val z: Float, val scale: Float, val color: Color)
                        val count = agents.size.coerceAtLeast(1)
                        val projected = agents.mapIndexed { idx, ag ->
                            val goldenAngle = idx * 2.39996f
                            val yNorm = 1f - ((idx + 0.5f) / count) * 2f
                            val rAtY = kotlin.math.sqrt((1f - yNorm * yNorm).coerceAtLeast(0f))
                            val x0 = cos(goldenAngle + yaw) * rAtY * radius
                            val z0 = sin(goldenAngle + yaw) * rAtY * radius
                            val y0 = yNorm * radius
                            val y1 = y0 * cos(pitch) - z0 * sin(pitch)
                            val z1 = y0 * sin(pitch) + z0 * cos(pitch)
                            val scale = fov / (fov + z1 + 180f)
                            ProjectedAgent(cx + x0 * scale, cy + y1 * scale, z1, scale, Color(ag.species.accentHex))
                        }

                        // Draw 3D glowing neural beams from center core to orbiting agents
                        projected.forEach { p ->
                            drawLine(
                                color = p.color.copy(alpha = (0.28f * p.scale).coerceIn(0.10f, 0.55f)),
                                start = Offset(cx, cy),
                                end = Offset(p.x, p.y),
                                strokeWidth = 2.2f * p.scale,
                                cap = StrokeCap.Round
                            )
                        }

                        // Central core star
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, ElectricCyan, Color.Transparent),
                                center = Offset(cx, cy),
                                radius = 26f
                            ),
                            radius = 26f,
                            center = Offset(cx, cy)
                        )

                        // Draw depth-sorted agent spheres (back to front)
                        projected.sortedByDescending { it.z }.forEach { p ->
                            val r = (15f * p.scale).coerceIn(6f, 24f)
                            drawCircle(p.color.copy(alpha = 0.28f), r * 1.9f, Offset(p.x, p.y))
                            drawCircle(p.color, r, Offset(p.x, p.y))
                            drawCircle(Color.White.copy(alpha = 0.85f), r * 0.36f, Offset(p.x - r * 0.25f, p.y - r * 0.25f))
                        }
                    }

                    // HUD Overlays on 3D Canvas
                    Surface(
                        color = ObsidianCanvas.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    ) {
                        Text(
                            text = "LIVE 3D CONSTELLATION • ${agents.size} AGENTS",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                    Surface(
                        color = ObsidianCanvas.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    ) {
                        Text(
                            text = "Governor: ${uiState.settings.governorMode.label}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarAmber
                        )
                    }
                }
            }
        }

        // 2. Real Device Hardware Telemetry Card (CPU / GPU / NPU / RAM / Storage / Battery / Thermal)
        if (profile != null) {
            item {
                ProMaxSectionHeader(
                    icon = Icons.Default.Memory,
                    title = strings.deviceHealth,
                    subtitle = "${profile.deviceModel} • ${profile.osVersion}",
                    tint = VerifiedMint
                )
                Spacer(modifier = Modifier.height(8.dp))
                SpatialGlassCard(
                    accentColor = ElectricCyan,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(profile.acceleratorHint, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)

                    val usedRamRatio = ((profile.totalRamMb - profile.availRamMb).toFloat() / profile.totalRamMb.toFloat()).coerceIn(0f, 1f)
                    MetricBarRow(
                        icon = Icons.Default.Memory,
                        label = "RAM (${profile.availRamMb} MB free / ${profile.totalRamMb} MB)",
                        progress = usedRamRatio,
                        color = ElectricCyan
                    )

                    val usedStorageRatio = ((profile.totalStorageGb - profile.freeStorageGb).toFloat() / profile.totalStorageGb.toFloat()).coerceIn(0f, 1f)
                    MetricBarRow(
                        icon = Icons.Default.Storage,
                        label = "Local Storage (${profile.freeStorageGb} GB free / ${profile.totalStorageGb} GB)",
                        progress = usedStorageRatio,
                        color = VerifiedMint
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BatteryChargingFull, null, tint = SolarAmber, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Battery ${profile.batteryPct}% (${profile.batteryTempC}°C)", style = MaterialTheme.typography.labelMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Thermostat,
                                null,
                                tint = if (profile.thermalSeverity >= 3) BiolumCoral else VerifiedMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(profile.thermalStatusLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 3. Performance & Thermal Governor (Blueprint §36)
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null, tint = SolarAmber, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.thermalGovernor, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GovernorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.settings.governorMode == mode,
                        onClick = { viewModel.setGovernorMode(mode) },
                        label = { Text("${mode.label} (${mode.maxConcurrentAgents})") },
                        modifier = Modifier.testTag("governor_${mode.name}")
                    )
                }
            }
            Text(
                text = uiState.settings.governorMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // 4. Local On-Device Model Registry (Blueprint §52 & §66 Dual-Install)
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DeviceHub, null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Shared Local Model Registry (§52 & §66)", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(uiState.workspace.localModels, key = { it.id }) { model ->
            SpatialGlassCard(
                accentColor = if (model.isLatest) ElectricCyan else null,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(model.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (model.isLatest) "LATEST • v${model.version}" else "v${model.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (model.isLatest) VerifiedMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("${model.runtime} • ${model.accelerator} • ${model.sizeMb} MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("SHA-256: ${model.sha256Short}... • Shared across all agents (0 duplicate copies)", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }
        }

        // 5. Phase 3: Local On-Device Room Vector Database Console + Verified Memory Trust Zones
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.Memory,
                title = "Local Room Vector DB",
                subtitle = "${uiState.vectorStats.dimensions}-dim SQLite BLOB • ${uiState.vectorStats.totalVectors} vectors • ${uiState.vectorStats.preferenceCount} personal prefs",
                tint = ElectricCyan,
                trailing = {
                    LiveStatusBeacon(
                        label = "${String.format("%.1f", uiState.vectorStats.lastSearchLatencyMs)}ms",
                        tint = VerifiedMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            SpatialGlassCard(
                accentColor = ElectricCyan,
                cornerRadius = 18.dp,
                onClick = { showVectorStudio = true },
                modifier = Modifier.fillMaxWidth().testTag("open_vector_studio_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Semantic Vector Search Studio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Search long-term agent memories by cosine similarity, pin personal context, promote trust zones, or manage preferences (100% on-device).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { showVectorStudio = true }) {
                        Text("Explore")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.memoryTrust, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAddMemory = true }) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Text("Record Skill")
                }
            }
        }
        items(uiState.workspace.memories, key = { it.id }) { mem ->
            SpatialGlassCard(
                accentColor = VerifiedMint,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(mem.title, style = MaterialTheme.typography.titleSmall)
                    Text("${mem.memoryClass.label} • ${mem.trustZone.label}", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                }
                Text(mem.mechanism, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Confidence ${(mem.confidence * 100).toInt()}% • Evidence: ${mem.evidenceCount} verified runs", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
            }
        }

        // 6. Phase 4: Interactive Ritavino Avatar & Sensor Playground + Live Fleet Strip
        item {
            SpatialGlassCard(
                accentColor = SolarAmber,
                cornerRadius = 18.dp,
                onClick = { showAvatarStudio = true },
                modifier = Modifier.fillMaxWidth().testTag("monitor_open_avatar_studio")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = SolarAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ritavino Avatar & Gesture Studio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Test Accel/Gyro 3D tilt, Shake dizzy-giggle, Swipe Up/Down/Side reactions & customize 7 avatar accessories.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { showAvatarStudio = true }) {
                        Text("Play")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("Live Agent Fleet Status (§29) • Swipe or Tap Avatars", style = MaterialTheme.typography.titleMedium)
        }
        items(agents, key = { it.id }) { ag ->
            SpatialGlassCard(
                accentColor = Color(ag.species.accentHex),
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AgentSpiritAvatar(
                        species = ag.species,
                        status = ag.status,
                        size = 48.dp,
                        reducedMotion = uiState.settings.reducedMotion,
                        enableSwipeGestures = true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${ag.name} (${ag.role})", style = MaterialTheme.typography.titleSmall)
                        Text(ag.currentTaskSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = ag.status.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor(ag.status),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showAddMemory) {
        var title by remember { mutableStateOf("") }
        var mechanism by remember { mutableStateOf("") }
        var memClass by remember { mutableStateOf(MemoryClass.PROCEDURAL) }
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("Store Verified Knowledge (§39)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Store reusable mechanisms & relationships locally (never secrets).", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryClass.entries.forEach { mc ->
                            FilterChip(selected = mc == memClass, onClick = { memClass = mc }, label = { Text(mc.label) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Knowledge Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mechanism, onValueChange = { mechanism = it }, label = { Text("Verified Mechanism *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addVerifiedMemory(title, mechanism, memClass)
                        showAddMemory = false
                    },
                    enabled = title.isNotBlank() && mechanism.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddMemory = false }) { Text("Cancel") } }
        )
    }

    if (showVectorStudio) {
        VectorMemoryStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showVectorStudio = false }
        )
    }

    if (showAvatarStudio) {
        AvatarStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showAvatarStudio = false }
        )
    }
}

@Composable
private fun MetricBarRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    progress: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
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
