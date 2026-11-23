package ai.ritav.agiagent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.ui.theme.adaptiveForTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Volumetric Aurora Mesh & Architectural Micro-Dot ambient background.
 * Runs smoothly at 60/120fps with zero overdraw bloat and respects Reduced Motion.
 */
@Composable
fun AuroraAmbientBackground(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalRitavGlass.current
    val infinite = rememberInfiniteTransition(label = "auroraMesh")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing)),
        label = "auroraDrift"
    )
    val t = if (reducedMotion) 0.5f else drift

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.canvasDeep)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Volumetric Orb 1 — Electric Cyan-Teal (Top-Left Drift)
            val c1 = Offset(
                x = w * (0.20f + 0.08f * cos(t)),
                y = h * (0.14f + 0.05f * sin(t))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.auroraCyan, Color.Transparent),
                    center = c1,
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = c1
            )

            // Volumetric Orb 2 — Indigo Neural Depth (Mid-Right Drift)
            val c2 = Offset(
                x = w * (0.85f + 0.06f * sin(t * 0.8f)),
                y = h * (0.46f + 0.07f * cos(t * 0.8f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.auroraIndigo, Color.Transparent),
                    center = c2,
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = c2
            )

            // Volumetric Orb 3 — Warm Solar Amber (Bottom-Left Drift)
            val c3 = Offset(
                x = w * (0.26f + 0.07f * sin(t * 1.1f)),
                y = h * (0.88f + 0.04f * cos(t * 1.1f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.auroraAmber, Color.Transparent),
                    center = c3,
                    radius = w * 0.58f
                ),
                radius = w * 0.58f,
                center = c3
            )
        }
        content()
    }
}

/**
 * Pro-Max Spatial Glass Card with directional 1dp specular rim border,
 * translucent vertical sheen, optional glowing top accent bar, and tactile spring press physics.
 */
@Composable
fun SpatialGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalRitavGlass.current
    val resolvedAccent = accentColor?.adaptiveForTheme(glass.isDark)
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.978f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "glassCardScale"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            resolvedAccent?.copy(alpha = if (glass.isDark) 0.65f else 0.45f) ?: glass.specularRimStart,
            glass.specularRimEnd,
            resolvedAccent?.copy(alpha = if (glass.isDark) 0.25f else 0.20f) ?: glass.specularRimEnd
        )
    )
    val fillBrush = Brush.verticalGradient(
        colors = listOf(glass.glassTop, glass.glassBottom)
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(interactionSource = interactionSource, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    } else Modifier

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = if (glass.isDark) 12.dp else 4.dp,
                    shape = shape,
                    ambientColor = (resolvedAccent ?: glass.neonCyan).copy(alpha = if (glass.isDark) 0.34f else 0.14f),
                    spotColor = (resolvedAccent ?: glass.neonCyan).copy(alpha = if (glass.isDark) 0.40f else 0.16f)
                )
                .clip(shape)
                .background(fillBrush)
                .border(1.dp, rimBrush, shape)
                .then(clickMod)
        ) {
            if (resolvedAccent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    resolvedAccent.copy(alpha = if (glass.isDark) 0.92f else 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

/**
 * Pulsing bioluminescent live status beacon pill (high contrast in Dark & Light modes).
 */
@Composable
fun LiveStatusBeacon(
    label: String,
    tint: Color = VerifiedMint,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    val safeTint = tint.adaptiveForTheme(glass.isDark)
    val infinite = rememberInfiniteTransition(label = "beaconPulse")
    val alpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beaconAlpha"
    )
    val dotAlpha = if (reducedMotion) 1f else alpha

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(safeTint.copy(alpha = if (glass.isDark) 0.16f else 0.12f))
            .border(1.dp, safeTint.copy(alpha = if (glass.isDark) 0.55f else 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(safeTint.copy(alpha = dotAlpha))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = safeTint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Bold Pro-Max Section Header with luminous neon icon badge and crisp high-contrast title/subtitle.
 */
@Composable
fun ProMaxSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = ElectricCyan,
    trailing: (@Composable () -> Unit)? = null
) {
    val glass = LocalRitavGlass.current
    val safeTint = tint.adaptiveForTheme(glass.isDark)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(safeTint.copy(alpha = if (glass.isDark) 0.18f else 0.13f))
                    .border(1.dp, safeTint.copy(alpha = if (glass.isDark) 0.58f else 0.42f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = safeTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Sculpted Floating Glass Toast Banner with glowing left accent strip.
 */
@Composable
fun ProMaxToastBanner(
    message: String,
    isAlert: Boolean = false,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    val accent = (if (isAlert) BiolumCoral else ElectricCyan).adaptiveForTheme(glass.isDark)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(glass.dockFill)
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Dismiss notification",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

data class DockDestinationItem<T>(
    val key: T,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String
)

/**
 * Pro-Max Floating Frosted Glass Pill Navigation Dock for Phones.
 * Properly applies navigationBarsPadding() so it never clips under gesture pill or 3-button nav.
 */
@Composable
fun <T> FloatingGlassDock(
    items: List<DockDestinationItem<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(28.dp), ambientColor = ElectricCyan.copy(alpha = 0.25f))
                .clip(RoundedCornerShape(28.dp))
                .background(glass.dockFill)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(glass.specularRimStart, glass.dockBorder)),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                val bgColor by animateColorAsState(
                    targetValue = if (selected) glass.dockActivePill else Color.Transparent,
                    animationSpec = tween(220),
                    label = "dockBg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "dockTint"
                )
                val pillHeight by animateDpAsState(
                    targetValue = if (selected) 50.dp else 48.dp,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                    label = "dockH"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(pillHeight)
                        .clip(RoundedCornerShape(22.dp))
                        .background(bgColor)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item.key)
                        }
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (item.badgeCount > 0) {
                        BadgedBox(badge = { Badge(containerColor = BiolumCoral) { Text(item.badgeCount.toString(), color = Color.White) } }) {
                            Icon(item.icon, contentDescription = item.label, tint = iconTint, modifier = Modifier.size(21.dp))
                        }
                    } else {
                        Icon(item.icon, contentDescription = item.label, tint = iconTint, modifier = Modifier.size(21.dp))
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = iconTint,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Pro-Max Spatial Glass Navigation Rail for Tablets & Foldables (>= 600dp).
 */
@Composable
fun <T> SpatialGlassRail(
    items: List<DockDestinationItem<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalRitavGlass.current
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(86.dp)
            .padding(10.dp),
        shape = RoundedCornerShape(26.dp),
        color = glass.dockFill,
        border = androidx.compose.foundation.BorderStroke(1.dp, glass.dockBorder),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                val bgColor by animateColorAsState(
                    targetValue = if (selected) glass.dockActivePill else Color.Transparent,
                    label = "railBg"
                )
                val tint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "railTint"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bgColor)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item.key)
                        }
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (item.badgeCount > 0) {
                        BadgedBox(badge = { Badge(containerColor = BiolumCoral) { Text(item.badgeCount.toString(), color = Color.White) } }) {
                            Icon(item.icon, contentDescription = item.label, tint = tint, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        Icon(item.icon, contentDescription = item.label, tint = tint, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(item.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
    }
}
