package ai.ritav.agiagent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.i18n.WorldLanguages
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

@Composable
fun SettingsScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val activeLang = WorldLanguages.byCode(uiState.settings.languageCode)
    val account = uiState.workspace.accountProfile
    val motionState = LocalDeviceMotionState.current

    var showLanguagePicker by remember { mutableStateOf(false) }
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAvatarStudio by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_screen_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.Security,
                title = strings.settingsTitle,
                subtitle = "Zero-trust local preferences, 138 world languages & hardware Keystore vault.",
                tint = ElectricCyan
            )
        }

        // 1. Lightweight Account & Zero Cloud Cost Ownership Card
        item {
            SpatialGlassCard(accentColor = VerifiedMint, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountCircle, null, tint = VerifiedMint, modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (account.isSignedIn) account.email.ifBlank { account.tier } else account.tier,
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricCyan
                        )
                    }
                    OutlinedButton(
                        onClick = { showAccountDialog = true },
                        modifier = Modifier.testTag("account_auth_button")
                    ) {
                        Text(if (account.isSignedIn) "Manage" else "Sign In")
                    }
                }
                LiveStatusBeacon(
                    label = "${strings.localComputeBadge} • ₹0/$0 Cloud",
                    tint = VerifiedMint,
                    reducedMotion = uiState.settings.reducedMotion
                )
            }
        }

        // 2. 138 World Languages Selector (Default English)
        item {
            SpatialGlassCard(
                accentColor = ElectricCyan,
                onClick = { showLanguagePicker = true },
                modifier = Modifier.fillMaxWidth().testTag("language_selector_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Language, null, tint = ElectricCyan, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(strings.languageSetting, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${activeLang.nativeName} (${activeLang.englishName}) • ${activeLang.code.uppercase()}${if (activeLang.isRtl) " • RTL" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricCyan
                            )
                        }
                    }
                    Text("Change", style = MaterialTheme.typography.labelLarge, color = SolarAmber)
                }
            }
        }

        // 3. Appearance & Accessibility
        item {
            SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DarkMode, null, tint = SolarAmber, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(strings.darkThemeLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    Switch(
                        checked = uiState.settings.darkTheme,
                        onCheckedChange = { viewModel.setDarkTheme(it) },
                        modifier = Modifier.testTag("dark_theme_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MotionPhotosOff, null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(strings.reducedMotionLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    Switch(
                        checked = uiState.settings.reducedMotion,
                        onCheckedChange = { viewModel.setReducedMotion(it) },
                        modifier = Modifier.testTag("reduced_motion_switch")
                    )
                }
                uiState.activeProject?.let { proj ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LOCAL-ONLY (${proj.name})", style = MaterialTheme.typography.titleSmall)
                            Text("Blocks all outside BYOK network traffic for this project.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = proj.isLocalOnly,
                            onCheckedChange = { viewModel.toggleProjectLocalOnly(proj.id) }
                        )
                    }
                }
            }
        }

        // 3.5 Phase 4: Accelerometer & Gyroscope Sensor Gestures + Ritavino Avatar Studio
        item {
            SpatialGlassCard(
                accentColor = ElectricCyan,
                modifier = Modifier.fillMaxWidth().testTag("sensor_gestures_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Explore, null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Motion Sensors & Avatar Gestures", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Real-time tilt parallax, gravity-tracking kawaii eyes, swipe & shake reactions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LiveStatusBeacon(
                        label = if (motionState.isActive) "LIVE" else "PAUSED",
                        tint = if (motionState.isActive) VerifiedMint else SolarAmber,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accelerometer & Gyroscope", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (motionState.hasAccelerometer || motionState.hasGyroscope) {
                                "Hardware sensors active • Tilt phone to steer eyes & 3D depth"
                            } else {
                                "Touch swipes & Avatar Studio tilt sliders ready"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.settings.sensorGesturesEnabled,
                        onCheckedChange = { viewModel.setSensorGesturesEnabled(it) },
                        modifier = Modifier.testTag("sensor_gestures_switch")
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Tilt & Shake Sensitivity", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${(uiState.settings.sensorSensitivity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = uiState.settings.sensorSensitivity,
                        onValueChange = { viewModel.setSensorSensitivity(it) },
                        valueRange = 0.4f..1.8f,
                        enabled = uiState.settings.sensorGesturesEnabled && !uiState.settings.reducedMotion,
                        modifier = Modifier.fillMaxWidth().testTag("sensor_sensitivity_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Vibration, null, tint = SolarAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Shake to Auto-Layout Graph", style = MaterialTheme.typography.titleSmall)
                            Text("Firm shake tidies all nodes cleanly", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = uiState.settings.shakeToAutoLayout,
                        onCheckedChange = { viewModel.setShakeToAutoLayout(it) },
                        modifier = Modifier.testTag("shake_autolayout_switch")
                    )
                }

                Button(
                    onClick = { showAvatarStudio = true },
                    modifier = Modifier.fillMaxWidth().testTag("open_avatar_studio_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Avatar Studio & Gesture Playground")
                }
            }
        }

        // 4. BYOK Multi-Provider Key Vault (Android Keystore AES-256-GCM)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Key, null, tint = SolarAmber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.aiProvidersByok, style = MaterialTheme.typography.titleMedium)
                }
                Button(
                    onClick = { showAddKeyDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_byok_key_button")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Text("Add Key")
                }
            }
            Text(
                text = "Optional: Connect your own local Ollama/llama.cpp server or BYOK API keys. Encrypted in Android Keystore — keys never enter chat context or logs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (uiState.workspace.apiKeys.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No external keys configured — running 100% on-device local runtime (₹0/$0 cost).",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(uiState.workspace.apiKeys, key = { it.id }) { key ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${key.label} • ${key.maskedTail}", style = MaterialTheme.typography.titleSmall)
                            Text("${key.providerType.displayName} • ${key.modelId}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            Text("State: ${key.state.label} • Usage: ${key.requestsToday}/${key.dailyRequestLimit} req/day (local est.)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { viewModel.deleteByokKey(key.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Wipe Key", tint = BiolumCoral)
                        }
                    }
                }
            }
        }

        // 5. Safe Workspace Export + Security Audit Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, null, tint = VerifiedMint, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.securityAudit, style = MaterialTheme.typography.titleMedium)
                }
                TextButton(onClick = { showExportDialog = true }) {
                    Icon(Icons.Default.Code, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export JSON")
                }
            }
        }

        items(uiState.workspace.audits.take(10), key = { it.id }) { aud ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(aud.category, style = MaterialTheme.typography.labelMedium, color = if (aud.severity == "CRITICAL" || aud.severity == "WARN") BiolumCoral else ElectricCyan, fontWeight = FontWeight.Bold)
                        Text(aud.provenance, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(aud.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showLanguagePicker) {
        WorldLanguagePickerDialog(
            currentCode = uiState.settings.languageCode,
            onSelect = { code ->
                viewModel.setLanguage(code)
                showLanguagePicker = false
            },
            onDismiss = { showLanguagePicker = false }
        )
    }

    if (showAddKeyDialog) {
        AddByokKeyDialog(
            onDismiss = { showAddKeyDialog = false },
            onSave = { provider, label, secret, model, url, cap, localSrv ->
                viewModel.addByokKey(provider, label, secret, model, url, cap, localSrv)
                showAddKeyDialog = false
            }
        )
    }

    if (showAccountDialog) {
        var name by remember { mutableStateOf(account.displayName) }
        var email by remember { mutableStateOf(account.email) }
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("Local Account & Entitlement") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Stores only minimal local profile metadata on your device. All AI computation and workspace storage remain 100% on your own hardware (zero cloud database fees).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Account Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateLocalAccount(name, email, signIn = true)
                    showAccountDialog = false
                }) { Text("Save & Sign In") }
            },
            dismissButton = {
                if (account.isSignedIn) {
                    TextButton(onClick = {
                        viewModel.updateLocalAccount("", "", signIn = false)
                        showAccountDialog = false
                    }) { Text("Sign Out", color = BiolumCoral) }
                } else {
                    TextButton(onClick = { showAccountDialog = false }) { Text("Close") }
                }
            }
        )
    }

    if (showExportDialog) {
        val jsonPreview = remember(uiState.workspace) { viewModel.exportWorkspacePreviewJson().take(1800) }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Safe Local Backup JSON (Secrets Redacted)") },
            text = {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(jsonPreview, style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { showExportDialog = false }) { Text("Done") } }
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
private fun WorldLanguagePickerDialog(
    currentCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) WorldLanguages.all
        else WorldLanguages.all.filter {
            it.englishName.contains(query, ignoreCase = true) ||
                it.nativeName.contains(query, ignoreCase = true) ||
                it.code.contains(query, ignoreCase = true) ||
                it.region.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Language (${WorldLanguages.all.size} World Languages)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Gujarati, Hindi, English, Arabic, Japanese...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("language_search_input")
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.code }) { lang ->
                        val active = lang.code.equals(currentCode, ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(lang.code) }
                                .testTag("lang_item_${lang.code}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) ElectricCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(lang.nativeName, style = MaterialTheme.typography.titleSmall)
                                    Text("${lang.englishName} • ${lang.region}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = if (active) "ACTIVE" else lang.code.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun AddByokKeyDialog(
    onDismiss: () -> Unit,
    onSave: (ProviderType, String, String, String, String, Int, Boolean) -> Unit
) {
    var provider by remember { mutableStateOf(ProviderType.LOCAL_SERVER) }
    var label by remember { mutableStateOf("") }
    var rawKey by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("llama3.2") }
    var customUrl by remember { mutableStateOf(ProviderType.LOCAL_SERVER.defaultBaseUrl) }
    var dailyCap by remember { mutableStateOf("200") }
    var isLocalServer by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Local Server / BYOK Key") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Encrypted via Android Keystore AES-256-GCM. HTTPS required for outside hosts; private IPs blocked unless marked Local Server.", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderType.entries.filter { it != ProviderType.ON_DEVICE_LOCAL }.forEach { pt ->
                        FilterChip(
                            selected = pt == provider,
                            onClick = {
                                provider = pt
                                customUrl = pt.defaultBaseUrl
                                isLocalServer = pt == ProviderType.LOCAL_SERVER
                                modelId = when (pt) {
                                    ProviderType.LOCAL_SERVER -> "llama3.2"
                                    ProviderType.OPENAI_COMPAT -> "gpt-4o-mini"
                                    ProviderType.ANTHROPIC -> "claude-3-5-haiku-latest"
                                    ProviderType.GROQ -> "llama-3.3-70b-versatile"
                                    ProviderType.MISTRAL -> "mistral-small-latest"
                                    else -> "default-model"
                                }
                            },
                            label = { Text(pt.displayName.take(16), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Key Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (provider.requiresKey) {
                    OutlinedTextField(
                        value = rawKey,
                        onValueChange = { rawKey = it },
                        label = { Text("API Key (Stored in Keystore only)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(value = dailyCap, onValueChange = { dailyCap = it.filter { c -> c.isDigit() } }, label = { Text("Daily Spend Guard (max requests)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isLocalServer, onCheckedChange = { isLocalServer = it })
                    Text("Mark as Local LAN / Loopback Server", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(provider, label, rawKey, modelId, customUrl, dailyCap.toIntOrNull() ?: 200, isLocalServer)
            }) { Text("Save to Vault") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
