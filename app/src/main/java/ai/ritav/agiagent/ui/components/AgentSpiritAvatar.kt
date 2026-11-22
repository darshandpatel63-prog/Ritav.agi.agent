package ai.ritav.agiagent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.sensors.DeviceMotionState
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class AvatarAccessory(val label: String) {
    NONE("None"),
    ROYAL_CROWN("Crown"),
    CYBER_VISOR("Cyber Visor"),
    HEADPHONES("Headphones"),
    STAR_HALO("Star Halo"),
    COZY_SCARF("Cozy Scarf"),
    SPARKLE_TRAIL("Sparkle Aura");

    companion object {
        fun fromName(name: String): AvatarAccessory =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

enum class AvatarGestureReaction(val label: String) {
    IDLE("Idle"),
    GIGGLE_POKE("Tap Giggle!"),
    CHEER_JUMP("Swipe Up • Cheer Jump!"),
    SLEEPY_TUCK("Swipe Down • Cozy Nap"),
    SPIN_WAVE("Swipe Side • Playful Spin & Blush!"),
    DIZZY_SHAKE("Shake Detected • Dizzy Giggle!"),
    FOCUS_BURST("Double Tap • Focus Boost!")
}

val LocalFavoriteAvatarAccessory = androidx.compose.runtime.compositionLocalOf { AvatarAccessory.NONE }

/**
 * Next-Gen v2 "Ritavino" Cute Animated Expressive Agent Spirit Avatar.
 * Features:
 * - 10 bespoke animated species + 10 live status expressions
 * - Real Accelerometer & Gyroscope 3D tilt parallax, shifting specular gleam & gravity-tracking kawaii eyes
 * - Shake-to-react dizzy spin & giggle across all visible avatars
 * - Optional multi-directional touch swipe gestures (Up=Cheer Jump, Down=Sleepy Tuck, Side=Spin & Blush, Double-Tap=Focus)
 * - 7 customizable accessories (Crown, Cyber Visor, Headphones, Star Halo, Cozy Scarf, Sparkle Aura)
 */
@Composable
fun AgentSpiritAvatar(
    species: AgentSpecies,
    status: AgentStatus,
    size: Dp = 56.dp,
    reducedMotion: Boolean = false,
    interactive: Boolean = true,
    enableSwipeGestures: Boolean = false,
    accessory: AvatarAccessory = LocalFavoriteAvatarAccessory.current,
    motionOverride: DeviceMotionState? = null,
    contentDesc: String = "${species.displayName} (${status.label})",
    onPoke: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onGestureReaction: ((AvatarGestureReaction) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionOverride ?: LocalDeviceMotionState.current

    var reaction by remember { mutableStateOf(AvatarGestureReaction.IDLE) }
    var reactionTick by remember { mutableIntStateOf(0) }
    var seenShakeId by remember { mutableLongStateOf(motion.lastShakeEventId) }
    var spinAccum by remember { mutableFloatStateOf(0f) }

    // React automatically to real hardware Shake events
    LaunchedEffect(motion.lastShakeEventId) {
        if (motion.lastShakeEventId > seenShakeId && !reducedMotion) {
            seenShakeId = motion.lastShakeEventId
            reaction = AvatarGestureReaction.DIZZY_SHAKE
            reactionTick++
            onGestureReaction?.invoke(AvatarGestureReaction.DIZZY_SHAKE)
        }
    }

    // Auto-reset timed gesture reactions cleanly
    LaunchedEffect(reactionTick) {
        if (reactionTick > 0 && reaction != AvatarGestureReaction.IDLE) {
            val holdMs = when (reaction) {
                AvatarGestureReaction.SLEEPY_TUCK -> 2000L
                AvatarGestureReaction.DIZZY_SHAKE -> 1450L
                AvatarGestureReaction.CHEER_JUMP -> 1150L
                AvatarGestureReaction.SPIN_WAVE -> 1150L
                else -> 820L
            }
            delay(holdMs)
            reaction = AvatarGestureReaction.IDLE
        }
    }

    val scaleXAnim by animateFloatAsState(
        targetValue = when (reaction) {
            AvatarGestureReaction.GIGGLE_POKE, AvatarGestureReaction.FOCUS_BURST -> 1.18f
            AvatarGestureReaction.CHEER_JUMP -> 0.90f
            AvatarGestureReaction.SLEEPY_TUCK -> 1.08f
            AvatarGestureReaction.DIZZY_SHAKE -> 1.12f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.36f, stiffness = 420f),
        label = "avatarScaleX"
    )
    val scaleYAnim by animateFloatAsState(
        targetValue = when (reaction) {
            AvatarGestureReaction.GIGGLE_POKE -> 0.90f
            AvatarGestureReaction.CHEER_JUMP -> 1.22f
            AvatarGestureReaction.SLEEPY_TUCK -> 0.86f
            AvatarGestureReaction.FOCUS_BURST -> 1.18f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.36f, stiffness = 420f),
        label = "avatarScaleY"
    )
    val jumpOffsetY by animateFloatAsState(
        targetValue = when (reaction) {
            AvatarGestureReaction.CHEER_JUMP -> -18f
            AvatarGestureReaction.SLEEPY_TUCK -> 7f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.40f, stiffness = 360f),
        label = "avatarJumpY"
    )
    val spinDegrees by animateFloatAsState(
        targetValue = spinAccum,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
        label = "avatarSpin"
    )

    val infinite = rememberInfiniteTransition(label = "spiritMotion")
    val bobPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    AgentStatus.WORKING -> 1250
                    AgentStatus.SLEEPING, AgentStatus.PAUSED -> 3400
                    else -> 2200
                },
                easing = LinearEasing
            )
        ),
        label = "bobPhase"
    )
    val blinkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blinkCycle"
    )
    val pulseGlow by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseGlow"
    )

    val phase = if (reducedMotion) 0f else bobPhase
    val bobY = if (reducedMotion) 0f else sin(phase) * (if (status == AgentStatus.WORKING) 3.6f else 2.2f)
    val isBlinking = !reducedMotion && blinkCycle > 0.93f && status != AgentStatus.SLEEPING && reaction != AvatarGestureReaction.SLEEPY_TUCK
    val accent = Color(species.accentHex)

    // Smooth hardware tilt inputs (disabled gracefully when Reduced Motion is ON)
    val tiltX = if (reducedMotion) 0f else motion.tiltX.coerceIn(-1f, 1f)
    val tiltY = if (reducedMotion) 0f else motion.tiltY.coerceIn(-1f, 1f)

    val tapMod = if (interactive) {
        Modifier.pointerInput(species, status) {
            detectTapGestures(
                onTap = {
                    reaction = AvatarGestureReaction.GIGGLE_POKE
                    reactionTick++
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPoke?.invoke()
                    onGestureReaction?.invoke(AvatarGestureReaction.GIGGLE_POKE)
                },
                onDoubleTap = {
                    reaction = AvatarGestureReaction.FOCUS_BURST
                    reactionTick++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDoubleTap?.invoke()
                    onGestureReaction?.invoke(AvatarGestureReaction.FOCUS_BURST)
                }
            )
        }
    } else Modifier

    val swipeMod = if (interactive && enableSwipeGestures) {
        Modifier.pointerInput(species) {
            var totalDx = 0f
            var totalDy = 0f
            detectDragGestures(
                onDragStart = {
                    totalDx = 0f
                    totalDy = 0f
                },
                onDragEnd = {
                    val threshold = 24f
                    if (abs(totalDy) > abs(totalDx) && abs(totalDy) > threshold) {
                        if (totalDy < 0f) {
                            reaction = AvatarGestureReaction.CHEER_JUMP
                            reactionTick++
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onGestureReaction?.invoke(AvatarGestureReaction.CHEER_JUMP)
                        } else {
                            reaction = AvatarGestureReaction.SLEEPY_TUCK
                            reactionTick++
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onGestureReaction?.invoke(AvatarGestureReaction.SLEEPY_TUCK)
                        }
                    } else if (abs(totalDx) > threshold) {
                        spinAccum += if (totalDx > 0f) 360f else -360f
                        reaction = AvatarGestureReaction.SPIN_WAVE
                        reactionTick++
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGestureReaction?.invoke(AvatarGestureReaction.SPIN_WAVE)
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    totalDx += dragAmount.x
                    totalDy += dragAmount.y
                }
            )
        }
    } else Modifier

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDesc }
            .graphicsLayer {
                scaleX = scaleXAnim
                scaleY = scaleYAnim
                translationY = bobY + jumpOffsetY
                cameraDistance = 12f * density
                rotationY = (tiltX * 18f) + spinDegrees
                rotationX = -tiltY * 14f
                rotationZ = when (reaction) {
                    AvatarGestureReaction.GIGGLE_POKE -> sin(phase * 4f) * 9f
                    AvatarGestureReaction.DIZZY_SHAKE -> sin(phase * 7f) * 16f
                    AvatarGestureReaction.CHEER_JUMP -> sin(phase * 3f) * 6f
                    else -> (tiltX * 7f) + if (status == AgentStatus.WAITING_PERMISSION) 6f else 0f
                }
            }
            .then(tapMod)
            .then(swipeMod)
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.55f
        val bodyR = w * 0.33f

        // 1. Ambient luminous aura (shifts subtly with tilt parallax)
        val auraCenter = Offset(cx + tiltX * w * 0.04f, cy + tiltY * h * 0.04f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.38f * pulseGlow), Color.Transparent),
                center = auraCenter,
                radius = w * 0.50f
            ),
            radius = w * 0.50f,
            center = auraCenter
        )

        // 2. Working orbital ring or Sparkle Aura accessory
        if (status == AgentStatus.WORKING || accessory == AvatarAccessory.SPARKLE_TRAIL) {
            drawOval(
                color = accent.copy(alpha = 0.65f),
                topLeft = Offset(w * 0.08f, cy - bodyR * 0.32f),
                size = Size(w * 0.84f, bodyR * 0.64f),
                style = Stroke(width = w * 0.032f)
            )
            val orbX = cx + cos(phase * 2f) * (w * 0.42f)
            val orbY = cy + sin(phase * 2f) * (bodyR * 0.32f)
            drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(orbX, orbY))
            if (accessory == AvatarAccessory.SPARKLE_TRAIL) {
                val orb2X = cx + cos(phase * 2f + PI.toFloat()) * (w * 0.40f)
                val orb2Y = cy + sin(phase * 2f + PI.toFloat()) * (bodyR * 0.30f)
                drawCircle(color = Color(0xFFFFD166), radius = w * 0.042f, center = Offset(orb2X, orb2Y))
            }
        }

        // 3. Species-specific ears / halo / tentacles
        drawSpeciesFeatures(species, cx, cy, bodyR, w, accent, phase)

        // 4. Cute squishy translucent-gradient body with gyro-shifting specular light
        val lightCenter = Offset(
            x = cx - bodyR * 0.25f + tiltX * bodyR * 0.28f,
            y = cy - bodyR * 0.28f + tiltY * bodyR * 0.24f
        )
        val bodyBrush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                accent.copy(alpha = 0.88f),
                accent.copy(alpha = 0.56f)
            ),
            center = lightCenter,
            radius = bodyR * 1.48f
        )
        drawRoundRect(
            brush = bodyBrush,
            topLeft = Offset(cx - bodyR, cy - bodyR * 0.92f),
            size = Size(bodyR * 2f, bodyR * 1.84f),
            cornerRadius = CornerRadius(bodyR * 0.88f, bodyR * 0.88f)
        )
        // Specular gloss highlight responds to hardware tilt
        drawOval(
            color = Color.White.copy(alpha = 0.46f),
            topLeft = Offset(
                x = cx - bodyR * 0.56f + tiltX * bodyR * 0.16f,
                y = cy - bodyR * 0.72f + tiltY * bodyR * 0.12f
            ),
            size = Size(bodyR * 0.52f, bodyR * 0.26f)
        )

        // 5. Cute rosy cheeks (extra warm blush during spin-wave or giggle)
        val cheekAlpha = if (reaction == AvatarGestureReaction.SPIN_WAVE || reaction == AvatarGestureReaction.GIGGLE_POKE) 0.78f else 0.50f
        val cheekColor = Color(0xFFFF7AA8).copy(alpha = cheekAlpha)
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx - bodyR * 0.74f, cy + bodyR * 0.08f),
            size = Size(bodyR * 0.34f, bodyR * 0.20f)
        )
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx + bodyR * 0.40f, cy + bodyR * 0.08f),
            size = Size(bodyR * 0.34f, bodyR * 0.20f)
        )

        // 6. Live Facial Expressions with Gravity-Tracking Pupils!
        drawFacialExpression(
            status = status,
            reaction = reaction,
            isBlinking = isBlinking,
            cx = cx,
            cy = cy,
            bodyR = bodyR,
            phase = phase,
            tiltX = tiltX,
            tiltY = tiltY
        )

        // 7. Customizable Accessories
        drawAccessoryOverlay(accessory, cx, cy, bodyR, w, phase)

        // 8. Mood & Gesture Particles (Starburst, Blush Hearts, Dizzy Swirls, Zzz)
        drawMoodOverlay(status, reaction, cx, cy, bodyR, w, phase)
    }
}

