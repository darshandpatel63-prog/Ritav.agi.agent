package ai.ritav.agiagent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.sensors.DeviceMotionState
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.components.AvatarAccessory
import ai.ritav.agiagent.ui.components.AvatarGestureReaction
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.ObsidianCanvas
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel
import kotlin.math.abs

/**
 * Phase 4 Interactive Avatar Studio & Hardware Sensor Gesture Playground.
 * - Live Accelerometer & Gyroscope X/Y/Z telemetry bars
 * - Interactive 148dp Ritavino stage supporting Swipe Up / Down / Left / Right, Tap, Double-Tap & Shake
 * - Preview all 10 species, 10 status expressions & 7 customizable accessories
 */
@Composable
fun AvatarStudioDialog(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val liveMotion = LocalDeviceMotionState.current

    var selectedSpecies by remember { mutableStateOf(AgentSpecies.AURELIA_ORB) }
    var selectedStatus by remember { mutableStateOf(AgentStatus.READY) }
    var selectedAccessory by remember {
        mutableStateOf(AvatarAccessory.fromName(uiState.settings.favoriteAccessory))
    }
    var lastReactionLabel by remember { mutableStateOf("Try Swiping Up / Down / Side, Tapping, or Tilting!") }

    // Interactive Studio Tilt/Shake Test Controls (additive to real hardware sensors)
    var testTiltX by remember { mutableFloatStateOf(0f) }
    var testTiltY by remember { mutableFloatStateOf(0f) }
    var testShakeId by remember { mutableLongStateOf(liveMotion.lastShakeEventId) }

    val effectiveMotion = DeviceMotionState(
        tiltX = (liveMotion.tiltX + testTiltX).coerceIn(-1f, 1f),
        tiltY = (liveMotion.tiltY + testTiltY).coerceIn(-1f, 1f),
        accelX = liveMotion.accelX,
        accelY = liveMotion.accelY,
        accelZ = liveMotion.accelZ,
        gyroX = liveMotion.gyroX,
        gyroY = liveMotion.gyroY,
        gyroZ = liveMotion.gyroZ,
        shakeMagnitude = liveMotion.shakeMagnitude,
        lastShakeEventId = maxOf(liveMotion.lastShakeEventId, testShakeId),
        hasAccelerometer = liveMotion.hasAccelerometer,
        hasGyroscope = liveMotion.hasGyroscope,
        isActive = liveMotion.isActive
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("avatar_studio_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = glass.canvasDeep,
            border = BorderStroke(1.2.dp, glass.dockBorder),
            shadowElevation = 22.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProMaxSectionHeader(
                    icon = Icons.Default.AutoAwesome,
                    title = "Ritavino Avatar Studio",
                    subtitle = "Accelerometer & Gyroscope Gestures • Swipe, Tilt & Shake Playground",
                    tint = Color(selectedSpecies.accentHex),
                    trailing = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Avatar Studio")
                        }
                    }
                )

                // Interactive Holographic Pedestal Stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color(selectedSpecies.accentHex).copy(alpha = 0.24f),
                                    ObsidianCanvas,
                                    Color(0xFF050810)
                                )
                            )
                        )
                        .border(1.dp, Color(selectedSpecies.accentHex).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                        .testTag("avatar_studio_stage"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AgentSpiritAvatar(
                            species = selectedSpecies,
                            status = selectedStatus,
                            size = 136.dp,
                            reducedMotion = uiState.settings.reducedMotion,
                            interactive = true,
                            enableSwipeGestures = true,
                            accessory = selectedAccessory,
                            motionOverride = effectiveMotion,
                            onGestureReaction = { rx -> lastReactionLabel = rx.label }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LiveStatusBeacon(
                            label = lastReactionLabel,
                            tint = Color(selectedSpecies.accentHex),
                            reducedMotion = uiState.settings.reducedMotion
                        )
                    }

                    // Top-left live sensor badge
                    Surface(
                        color = ObsidianCanvas.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    ) {
                        Text(
                            text = if (liveMotion.isActive) "LIVE GYRO + ACCEL" else "GESTURE STAGE",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedMint
                        )
                    }
                }

                // Species Carousel (all 10 cute Ritavino species)
                Text("10 Ritavino Species", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AgentSpecies.entries.forEach { sp ->
                        val active = sp == selectedSpecies
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedSpecies = sp },
                            color = if (active) Color(sp.accentHex).copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(if (active) 1.8.dp else 1.dp, if (active) Color(sp.accentHex) else glass.dockBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AgentSpiritAvatar(
                                    species = sp,
                                    status = AgentStatus.READY,
                                    size = 38.dp,
                                    reducedMotion = uiState.settings.reducedMotion,
                                    interactive = false,
                                    accessory = selectedAccessory
                                )
                                Text(sp.displayName, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Accessories Carousel
                Text("Accessories & Aura", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AvatarAccessory.entries.forEach { acc ->
                        FilterChip(
                            selected = selectedAccessory == acc,
                            onClick = {
                                selectedAccessory = acc
                                viewModel.setFavoriteAccessory(acc.name)
                            },
                            label = { Text(acc.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Live Expression Previewer (all 10 AgentStatus states)
                Text("Live Expression States", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Live Accelerometer & Gyroscope Telemetry + Test Controls
                SpatialGlassCard(accentColor = ElectricCyan, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Explore, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hardware Motion Sensors", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Accel:${if (liveMotion.hasAccelerometer) "OK" else "N/A"} • Gyro:${if (liveMotion.hasGyroscope) "OK" else "N/A"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedMint
                        )
                    }

                    SensorAxisBar("Tilt X (Roll)", effectiveMotion.tiltX, ElectricCyan)
                    SensorAxisBar("Tilt Y (Pitch)", effectiveMotion.tiltY, SolarAmber)
                    SensorAxisBar("Gyro ωZ (Spin)", (effectiveMotion.gyroZ / 4f).coerceIn(-1f, 1f), VerifiedMint)

                    Text(
                        text = "Interactive Tilt / Shake Test Controls (for emulator or desk testing):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("X", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(18.dp))
                        Slider(
                            value = testTiltX,
                            onValueChange = { testTiltX = it },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Y", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(18.dp))
                        Slider(
                            value = testTiltY,
                            onValueChange = { testTiltY = it },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                testShakeId = maxOf(liveMotion.lastShakeEventId, testShakeId) + 1L
                                lastReactionLabel = AvatarGestureReaction.DIZZY_SHAKE.label
                            },
                            modifier = Modifier.weight(1f).testTag("studio_test_shake_btn")
                        ) {
                            Icon(Icons.Default.Vibration, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Shake")
                        }
                        OutlinedButton(
                            onClick = {
                                testTiltX = 0f
                                testTiltY = 0f
                                lastReactionLabel = "Centered"
                            }
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorAxisBar(label: String, signedValue: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(String.format("%+.2f", signedValue), style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { ((signedValue + 1f) / 2f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}
