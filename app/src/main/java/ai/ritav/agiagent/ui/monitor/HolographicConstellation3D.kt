package ai.ritav.agiagent.ui.monitor

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.ActiveWirePacket
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.GovernorMode
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.WireFlowDirection
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.IndigoAura
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal fun monitorStatusColor(status: AgentStatus): Color = when (status) {
    AgentStatus.READY -> VerifiedMint
    AgentStatus.WORKING -> ElectricCyan
    AgentStatus.WAITING_PERMISSION, AgentStatus.WAITING_DEPENDENCY -> SolarAmber
    AgentStatus.SLEEPING -> IndigoAura
    AgentStatus.PAUSED, AgentStatus.OFFLINE -> Color(0xFF94A3B8)
    AgentStatus.RECOVERING -> SolarAmber
    AgentStatus.COMPLETED -> VerifiedMint
    AgentStatus.ERROR -> BiolumCoral
}

private data class ProjectedOrb(
    val agent: AgentNode,
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val radius: Float,
    val color: Color
)

/**
 * Phase 7 Pro-Max Interactive 3D Holographic Agent Constellation:
 * - Real gyroscope/accelerometer tilt parallax + drag-to-orbit camera
 * - Interactive tap hit-testing on 3D projected agent orbs
 * - 3D inter-agent wire beams with animated signal packets
 * - Floating holographic Agent Telemetry inspection card on orb selection
 */