private fun DrawScope.drawAccessoryOverlay(
    accessory: AvatarAccessory,
    cx: Float,
    cy: Float,
    r: Float,
    w: Float,
    phase: Float
) {
    when (accessory) {
        AvatarAccessory.NONE, AvatarAccessory.SPARKLE_TRAIL -> Unit
        AvatarAccessory.ROYAL_CROWN -> {
            val crownTop = cy - r * 1.48f
            val crownBase = cy - r * 0.90f
            val path = Path().apply {
                moveTo(cx - r * 0.54f, crownBase)
                lineTo(cx - r * 0.62f, crownTop + r * 0.14f)
                lineTo(cx - r * 0.24f, crownBase - r * 0.26f)
                lineTo(cx, crownTop)
                lineTo(cx + r * 0.24f, crownBase - r * 0.26f)
                lineTo(cx + r * 0.62f, crownTop + r * 0.14f)
                lineTo(cx + r * 0.54f, crownBase)
                close()
            }
            drawPath(path, Color(0xFFFFD166))
            drawCircle(Color(0xFF00E5CC), r * 0.10f, Offset(cx, crownTop + r * 0.26f))
        }
        AvatarAccessory.CYBER_VISOR -> {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xCC00E5CC), Color(0xCC38BDF8), Color(0xCCA78BFA))),
                topLeft = Offset(cx - r * 0.78f, cy - r * 0.28f),
                size = Size(r * 1.56f, r * 0.42f),
                cornerRadius = CornerRadius(r * 0.20f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(cx - r * 0.78f, cy - r * 0.28f),
                size = Size(r * 1.56f, r * 0.42f),
                cornerRadius = CornerRadius(r * 0.20f),
                style = Stroke(width = w * 0.024f)
            )
        }
        AvatarAccessory.HEADPHONES -> {
            drawArc(
                color = Color(0xFFE2E8F0),
                startAngle = 190f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(cx - r * 1.12f, cy - r * 1.24f),
                size = Size(r * 2.24f, r * 2.0f),
                style = Stroke(width = w * 0.052f, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = Color(0xFF00E5CC),
                topLeft = Offset(cx - r * 1.20f, cy - r * 0.28f),
                size = Size(r * 0.30f, r * 0.62f),
                cornerRadius = CornerRadius(r * 0.14f)
            )
            drawRoundRect(
                color = Color(0xFF00E5CC),
                topLeft = Offset(cx + r * 0.90f, cy - r * 0.28f),
                size = Size(r * 0.30f, r * 0.62f),
                cornerRadius = CornerRadius(r * 0.14f)
            )
        }
        AvatarAccessory.STAR_HALO -> {
            val lift = sin(phase * 1.5f) * 2.5f
            drawOval(
                color = Color(0xFFFFE066),
                topLeft = Offset(cx - r * 0.74f, cy - r * 1.50f + lift),
                size = Size(r * 1.48f, r * 0.34f),
                style = Stroke(width = w * 0.044f)
            )
            drawCircle(Color.White, r * 0.12f, Offset(cx + r * 0.74f, cy - r * 1.33f + lift))
        }
        AvatarAccessory.COZY_SCARF -> {
            drawRoundRect(
                color = Color(0xFFFF5C8A),
                topLeft = Offset(cx - r * 0.88f, cy + r * 0.56f),
                size = Size(r * 1.76f, r * 0.34f),
                cornerRadius = CornerRadius(r * 0.18f)
            )
            drawRoundRect(
                color = Color(0xFFFF85A8),
                topLeft = Offset(cx + r * 0.24f, cy + r * 0.76f),
                size = Size(r * 0.34f, r * 0.54f),
                cornerRadius = CornerRadius(r * 0.12f)
            )
        }
    }
}

