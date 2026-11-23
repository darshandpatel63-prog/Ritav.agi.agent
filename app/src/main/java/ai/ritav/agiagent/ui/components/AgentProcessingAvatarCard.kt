package ai.ritav.agiagent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.AgentAvatarDeckState
import ai.ritav.agiagent.viewmodel.AgentAvatarStatusViewModel
import ai.ritav.agiagent.viewmodel.AgentProcessingStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun processingStatusColor(status: AgentProcessingStatus): Color {
    val glass = LocalRitavGlass.current
    return when (status) {
        AgentProcessingStatus.IDLE -> glass.neonMint
        AgentProcessingStatus.THINKING -> glass.neonIndigo
        AgentProcessingStatus.EXECUTING -> glass.neonCyan
        AgentProcessingStatus.WAITING -> glass.neonAmber
        AgentProcessingStatus.SLEEPING -> glass.neonIndigo
        AgentProcessingStatus.COMPLETED -> glass.neonMint
        AgentProcessingStatus.ERROR -> glass.neonCoral
    }
}

/**
 * Cute Animated Agent Avatar with bespoke live processing overlays for:
 * - Idle: serene breathing neon glow & floating calm sparkle
 * - Thinking: animated rising & orbiting thought bubbles + neural scan arcs
 * - Executing: dual counter-rotating neon energy execution rings + flying micro-sparks
 */
@Composable
fun CuteProcessingAvatar(
    species: AgentSpecies,
    processingStatus: AgentProcessingStatus,
    size: Dp = 76.dp,
    reducedMotion: Boolean = false,
    enableSwipeGestures: Boolean = true,
    onPoke: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val statusTint by animateColorAsState(
        targetValue = processingStatusColor(processingStatus),
        animationSpec = tween(260),
        label = "procTint"
    )
    val infinite = rememberInfiniteTransition(label = "processingAvatarAnim")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "execSpin"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "idleBreathe"
    )
    val thinkPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "thinkPhase"
    )

    val spiritStatus = AgentAvatarStatusViewModel.toSpiritStatus(processingStatus)

    Box(
        modifier = modifier.size(size + 22.dp),
        contentAlignment = Alignment.Center
    ) {
        // Animated Neon Processing Aura & Status Ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseR = minOf(this.size.width, this.size.height) * 0.42f
            val animBreathe = if (reducedMotion) 1f else breathe

            // Soft volumetric neon glow behind avatar
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(statusTint.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = baseR * 1.25f * animBreathe
                ),
                radius = baseR * 1.25f * animBreathe,
                center = Offset(cx, cy)
            )

            when (processingStatus) {
                AgentProcessingStatus.IDLE -> {
                    // Serene breathing ring + gentle floating sparkle
                    drawCircle(
                        color = statusTint.copy(alpha = 0.42f),
                        radius = baseR * 0.96f * animBreathe,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.2f)
                    )
                    if (!reducedMotion) {
                        val sx = cx + cos(thinkPhase * 0.5f) * baseR * 0.92f
                        val sy = cy - baseR * 0.78f + sin(thinkPhase) * 3.5f
                        drawCircle(statusTint.copy(alpha = 0.85f), radius = 3.2f, center = Offset(sx, sy))
                    }
                }

                AgentProcessingStatus.THINKING -> {
                    // Pulsing neural wave ring + 3 animated thought bubbles rising at top-right!
                    drawCircle(
                        color = statusTint.copy(alpha = 0.55f),
                        radius = baseR * 1.02f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.6f)
                    )
                    val bubbleBaseX = cx + baseR * 0.54f
                    val bubbleBaseY = cy - baseR * 0.44f
                    for (i in 0..2) {
                        val wave = if (reducedMotion) 0f else sin(thinkPhase + i * 1.15f) * 4.5f
                        val r = 3.2f + i * 2.2f
                        val bx = bubbleBaseX + i * 7.5f
                        val by = bubbleBaseY - i * 8.5f + wave
                        drawCircle(color = statusTint.copy(alpha = 0.28f), radius = r * 1.7f, center = Offset(bx, by))
                        drawCircle(color = statusTint, radius = r, center = Offset(bx, by))
                        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = r * 0.35f, center = Offset(bx - r * 0.25f, by - r * 0.25f))
                    }
                }

                AgentProcessingStatus.EXECUTING -> {
                    // Dual counter-rotating neon execution energy arcs + orbiting spark
                    val arcSize = Size(baseR * 2.08f, baseR * 2.08f)
                    val topLeft = Offset(cx - baseR * 1.04f, cy - baseR * 1.04f)
                    val startA = if (reducedMotion) 0f else spinDeg
                    drawArc(
                        color = statusTint,
                        startAngle = startA,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color(species.accentHex),
                        startAngle = -startA * 1.35f + 180f,
                        sweepAngle = 95f,
                        useCenter = false,
                        topLeft = Offset(cx - baseR * 0.90f, cy - baseR * 0.90f),
                        size = Size(baseR * 1.80f, baseR * 1.80f),
                        style = Stroke(width = 2.8f, cap = StrokeCap.Round)
                    )
                    if (!reducedMotion) {
                        val rad = (startA * PI / 180.0).toFloat()
                        val sx = cx + cos(rad) * baseR * 1.04f
                        val sy = cy + sin(rad) * baseR * 1.04f
                        drawCircle(Color.White, radius = 4.2f, center = Offset(sx, sy))
                    }
                }

                else -> {
                    drawCircle(
                        color = statusTint.copy(alpha = 0.60f),
                        radius = baseR * 1.0f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 3.0f)
                    )
                }
            }
        }

        AgentSpiritAvatar(
            species = species,
            status = spiritStatus,
            size = size,
            reducedMotion = reducedMotion,
            enableSwipeGestures = enableSwipeGestures,
            contentDesc = "${species.displayName} — ${processingStatus.label}",
            onPoke = onPoke
        )
    }
}

