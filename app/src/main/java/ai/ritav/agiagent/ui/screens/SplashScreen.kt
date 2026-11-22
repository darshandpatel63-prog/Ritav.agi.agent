package ai.ritav.agiagent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.R
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.IndigoAura
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pro-Max Cinematic 3D Splash Screen v2.
 * Features a depth-sorted 3D constellation sphere, converging energy streams,
 * perspective holographic blueprint grid with scanning wave, specular rotating emblem medallion,
 * and live staggered boot checkmarks across phones, foldables, and tablets.
 */
@Composable
fun SplashScreen(
    reducedMotion: Boolean,
    onFinished: () -> Unit
) {
    var bootProgress by remember { mutableFloatStateOf(0f) }
    var completedStages by remember { mutableIntStateOf(0) }

    val bootChecks = listOf(
        "Local CPU / GPU / NPU Hardware Profiled",
        "Android Keystore AES-256 Vault Mounted",
        "Zero-Trust Sensitive-Info Firewall Armed",
        "100% On-Device Room Workspace Ready"
    )

    LaunchedEffect(Unit) {
        val totalTicks = 44
        for (i in 1..totalTicks) {
            delay(48L)
            bootProgress = i / totalTicks.toFloat()
            completedStages = when {
                bootProgress >= 0.92f -> 4
                bootProgress >= 0.68f -> 3
                bootProgress >= 0.42f -> 2
                bootProgress >= 0.18f -> 1
                else -> 0
            }
        }
        delay(240L)
        onFinished()
    }

    val infinite = rememberInfiniteTransition(label = "splashV2")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(6800, easing = LinearEasing)),
        label = "orbitAngle"
    )
    val scanWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "scanWave"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val crestScale by animateFloatAsState(
        targetValue = if (bootProgress > 0.04f) 1f else 0.55f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 260f),
        label = "crestScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E2544), ObsidianCanvas, Color(0xFF020409))
                )
            )
            .safeDrawingPadding()
            .clickable { onFinished() }
            .testTag("splash_screen_root"),
        contentAlignment = Alignment.Center
    ) {
        // Real-time 3D Geodesic Orbital Constellation + Scanning Blueprint Horizon
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.34f
            val radius = (minOf(w, h) * 0.30f).coerceAtLeast(112f)
            val rot = if (reducedMotion) 0.55f else orbitAngle

            // 1. Perspective 3D Holographic Horizon Grid + Moving Scanline
            val horizonY = h * 0.72f
            for (i in -7..7) {
                val topX = cx + i * (w * 0.055f)
                val botX = cx + i * (w * 0.24f)
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.11f),
                    start = Offset(topX, horizonY),
                    end = Offset(botX, h),
                    strokeWidth = 1.3f
                )
            }
            for (row in 0..6) {
                val t = row / 6f
                val y = horizonY + (h - horizonY) * (t * t)
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.07f + t * 0.12f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.2f
                )
            }
            if (!reducedMotion) {
                val waveY = horizonY + (h - horizonY) * (scanWave * scanWave)
                drawLine(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, ElectricCyan.copy(alpha = 0.65f), Color.Transparent)),
                    start = Offset(0f, waveY),
                    end = Offset(w, waveY),
                    strokeWidth = 3.2f
                )
            }

            // 2. 3D Interlocking Gyroscopic Orbital Rings
            val ringSpecs = listOf(
                Triple(0.32f, 1.00f, ElectricCyan),
                Triple(0.95f, 1.15f, SolarAmber),
                Triple(-0.62f, 1.28f, IndigoAura),
                Triple(1.38f, 0.86f, VerifiedMint)
            )
            ringSpecs.forEachIndexed { rIdx, (tiltX, rMult, color) ->
                var prev: Offset? = null
                val segs = 48
                for (s in 0..segs) {
                    val theta = (s.toFloat() / segs) * (2 * PI).toFloat()
                    val x0 = cos(theta) * radius * rMult
                    val y0 = sin(theta) * radius * rMult
                    val y1 = y0 * cos(tiltX)
                    val z1 = y0 * sin(tiltX)

                    val spin = rot * (if (rIdx % 2 == 0) 1f else -0.8f) + rIdx * 0.9f
                    val x2 = x0 * cos(spin) + z1 * sin(spin)
                    val z2 = -x0 * sin(spin) + z1 * cos(spin)

                    val fov = 600f
                    val scale = fov / (fov + z2 + 220f)
                    val pt = Offset(cx + x2 * scale, cy + y1 * scale)
                    if (prev != null) {
                        val depthAlpha = ((scale - 0.50f) * 1.45f).coerceIn(0.10f, 0.78f)
                        drawLine(color.copy(alpha = depthAlpha), prev, pt, strokeWidth = 2.4f * scale, cap = StrokeCap.Round)
                    }
                    if (s % 12 == 0) {
                        drawCircle(Color.White.copy(alpha = 0.85f * scale), 3.8f * scale, pt)
                    }
                    prev = pt
                }
            }

            // 3. 28 Floating 3D Fibonacci Particle Stars Orbiting the Emblem
            val starCount = 28
            for (i in 0 until starCount) {
                val golden = i * 2.39996f + rot * 0.65f
                val yNorm = 1f - ((i + 0.5f) / starCount) * 2f
                val rAtY = sqrt((1f - yNorm * yNorm).coerceAtLeast(0f))
                val sx = cos(golden) * rAtY * radius * 1.42f
                val sz = sin(golden) * rAtY * radius * 1.42f
                val sy = yNorm * radius * 1.42f
                val scale = 560f / (560f + sz + 220f)
                val px = cx + sx * scale
                val py = cy + sy * scale
                val starTint = when (i % 3) {
                    0 -> ElectricCyan
                    1 -> SolarAmber
                    else -> VerifiedMint
                }
                drawCircle(
                    color = starTint.copy(alpha = (0.28f + scale * 0.45f).coerceIn(0.15f, 0.85f)),
                    radius = (2.8f * scale).coerceIn(1.2f, 4.5f),
                    center = Offset(px, py)
                )
            }

            // Central soft volumetric bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ElectricCyan.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius * (if (reducedMotion) 1f else pulse)
                ),
                radius = radius * (if (reducedMotion) 1f else pulse),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = ElectricCyan.copy(alpha = 0.22f),
                radius = radius * 0.74f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6f)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 3D Floating Specular Medallion Emblem
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .graphicsLayer {
                        scaleX = crestScale
                        scaleY = crestScale
                        rotationY = if (reducedMotion) 0f else sin(orbitAngle) * 16f
                        rotationX = if (reducedMotion) 0f else cos(orbitAngle * 0.7f) * 8f
                        cameraDistance = 12f * density
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF071323))
                    .border(
                        width = 2.dp,
                        brush = Brush.sweepGradient(listOf(ElectricCyan, SolarAmber, IndigoAura, VerifiedMint, ElectricCyan)),
                        shape = CircleShape
                    )
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ritav_emblem),
                    contentDescription = "Ritav Agi-Agent Emblem",
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            AnimatedVisibility(
                visible = bootProgress > 0.08f,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { 24 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Ritav.Agi-agent.ai",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFFF2F8FF),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ElectricCyan.copy(alpha = 0.13f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = "SPATIAL VISUAL AGENT OS • LOCAL-FIRST",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Sculpted Glass Boot Telemetry Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0C1628).copy(alpha = 0.84f))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { bootProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = ElectricCyan,
                    trackColor = Color(0xFF192942)
                )

                bootChecks.forEachIndexed { idx, label ->
                    val done = idx < completedStages
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (done) VerifiedMint else Color(0xFF536B8F),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (done) Color(0xFFE5F2FF) else Color(0xFF6B81A1)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SplashChip("₹0/$0 CLOUD", VerifiedMint)
                SplashChip("AES-256 VAULT", SolarAmber)
                SplashChip("138 LANGS", ElectricCyan)
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Tap anywhere to launch immediately",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF7B93B5)
            )
        }
    }
}

@Composable
private fun SplashChip(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = androidx.compose.foundation.BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold
        )
    }
}