private fun DrawScope.drawSpeciesFeatures(
    species: AgentSpecies,
    cx: Float,
    cy: Float,
    r: Float,
    w: Float,
    accent: Color,
    phase: Float
) {
    when (species) {
        AgentSpecies.AURELIA_ORB -> {
            drawOval(
                color = Color(0xFFFFD166),
                topLeft = Offset(cx - r * 0.65f, cy - r * 1.48f + sin(phase) * 2f),
                size = Size(r * 1.3f, r * 0.34f),
                style = Stroke(width = w * 0.045f)
            )
        }
        AgentSpecies.PIXEL_SPROUT -> {
            val sway = sin(phase) * 3f
            drawLine(accent, Offset(cx - r * 0.35f, cy - r * 0.85f), Offset(cx - r * 0.58f + sway, cy - r * 1.38f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
            drawLine(accent, Offset(cx + r * 0.35f, cy - r * 0.85f), Offset(cx + r * 0.58f + sway, cy - r * 1.38f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
            drawCircle(Color(0xFF96FFF2), r * 0.16f, Offset(cx - r * 0.58f + sway, cy - r * 1.42f))
            drawCircle(Color(0xFF96FFF2), r * 0.16f, Offset(cx + r * 0.58f + sway, cy - r * 1.42f))
        }
        AgentSpecies.PRISM_FOX -> {
            val leftEar = Path().apply {
                moveTo(cx - r * 0.88f, cy - r * 0.45f)
                lineTo(cx - r * 0.65f, cy - r * 1.42f)
                lineTo(cx - r * 0.16f, cy - r * 0.82f)
                close()
            }
            val rightEar = Path().apply {
                moveTo(cx + r * 0.88f, cy - r * 0.45f)
                lineTo(cx + r * 0.65f, cy - r * 1.42f)
                lineTo(cx + r * 0.16f, cy - r * 0.82f)
                close()
            }
            drawPath(leftEar, accent)
            drawPath(rightEar, accent)
        }
        AgentSpecies.AEGIS_CUB -> {
            drawCircle(accent, r * 0.36f, Offset(cx - r * 0.72f, cy - r * 0.84f))
            drawCircle(accent, r * 0.36f, Offset(cx + r * 0.72f, cy - r * 0.84f))
            drawCircle(Color.White.copy(alpha = 0.6f), r * 0.16f, Offset(cx - r * 0.72f, cy - r * 0.84f))
            drawCircle(Color.White.copy(alpha = 0.6f), r * 0.16f, Offset(cx + r * 0.72f, cy - r * 0.84f))
        }
        AgentSpecies.LUMA_OWL -> {
            val leftTuft = Path().apply {
                moveTo(cx - r * 0.65f, cy - r * 0.72f)
                lineTo(cx - r * 1.02f, cy - r * 1.24f)
                lineTo(cx - r * 0.30f, cy - r * 0.90f)
                close()
            }
            val rightTuft = Path().apply {
                moveTo(cx + r * 0.65f, cy - r * 0.72f)
                lineTo(cx + r * 1.02f, cy - r * 1.24f)
                lineTo(cx + r * 0.30f, cy - r * 0.90f)
                close()
            }
            drawPath(leftTuft, accent)
            drawPath(rightTuft, accent)
        }
        AgentSpecies.ECHO_JELLY -> {
            for (i in -1..1) {
                val tx = cx + i * r * 0.45f
                val wave = sin(phase + i) * r * 0.18f
                drawLine(
                    color = accent.copy(alpha = 0.85f),
                    start = Offset(tx, cy + r * 0.78f),
                    end = Offset(tx + wave, cy + r * 1.28f),
                    strokeWidth = w * 0.055f,
                    cap = StrokeCap.Round
                )
            }
        }
        AgentSpecies.BOT_PUFF -> {
            drawLine(accent, Offset(cx, cy - r * 0.88f), Offset(cx, cy - r * 1.36f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFFFF59D), r * 0.22f, Offset(cx, cy - r * 1.44f))
        }
        AgentSpecies.TURBO_CAT -> {
            val lEar = Path().apply {
                moveTo(cx - r * 0.82f, cy - r * 0.50f)
                lineTo(cx - r * 0.88f, cy - r * 1.32f)
                lineTo(cx - r * 0.22f, cy - r * 0.84f)
                close()
            }
            val rEar = Path().apply {
                moveTo(cx + r * 0.82f, cy - r * 0.50f)
                lineTo(cx + r * 0.88f, cy - r * 1.32f)
                lineTo(cx + r * 0.22f, cy - r * 0.84f)
                close()
            }
            drawPath(lEar, accent)
            drawPath(rEar, accent)
        }
        AgentSpecies.ARCADE_SPRITE -> {
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - r * 0.72f, cy - r * 1.32f),
                size = Size(r * 0.34f, r * 0.50f),
                cornerRadius = CornerRadius(r * 0.14f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx + r * 0.38f, cy - r * 1.32f),
                size = Size(r * 0.34f, r * 0.50f),
                cornerRadius = CornerRadius(r * 0.14f)
            )
        }
        AgentSpecies.NOVA_SEED -> {
            drawOval(
                color = Color(0xFF6EE7B7),
                topLeft = Offset(cx - r * 0.22f, cy - r * 1.44f),
                size = Size(r * 0.44f, r * 0.62f)
            )
            drawOval(
                color = accent,
                topLeft = Offset(cx - r * 0.68f, cy - r * 1.24f),
                size = Size(r * 0.46f, r * 0.34f)
            )
            drawOval(
                color = accent,
                topLeft = Offset(cx + r * 0.22f, cy - r * 1.24f),
                size = Size(r * 0.46f, r * 0.34f)
            )
        }
    }
}

private fun DrawScope.drawFacialExpression(
    status: AgentStatus,
    reaction: AvatarGestureReaction,
    isBlinking: Boolean,
    cx: Float,
    cy: Float,
    bodyR: Float,
    phase: Float,
    tiltX: Float,
    tiltY: Float
) {
    val ink = Color(0xFF0A1426)
    val eyeOffsetX = bodyR * 0.36f
    val eyeY = cy - bodyR * 0.06f
    val eyeR = bodyR * 0.18f
    val stroke = Stroke(width = bodyR * 0.12f, cap = StrokeCap.Round)

    val happyReaction = reaction == AvatarGestureReaction.GIGGLE_POKE ||
        reaction == AvatarGestureReaction.CHEER_JUMP ||
        reaction == AvatarGestureReaction.SPIN_WAVE ||
        reaction == AvatarGestureReaction.FOCUS_BURST

    when {
        reaction == AvatarGestureReaction.DIZZY_SHAKE -> {
            // Adorable spinning spiral / dizzy O_o eyes with giggle grin!
            val wobble = sin(phase * 6f) * eyeR * 0.25f
            drawCircle(ink, eyeR * 0.95f, Offset(cx - eyeOffsetX, eyeY), style = Stroke(width = bodyR * 0.10f))
            drawCircle(ink, eyeR * 0.38f, Offset(cx - eyeOffsetX + wobble, eyeY))
            drawCircle(ink, eyeR * 0.95f, Offset(cx + eyeOffsetX, eyeY), style = Stroke(width = bodyR * 0.10f))
            drawCircle(ink, eyeR * 0.38f, Offset(cx + eyeOffsetX - wobble, eyeY))
            val grin = Path().apply {
                moveTo(cx - bodyR * 0.22f, cy + bodyR * 0.24f)
                quadraticTo(cx, cy + bodyR * 0.50f, cx + bodyR * 0.22f, cy + bodyR * 0.24f)
            }
            drawPath(grin, ink, style = stroke)
        }

        happyReaction || status == AgentStatus.COMPLETED -> {
            // Joyful ^ ^ smiling eyes
            val leftArc = Path().apply {
                moveTo(cx - eyeOffsetX - eyeR, eyeY + eyeR * 0.3f)
                quadraticTo(cx - eyeOffsetX, eyeY - eyeR * 1.1f, cx - eyeOffsetX + eyeR, eyeY + eyeR * 0.3f)
            }
            val rightArc = Path().apply {
                moveTo(cx + eyeOffsetX - eyeR, eyeY + eyeR * 0.3f)
                quadraticTo(cx + eyeOffsetX, eyeY - eyeR * 1.1f, cx + eyeOffsetX + eyeR, eyeY + eyeR * 0.3f)
            }
            drawPath(leftArc, ink, style = stroke)
            drawPath(rightArc, ink, style = stroke)
            val smile = Path().apply {
                moveTo(cx - bodyR * 0.24f, cy + bodyR * 0.22f)
                quadraticTo(cx, cy + bodyR * 0.56f, cx + bodyR * 0.24f, cy + bodyR * 0.22f)
            }
            drawPath(smile, ink, style = stroke)
        }

        reaction == AvatarGestureReaction.SLEEPY_TUCK || status == AgentStatus.SLEEPING || status == AgentStatus.PAUSED -> {
            // Cozy closed U U sleepy eyes
            val leftSleep = Path().apply {
                moveTo(cx - eyeOffsetX - eyeR, eyeY)
                quadraticTo(cx - eyeOffsetX, eyeY + eyeR * 0.9f, cx - eyeOffsetX + eyeR, eyeY)
            }
            val rightSleep = Path().apply {
                moveTo(cx + eyeOffsetX - eyeR, eyeY)
                quadraticTo(cx + eyeOffsetX, eyeY + eyeR * 0.9f, cx + eyeOffsetX + eyeR, eyeY)
            }
            drawPath(leftSleep, ink, style = stroke)
            drawPath(rightSleep, ink, style = stroke)
            drawCircle(ink, bodyR * 0.08f, Offset(cx, cy + bodyR * 0.30f))
        }

        status == AgentStatus.ERROR || status == AgentStatus.RECOVERING -> {
            val d = eyeR * 0.72f
            drawLine(ink, Offset(cx - eyeOffsetX - d, eyeY - d), Offset(cx - eyeOffsetX + d, eyeY + d), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            drawLine(ink, Offset(cx - eyeOffsetX + d, eyeY - d), Offset(cx - eyeOffsetX - d, eyeY + d), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            drawLine(ink, Offset(cx + eyeOffsetX - d, eyeY - d), Offset(cx + eyeOffsetX + d, eyeY + d), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            drawLine(ink, Offset(cx + eyeOffsetX + d, eyeY - d), Offset(cx + eyeOffsetX - d, eyeY + d), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            val mouth = Path().apply {
                moveTo(cx - bodyR * 0.20f, cy + bodyR * 0.34f)
                quadraticTo(cx, cy + bodyR * 0.18f, cx + bodyR * 0.20f, cy + bodyR * 0.34f)
            }
            drawPath(mouth, ink, style = stroke)
        }

        isBlinking -> {
            drawLine(ink, Offset(cx - eyeOffsetX - eyeR, eyeY), Offset(cx - eyeOffsetX + eyeR, eyeY), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            drawLine(ink, Offset(cx + eyeOffsetX - eyeR, eyeY), Offset(cx + eyeOffsetX + eyeR, eyeY), strokeWidth = bodyR * 0.11f, cap = StrokeCap.Round)
            val smile = Path().apply {
                moveTo(cx - bodyR * 0.18f, cy + bodyR * 0.25f)
                quadraticTo(cx, cy + bodyR * 0.42f, cx + bodyR * 0.18f, cy + bodyR * 0.25f)
            }
            drawPath(smile, ink, style = stroke)
        }

        else -> {
            // Big sparkling kawaii eyes with REAL gravity/gyro-tracking pupils!
            val glanceX = (tiltX * eyeR * 0.58f) + if (status == AgentStatus.WAITING_DEPENDENCY) cos(phase) * eyeR * 0.25f else 0f
            val glanceY = tiltY * eyeR * 0.45f
            drawCircle(ink, eyeR, Offset(cx - eyeOffsetX + glanceX, eyeY + glanceY))
            drawCircle(ink, eyeR, Offset(cx + eyeOffsetX + glanceX, eyeY + glanceY))
            // Eye sparkles
            drawCircle(Color.White, eyeR * 0.42f, Offset(cx - eyeOffsetX - eyeR * 0.26f + glanceX, eyeY - eyeR * 0.28f + glanceY))
            drawCircle(Color.White, eyeR * 0.42f, Offset(cx + eyeOffsetX - eyeR * 0.26f + glanceX, eyeY - eyeR * 0.28f + glanceY))
            drawCircle(Color.White.copy(alpha = 0.72f), eyeR * 0.18f, Offset(cx - eyeOffsetX + eyeR * 0.30f + glanceX, eyeY + eyeR * 0.26f + glanceY))
            drawCircle(Color.White.copy(alpha = 0.72f), eyeR * 0.18f, Offset(cx + eyeOffsetX + eyeR * 0.30f + glanceX, eyeY + eyeR * 0.26f + glanceY))

            if (status == AgentStatus.WAITING_PERMISSION) {
                drawCircle(ink, bodyR * 0.11f, Offset(cx, cy + bodyR * 0.30f), style = Stroke(width = bodyR * 0.09f))
            } else {
                val smile = Path().apply {
                    moveTo(cx - bodyR * 0.20f, cy + bodyR * 0.24f)
                    quadraticTo(cx, cy + bodyR * 0.46f, cx + bodyR * 0.20f, cy + bodyR * 0.24f)
                }
                drawPath(smile, ink, style = stroke)
            }
        }
    }
}

private fun DrawScope.drawMoodOverlay(
    status: AgentStatus,
    reaction: AvatarGestureReaction,
    cx: Float,
    cy: Float,
    bodyR: Float,
    w: Float,
    phase: Float
) {
    when {
        reaction == AvatarGestureReaction.CHEER_JUMP || reaction == AvatarGestureReaction.FOCUS_BURST -> {
            // Starburst confetti explosion!
            val colors = listOf(Color(0xFFFFE066), Color(0xFF00E5CC), Color(0xFFFF6EC7), Color(0xFF2CEAA3))
            for (i in 0 until 6) {
                val angle = (i * (2 * PI / 6)).toFloat() + phase * 0.6f
                val dist = bodyR * 1.24f
                drawCircle(
                    color = colors[i % colors.size],
                    radius = w * 0.044f,
                    center = Offset(cx + cos(angle) * dist, cy + sin(angle) * dist)
                )
            }
        }
        reaction == AvatarGestureReaction.SPIN_WAVE -> {
            // Floating kawaii blush hearts
            val hColor = Color(0xFFFF6EC7)
            val lift = (sin(phase * 2f) + 1f) * 3f
            drawCircle(hColor, w * 0.045f, Offset(cx + bodyR * 0.92f, cy - bodyR * 0.72f - lift))
            drawCircle(hColor.copy(alpha = 0.75f), w * 0.036f, Offset(cx - bodyR * 0.92f, cy - bodyR * 0.92f - lift))
        }
        reaction == AvatarGestureReaction.DIZZY_SHAKE -> {
            // Orbiting dizzy stars around head
            for (i in 0..2) {
                val a = phase * 3.5f + i * 2.09f
                drawCircle(
                    color = Color(0xFFFFD166),
                    radius = w * 0.042f,
                    center = Offset(cx + cos(a) * bodyR * 0.85f, cy - bodyR * 1.25f + sin(a) * bodyR * 0.22f)
                )
            }
        }
        reaction == AvatarGestureReaction.GIGGLE_POKE || status == AgentStatus.COMPLETED -> {
            val sparkColor = Color(0xFFFFE066)
            val s1 = Offset(cx + bodyR * 0.95f, cy - bodyR * 0.95f - sin(phase) * 3f)
            val s2 = Offset(cx - bodyR * 0.98f, cy - bodyR * 0.65f + cos(phase) * 3f)
            drawCircle(sparkColor, w * 0.048f, s1)
            drawCircle(Color(0xFF00E5CC), w * 0.038f, s2)
        }
        status == AgentStatus.WAITING_PERMISSION -> {
            drawCircle(Color(0xFFFFB547), w * 0.11f, Offset(cx + bodyR * 0.85f, cy - bodyR * 0.85f))
            drawCircle(Color(0xFF1F1200), w * 0.038f, Offset(cx + bodyR * 0.85f, cy - bodyR * 0.85f))
        }
        reaction == AvatarGestureReaction.SLEEPY_TUCK || status == AgentStatus.SLEEPING -> {
            val lift = (sin(phase) + 1f) * 3f
            drawCircle(Color(0xFF93C5FD).copy(alpha = 0.85f), w * 0.045f, Offset(cx + bodyR * 0.82f, cy - bodyR * 0.88f - lift))
            drawCircle(Color(0xFF93C5FD).copy(alpha = 0.55f), w * 0.032f, Offset(cx + bodyR * 1.05f, cy - bodyR * 1.15f - lift))
        }
        else -> Unit
    }
}