/**
 * Interactive Cute Animated Agent Processing-Status Deck backed by AgentAvatarStatusViewModel.
 * Reflects real-time 'Idle', 'Thinking', and 'Executing' states and lets users test transitions live.
 */
@Composable
fun AgentAvatarStatusDeck(
    deckState: AgentAvatarDeckState,
    reducedMotion: Boolean,
    onSelectAgent: (String) -> Unit,
    onSetStatus: (String, AgentProcessingStatus) -> Unit,
    onTriggerLiveDemo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val featured = deckState.featuredAvatar ?: return
    val statusTint = processingStatusColor(featured.processingStatus)
    val glass = LocalRitavGlass.current

    SpatialGlassCard(
        accentColor = statusTint,
        cornerRadius = 22.dp,
        modifier = modifier.fillMaxWidth().testTag("agent_avatar_status_deck")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = statusTint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Live Agent Processing Avatar",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            LiveStatusBeacon(
                label = featured.processingStatus.label.uppercase(),
                tint = statusTint,
                reducedMotion = reducedMotion
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CuteProcessingAvatar(
                species = featured.species,
                processingStatus = featured.processingStatus,
                size = 70.dp,
                reducedMotion = reducedMotion,
                enableSwipeGestures = true
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = featured.agentName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${featured.role} • ${featured.species.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.neonCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = featured.statusCaption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (featured.processingStatus == AgentProcessingStatus.THINKING ||
            featured.processingStatus == AgentProcessingStatus.EXECUTING ||
            featured.progress > 0f
        ) {
            LinearProgressIndicator(
                progress = { featured.progress.coerceIn(0.08f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = statusTint,
                trackColor = MaterialTheme.colorScheme.surface
            )
        }

        // Quick-Preview Status Chips ('Idle', 'Thinking', 'Executing', 'Sleeping', 'Done')
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                AgentProcessingStatus.IDLE,
                AgentProcessingStatus.THINKING,
                AgentProcessingStatus.EXECUTING,
                AgentProcessingStatus.SLEEPING,
                AgentProcessingStatus.COMPLETED
            ).forEach { status ->
                FilterChip(
                    selected = featured.processingStatus == status,
                    onClick = { onSetStatus(featured.agentId, status) },
                    label = { Text(status.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("avatar_status_chip_${status.name}")
                )
            }
        }

        // Agent Switcher + Run Live Cycle Demo Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                deckState.avatars.forEach { av ->
                    val selected = av.agentId == featured.agentId
                    val avTint = processingStatusColor(av.processingStatus)
                    Surface(
                        onClick = { onSelectAgent(av.agentId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) avTint.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(if (selected) 1.2.dp else 0.75.dp, if (selected) avTint else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "${av.agentName} • ${av.processingStatus.label}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) avTint else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
            Button(
                onClick = { onTriggerLiveDemo(featured.agentId) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("run_avatar_cycle_demo_btn")
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Live Flow")
            }
        }
    }
}