@Composable
fun HolographicConstellation3D(
    agents: List<AgentNode>,
    wires: List<GraphWire>,
    activeWirePackets: Map<String, ActiveWirePacket> = emptyMap(),
    governorMode: GovernorMode,
    isHysteresisThrottled: Boolean,
    reducedMotion: Boolean,
    onTogglePause: (String) -> Unit,
    onSleepAgent: (String, Int) -> Unit,
    onWakeWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalDeviceMotionState.current
    var userYaw by remember { mutableFloatStateOf(0f) }
    var userPitch by remember { mutableFloatStateOf(0.28f) }
    var selectedAgentId by remember { mutableStateOf<String?>(null) }
    var lastProjected by remember { mutableStateOf<List<ProjectedOrb>>(emptyList()) }

    val infinite = rememberInfiniteTransition(label = "holoConstellation3d")
    val autoSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing)),
        label = "autoSpin"
    )
    val reticlePulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1_100), RepeatMode.Reverse),
        label = "reticlePulse"
    )

    val tiltYawOffset = if (reducedMotion) 0f else motion.tiltX * 0.45f
    val tiltPitchOffset = if (reducedMotion) 0f else motion.tiltY * 0.30f
    val yaw = (if (reducedMotion) 0f else autoSpin) + userYaw + tiltYawOffset
    val pitch = (userPitch + tiltPitchOffset).coerceIn(-1.15f, 1.15f)

    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(235, 226, 244, 255)
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(200, 4, 10, 22))
        }
    }

    val selectedAgent = remember(selectedAgentId, agents) {
        agents.firstOrNull { it.id == selectedAgentId }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(
                width = 1.2.dp,
                color = if (isHysteresisThrottled) BiolumCoral.copy(alpha = 0.65f) else ElectricCyan.copy(alpha = 0.48f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(276.dp)
                .graphicsLayer {
                    rotationX = if (reducedMotion) 0f else (pitch * 4.5f).coerceIn(-7f, 7f)
                    rotationY = if (reducedMotion) 0f else (motion.tiltX * 5.5f).coerceIn(-7f, 7f)
                    cameraDistance = 14f * density
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        userYaw += drag.x * 0.0085f
                        userPitch = (userPitch + drag.y * 0.0065f).coerceIn(-1.15f, 1.15f)
                    }
                }
                .pointerInput(agents) {
                    detectTapGestures { tapOffset ->
                        val hit = lastProjected
                            .sortedBy { it.z } // prefer foreground orb
                            .firstOrNull { orb ->
                                hypot(tapOffset.x - orb.x, tapOffset.y - orb.y) <= (orb.radius + 26f)
                            }
                        selectedAgentId = if (hit?.agent?.id == selectedAgentId) null else hit?.agent?.id
                    }
                }
                .testTag("constellation_3d_canvas")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0F2744), ObsidianCanvas, Color(0xFF04070E))
                        )
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = minOf(size.width, size.height) * 0.37f
                    val fov = 470f

                    // Subtle atmospheric halo ring
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.14f),
                                IndigoAura.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = radius * 1.45f
                        ),
                        radius = radius * 1.45f,
                        center = Offset(cx, cy)
                    )

                    // 1. Latitude holographic rings
                    for (lat in -2..2) {
                        val phi = lat * 0.44f
                        val ringR = radius * cos(phi)
                        val yBase = radius * sin(phi)
                        var prev: Offset? = null
                        for (step in 0..36) {
                            val theta = (step / 36f) * (2 * PI).toFloat() + yaw
                            val x0 = cos(theta) * ringR
                            val z0 = sin(theta) * ringR
                            val y1 = yBase * cos(pitch) - z0 * sin(pitch)
                            val z1 = yBase * sin(pitch) + z0 * cos(pitch)
                            val scale = fov / (fov + z1 + 190f)
                            val pt = Offset(cx + x0 * scale, cy + y1 * scale)
                            if (prev != null) {
                                drawLine(
                                    color = ElectricCyan.copy(alpha = (0.08f + scale * 0.13f).coerceIn(0.05f, 0.28f)),
                                    start = prev,
                                    end = pt,
                                    strokeWidth = 1.15f * scale
                                )
                            }
                            prev = pt
                        }
                    }

                    // 2. Longitude meridian arcs
                    for (lon in 0 until 4) {
                        val lonAngle = lon * (PI.toFloat() / 4f) + yaw
                        var prev: Offset? = null
                        for (step in 0..28) {
                            val phi = (step / 28f) * (2 * PI).toFloat()
                            val x0 = cos(lonAngle) * cos(phi) * radius
                            val y0 = sin(phi) * radius
                            val z0 = sin(lonAngle) * cos(phi) * radius
                            val y1 = y0 * cos(pitch) - z0 * sin(pitch)
                            val z1 = y0 * sin(pitch) + z0 * cos(pitch)
                            val scale = fov / (fov + z1 + 190f)
                            val pt = Offset(cx + x0 * scale, cy + y1 * scale)
                            if (prev != null) {
                                drawLine(
                                    color = IndigoAura.copy(alpha = (0.05f + scale * 0.10f).coerceIn(0.04f, 0.20f)),
                                    start = prev,
                                    end = pt,
                                    strokeWidth = 1.0f * scale
                                )
                            }
                            prev = pt
                        }
                    }

                    // 3. Project every agent onto a 3D Fibonacci sphere
                    val count = agents.size.coerceAtLeast(1)
                    val projected = agents.mapIndexed { idx, ag ->
                        val goldenAngle = idx * 2.39996f
                        val yNorm = 1f - ((idx + 0.5f) / count) * 2f
                        val rAtY = sqrt((1f - yNorm * yNorm).coerceAtLeast(0f))
                        val x0 = cos(goldenAngle + yaw) * rAtY * radius
                        val z0 = sin(goldenAngle + yaw) * rAtY * radius
                        val y0 = yNorm * radius
                        val y1 = y0 * cos(pitch) - z0 * sin(pitch)
                        val z1 = y0 * sin(pitch) + z0 * cos(pitch)
                        val scale = fov / (fov + z1 + 190f)
                        val orbR = (15.5f * scale).coerceIn(7f, 24f)
                        ProjectedOrb(
                            agent = ag,
                            x = cx + x0 * scale,
                            y = cy + y1 * scale,
                            z = z1,
                            scale = scale,
                            radius = orbR,
                            color = Color(ag.species.accentHex)
                        )
                    }
                    lastProjected = projected
                    val orbById = projected.associateBy { it.agent.id }

                    // 4. Draw glowing neural spokes from core star
                    projected.forEach { p ->
                        drawLine(
                            color = p.color.copy(alpha = (0.20f * p.scale).coerceIn(0.07f, 0.40f)),
                            start = Offset(cx, cy),
                            end = Offset(p.x, p.y),
                            strokeWidth = 1.6f * p.scale,
                            cap = StrokeCap.Round
                        )
                    }

                    // 5. Draw 3D inter-agent Blueprint wire beams + REAL event-driven directional packets only
                    wires.forEach { wire ->
                        val src = orbById[wire.sourceNodeId]
                        val dst = orbById[wire.targetNodeId]
                        if (src != null && dst != null) {
                            val activePacket = activeWirePackets[wire.id]
                            val wireColor = when {
                                activePacket?.direction == WireFlowDirection.REVERSE -> SolarAmber
                                activePacket != null -> VerifiedMint
                                else -> Color(wire.portType.colorHex)
                            }
                            val avgScale = (src.scale + dst.scale) * 0.5f
                            drawLine(
                                color = wireColor.copy(alpha = (if (activePacket != null) 0.85f else 0.30f) * avgScale.coerceIn(0.45f, 1f)),
                                start = Offset(src.x, src.y),
                                end = Offset(dst.x, dst.y),
                                strokeWidth = (if (activePacket != null) 3.4f else 2.2f) * avgScale,
                                cap = StrokeCap.Round
                            )
                            if (activePacket != null) {
                                val t = if (activePacket.direction == WireFlowDirection.FORWARD) {
                                    activePacket.progress.coerceIn(0f, 1f)
                                } else {
                                    (1f - activePacket.progress).coerceIn(0f, 1f)
                                }
                                val px = src.x + (dst.x - src.x) * t
                                val py = src.y + (dst.y - src.y) * t
                                drawCircle(
                                    color = wireColor.copy(alpha = 0.55f),
                                    radius = (7.2f * avgScale).coerceIn(4f, 10f),
                                    center = Offset(px, py)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.96f),
                                    radius = (3.6f * avgScale).coerceIn(2f, 5.5f),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }

                    // 6. Central local compute core star
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, ElectricCyan, Color.Transparent),
                            center = Offset(cx, cy),
                            radius = 28f
                        ),
                        radius = 28f,
                        center = Offset(cx, cy)
                    )

                    // 7. Depth-sorted 3D agent orbs (back to front) + reticle + foreground names
                    projected.sortedByDescending { it.z }.forEach { p ->
                        val isSelected = p.agent.id == selectedAgentId
                        val statusTint = monitorStatusColor(p.agent.status)

                        // Outer volumetric aura
                        drawCircle(
                            color = p.color.copy(alpha = if (isSelected) 0.44f else 0.26f),
                            radius = p.radius * (if (isSelected) 2.25f else 1.85f),
                            center = Offset(p.x, p.y)
                        )
                        // Status orbit ring
                        drawCircle(
                            color = statusTint.copy(alpha = 0.85f),
                            radius = p.radius + 3.5f,
                            center = Offset(p.x, p.y),
                            style = Stroke(width = 2.0f)
                        )
                        // Solid glowing sphere body
                        drawCircle(p.color, p.radius, Offset(p.x, p.y))
                        // Specular 3D glass glint
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = p.radius * 0.36f,
                            center = Offset(p.x - p.radius * 0.27f, p.y - p.radius * 0.27f)
                        )

                        // Selected target reticle
                        if (isSelected) {
                            val pulseScale = if (reducedMotion) 1.05f else reticlePulse
                            drawCircle(
                                color = ElectricCyan,
                                radius = (p.radius + 11f) * pulseScale,
                                center = Offset(p.x, p.y),
                                style = Stroke(
                                    width = 2.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                                )
                            )
                        }

                        // Crisp label on foreground or selected orbs
                        if (isSelected || p.z < 35f) {
                            labelPaint.textSize = (22f * p.scale).coerceIn(17f, 28f)
                            labelPaint.alpha = if (isSelected) 255 else (p.scale * 230).toInt().coerceIn(110, 235)
                            drawContext.canvas.nativeCanvas.drawText(
                                p.agent.name,
                                p.x + p.radius + 7f,
                                p.y + 6f,
                                labelPaint
                            )
                        }
                    }
                }

                // Top-Start HUD Badge
                Surface(
                    color = ObsidianCanvas.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, ElectricCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                    Text(
                        text = "3D HOLOGRAPHIC CONSTELLATION • ${agents.size} AGENTS • ${wires.size} WIRES",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }

                // Top-End Reset Camera Button
                Surface(
                    color = ObsidianCanvas.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            userYaw = 0f
                            userPitch = 0.28f
                            selectedAgentId = null
                        },
                        modifier = Modifier.size(34.dp).testTag("constellation_reset_view")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset 3D camera",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Bottom-Start Interaction Hint
                Surface(
                    color = ObsidianCanvas.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                ) {
                    Text(
                        text = "Tap any orb to inspect • Drag to orbit",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Bottom-End Governor Pill
                Surface(
                    color = ObsidianCanvas.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        0.75.dp,
                        if (isHysteresisThrottled) BiolumCoral.copy(alpha = 0.6f) else SolarAmber.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                ) {
                    Text(
                        text = if (isHysteresisThrottled) "THROTTLED • ${governorMode.label}" else "Governor: ${governorMode.label}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHysteresisThrottled) BiolumCoral else SolarAmber
                    )
                }
            }
        }

        // Floating Holographic Agent Telemetry Card on Orb Tap
        AnimatedVisibility(
            visible = selectedAgent != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            selectedAgent?.let { ag ->
                val accent = Color(ag.species.accentHex)
                val statusTint = monitorStatusColor(ag.status)
                SpatialGlassCard(
                    accentColor = accent,
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth().testTag("constellation_selected_agent_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AgentSpiritAvatar(
                            species = ag.species,
                            status = ag.status,
                            size = 54.dp,
                            reducedMotion = reducedMotion,
                            enableSwipeGestures = true
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = ag.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = statusTint.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.75.dp, statusTint.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = ag.status.label,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusTint,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Text(
                                text = "${ag.role} • Local CPU ~${ag.resourceCpuPct}% • ${ag.modelLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ag.currentTaskSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { selectedAgentId = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss telemetry card", modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onTogglePause(ag.id) },
                            modifier = Modifier.weight(1f).testTag("constellation_toggle_pause")
                        ) {
                            val pausedOrSleeping = ag.status == AgentStatus.PAUSED || ag.status == AgentStatus.SLEEPING
                            Icon(
                                imageVector = if (pausedOrSleeping) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (pausedOrSleeping) "Resume" else "Pause", maxLines = 1)
                        }
                        if (ag.status == AgentStatus.SLEEPING) {
                            OutlinedButton(
                                onClick = onWakeWorkspace,
                                modifier = Modifier.weight(1f).testTag("constellation_wake_agent")
                            ) {
                                Icon(Icons.Default.WbSunny, null, tint = SolarAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("8-Step Wake", maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSleepAgent(ag.id, 30) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoAura),
                                modifier = Modifier.weight(1f).testTag("constellation_sleep_agent")
                            ) {
                                Icon(Icons.Default.Bedtime, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sleep 30m", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
