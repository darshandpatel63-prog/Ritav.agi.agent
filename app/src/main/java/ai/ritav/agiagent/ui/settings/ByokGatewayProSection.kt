package ai.ritav.agiagent.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.KeyState
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.security.SecurityEngine
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.IndigoAura
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

@Composable
private fun keyStateColor(state: KeyState): Color {
    val glass = LocalRitavGlass.current
    return when (state) {
        KeyState.ACTIVE -> glass.neonMint
        KeyState.COOLING -> glass.neonAmber
        KeyState.EXHAUSTED -> glass.neonCoral
        KeyState.INVALID -> glass.neonCoral
        KeyState.DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * Phase 8 Pro-Max BYOK Multi-Provider Gateway:
 * - Priority reorder (Up/Down)
 * - Real live "Test Key" endpoint ping with latency readout
 * - Per-key Circuit-Breaker state controls (ACTIVE / COOLING / EXHAUSTED / INVALID / DISABLED)
 * - Spend-guard visual progress bars & usage reset
 * - Global Auto-Switch on Limit / Failure toggle
 */
@Composable
fun ByokGatewayProSection(
    apiKeys: List<ApiKeyRecord>,
    globalAutoSwitch: Boolean,
    testingKeyId: String?,
    lastTestResults: Map<String, String>,
    reducedMotion: Boolean,
    onToggleGlobalAutoSwitch: (Boolean) -> Unit,
    onOpenAddKey: () -> Unit,
    onMovePriority: (String, Boolean) -> Unit,
    onTestKey: (String) -> Unit,
    onSetKeyState: (String, KeyState) -> Unit,
    onResetUsage: (String) -> Unit,
    onDeleteKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    val orderedKeys = remember(apiKeys) { apiKeys.sortedBy { it.priority } }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Key,
            title = strings.aiProvidersByok,
            subtitle = "Hardware Android Keystore AES-256-GCM • Supports Gemini API, Ollama & OpenAI-compat",
            tint = glass.neonAmber,
            trailing = {
                Button(
                    onClick = onOpenAddKey,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_byok_key_button")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(strings.addKeyAction)
                }
            }
        )

        // Global Failover / Auto-Switch Control Card
        SpatialGlassCard(
            accentColor = glass.neonAmber,
            cornerRadius = 16.dp,
            modifier = Modifier.fillMaxWidth().testTag("byok_autoswitch_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.autoSwitchLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Automatically fails over to the next priority key on HTTP 429/402/401, or falls back cleanly to On-Device Local Runtime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = globalAutoSwitch,
                    onCheckedChange = onToggleGlobalAutoSwitch,
                    modifier = Modifier.testTag("global_autoswitch_switch")
                )
            }
        }

        if (orderedKeys.isEmpty()) {
            SpatialGlassCard(
                accentColor = glass.neonMint,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Shield, null, tint = glass.neonMint, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("100% On-Device Local Runtime Active", style = MaterialTheme.typography.titleSmall, color = glass.neonMint, fontWeight = FontWeight.Bold)
                        Text(
                            text = "No external keys configured (₹0/$0 cloud cost). Tap Add Key above to connect Google Gemini API, local Ollama, or BYOK providers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            orderedKeys.forEachIndexed { idx, key ->
                val stateTint = keyStateColor(key.state)
                val isTesting = testingKeyId == key.id
                val usageRatio = (key.requestsToday.toFloat() / key.dailyRequestLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val usageTint = when {
                    usageRatio >= 0.95f -> glass.neonCoral
                    usageRatio >= 0.75f -> glass.neonAmber
                    else -> glass.neonMint
                }

                SpatialGlassCard(
                    accentColor = stateTint,
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth().testTag("byok_key_card_${key.id}")
                ) {
                    // Header row: Priority badge, Label/Tail, Reorder & Wipe
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = glass.neonCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.75.dp, glass.neonCyan.copy(alpha = 0.48f))
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.neonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${key.label} • ${key.maskedTail}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${key.providerType.displayName} • ${key.modelId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.neonCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onMovePriority(key.id, true) },
                            enabled = idx > 0,
                            modifier = Modifier.size(34.dp).testTag("byok_move_up_${key.id}")
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Increase Priority", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { onMovePriority(key.id, false) },
                            enabled = idx < orderedKeys.lastIndex,
                            modifier = Modifier.size(34.dp).testTag("byok_move_down_${key.id}")
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Decrease Priority", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { onDeleteKey(key.id) },
                            modifier = Modifier.size(34.dp).testTag("byok_wipe_${key.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Wipe Key", tint = glass.neonCoral, modifier = Modifier.size(17.dp))
                        }
                    }

                    // Spend-Guard Visual Progress Bar
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Spend Guard: ${key.requestsToday} / ${key.dailyRequestLimit} req/day",
                                style = MaterialTheme.typography.labelSmall,
                                color = usageTint
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LiveStatusBeacon(
                                    label = key.state.label.uppercase(),
                                    tint = stateTint,
                                    reducedMotion = reducedMotion
                                )
                                if (key.requestsToday > 0) {
                                    TextButton(
                                        onClick = { onResetUsage(key.id) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(24.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(13.dp))
                                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { usageRatio },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = usageTint,
                            trackColor = MaterialTheme.colorScheme.surface
                        )
                    }

                    // Circuit-Breaker State Chips
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyState.entries.forEach { st ->
                            FilterChip(
                                selected = key.state == st,
                                onClick = { onSetKeyState(key.id, st) },
                                label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(30.dp).testTag("byok_state_${key.id}_${st.name}")
                            )
                        }
                    }

                    // Live Test Key Row + Diagnostic Output
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onTestKey(key.id) },
                            enabled = testingKeyId == null,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("byok_test_key_${key.id}")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.NetworkPing, null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isTesting) "Pinging..." else strings.testKeyAction)
                        }
                        val diag = lastTestResults[key.id]
                        Text(
                            text = diag ?: key.customBaseUrl.ifBlank { key.providerType.defaultBaseUrl },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (diag != null && diag.contains("OK")) glass.neonMint else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Paste-and-Clear Secure BYOK Key Dialog with first-class Google Gemini API box,
 * quick Gemini model chips, and live HTTPS / SSRF validation indicator.
 */
@Composable
fun AddByokKeyProDialog(
    onDismiss: () -> Unit,
    onSave: (ProviderType, String, String, String, String, Int, Boolean) -> Unit
) {
    val context = LocalContext.current
    val glass = LocalRitavGlass.current
    var provider by remember { mutableStateOf(ProviderType.GEMINI) }
    var label by remember { mutableStateOf("My Gemini Key") }
    var rawKey by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("gemini-2.5-flash") }
    var customUrl by remember { mutableStateOf(ProviderType.GEMINI.defaultBaseUrl) }
    var dailyCap by remember { mutableStateOf("200") }
    var isLocalServer by remember { mutableStateOf(false) }
    var clipboardClearedNotice by remember { mutableStateOf(false) }

    val urlVerdict = remember(customUrl, isLocalServer, provider) {
        SecurityEngine.validateEndpointUrl(
            customUrl.ifBlank { provider.defaultBaseUrl },
            markedAsLocalServer = isLocalServer || provider == ProviderType.LOCAL_SERVER
        )
    }

    AlertDialog(
        onDismissRequest = {
            rawKey = ""
            onDismiss()
        },
        title = { Text("Add Gemini API / BYOK / Local Key") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Encrypted in Android Keystore AES-256-GCM. HTTPS required for external hosts; private IPs blocked unless marked Local Server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                                label = when (pt) {
                                    ProviderType.GEMINI -> "My Gemini Key"
                                    ProviderType.LOCAL_SERVER -> "Local Ollama"
                                    else -> pt.displayName
                                }
                                modelId = when (pt) {
                                    ProviderType.GEMINI -> "gemini-2.5-flash"
                                    ProviderType.LOCAL_SERVER -> "llama3.2"
                                    ProviderType.OPENAI_COMPAT -> "gpt-4o-mini"
                                    ProviderType.ANTHROPIC -> "claude-3-5-haiku-latest"
                                    ProviderType.GROQ -> "llama-3.3-70b-versatile"
                                    ProviderType.MISTRAL -> "mistral-small-latest"
                                    else -> "default-model"
                                }
                            },
                            label = {
                                Text(
                                    text = if (pt == ProviderType.GEMINI) "★ Gemini API" else pt.displayName.take(16),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("provider_chip_${pt.name}")
                        )
                    }
                }

                // Dedicated Google Gemini API Box when Gemini is selected
                if (provider == ProviderType.GEMINI) {
                    Surface(
                        color = glass.neonCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, glass.neonCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Google Gemini API Key Box",
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.neonCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Paste your personal Gemini API key below. Pick a Gemini model:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash").forEach { gm ->
                                    FilterChip(
                                        selected = modelId == gm,
                                        onClick = { modelId = gm },
                                        label = { Text(gm, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = rawKey,
                                onValueChange = { rawKey = it },
                                label = { Text("Gemini API Key (Stored in Keystore only)") },
                                placeholder = { Text("AIzaSy...") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("byok_gemini_key_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                    if (clipText.isNotEmpty()) {
                                        rawKey = clipText
                                        cm?.setPrimaryClip(ClipData.newPlainText("", ""))
                                        clipboardClearedNotice = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("byok_paste_and_clear_btn")
                            ) {
                                Icon(Icons.Default.ContentPasteGo, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paste Gemini Key & Clear Clipboard")
                            }
                            if (clipboardClearedNotice) {
                                Text(
                                    text = "Gemini key pasted into vault input and system clipboard cleared!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.neonMint
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Key Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                // Live URL & SSRF Safety Indicator
                val verdictTint = if (urlVerdict.allowed) glass.neonMint else glass.neonCoral
                Surface(
                    color = verdictTint.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (urlVerdict.allowed) {
                            if (isLocalServer) "Verified Local Server Endpoint" else "Verified HTTPS External Endpoint"
                        } else {
                            urlVerdict.reason
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = verdictTint
                    )
                }

                if (provider.requiresKey && provider != ProviderType.GEMINI) {
                    OutlinedTextField(
                        value = rawKey,
                        onValueChange = { rawKey = it },
                        label = { Text("API Key (Keystore only)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("byok_raw_key_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (clipText.isNotEmpty()) {
                                rawKey = clipText
                                cm?.setPrimaryClip(ClipData.newPlainText("", ""))
                                clipboardClearedNotice = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("byok_paste_and_clear_btn")
                    ) {
                        Icon(Icons.Default.ContentPasteGo, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste Key & Clear Clipboard")
                    }
                    if (clipboardClearedNotice) {
                        Text(
                            text = "Key pasted into vault input and system clipboard cleared!",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.neonMint
                        )
                    }
                }
                OutlinedTextField(
                    value = dailyCap,
                    onValueChange = { dailyCap = it.filter { c -> c.isDigit() } },
                    label = { Text("Daily Spend Guard (max requests)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isLocalServer, onCheckedChange = { isLocalServer = it })
                    Text("Mark as Local LAN / Loopback Server", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val secretCopy = rawKey
                    rawKey = ""
                    onSave(provider, label, secretCopy, modelId, customUrl, dailyCap.toIntOrNull() ?: 200, isLocalServer)
                },
                enabled = urlVerdict.allowed && (!provider.requiresKey || rawKey.isNotBlank())
            ) { Text("Save to Vault") }
        },
        dismissButton = {
            TextButton(onClick = {
                rawKey = ""
                onDismiss()
            }) { Text("Cancel") }
        }
    )
}

/**
 * Passphrase-Encrypted Portable Workspace Export & Import Dialog (PBKDF2 + AES-256-GCM)
 */
@Composable
fun EncryptedWorkspaceBackupDialog(
    plaintextPreview: String,
    onExportEncrypted: (String) -> Result<String>,
    onImportEncrypted: (String, String) -> Result<String>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalRitavGlass.current
    var mode by remember { mutableStateOf("EXPORT") } // EXPORT, IMPORT, PREVIEW
    var passphrase by remember { mutableStateOf("") }
    var encryptedBlob by remember { mutableStateOf("") }
    var importEnvelope by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Encrypted Workspace Backup (AES-256-GCM)") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == "EXPORT", onClick = { mode = "EXPORT"; statusMsg = null }, label = { Text("Encrypt Export") })
                    FilterChip(selected = mode == "IMPORT", onClick = { mode = "IMPORT"; statusMsg = null }, label = { Text("Decrypt Import") })
                    FilterChip(selected = mode == "PREVIEW", onClick = { mode = "PREVIEW"; statusMsg = null }, label = { Text("Redacted JSON") })
                }

                when (mode) {
                    "EXPORT" -> {
                        Text(
                            text = "Encrypts your local workspace with PBKDF2-HMAC-SHA256 (120k rounds) + AES-256-GCM. Raw Keystore API keys are never exported.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Backup Passphrase (min 8 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("backup_export_passphrase")
                        )
                        Button(
                            onClick = {
                                val res = onExportEncrypted(passphrase)
                                res.onSuccess {
                                    encryptedBlob = it
                                    statusMsg = "Encrypted backup ready (${it.length} chars)."
                                    isError = false
                                }.onFailure {
                                    statusMsg = it.message ?: "Encryption failed."
                                    isError = true
                                }
                            },
                            enabled = passphrase.length >= 8,
                            modifier = Modifier.fillMaxWidth().testTag("backup_generate_btn")
                        ) {
                            Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate Encrypted Backup")
                        }
                        if (encryptedBlob.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = encryptedBlob.take(240) + if (encryptedBlob.length > 240) "…" else "",
                                    modifier = Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Ritav Encrypted Backup", encryptedBlob))
                                    statusMsg = "Copied AES-256-GCM backup to clipboard!"
                                    isError = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Copy Encrypted Envelope")
                            }
                        }
                    }

                    "IMPORT" -> {
                        Text(
                            text = "Paste a RITAV_ENC_V1 encrypted backup envelope and enter its passphrase. Integrity is verified via GCM authentication tag before restoring.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = importEnvelope,
                            onValueChange = { importEnvelope = it },
                            label = { Text("Encrypted Envelope (RITAV_ENC_V1:...)") },
                            minLines = 3,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth().testTag("backup_import_envelope")
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("backup_import_passphrase")
                        )
                        Button(
                            onClick = {
                                val res = onImportEncrypted(importEnvelope, passphrase)
                                res.onSuccess {
                                    statusMsg = it
                                    isError = false
                                }.onFailure {
                                    statusMsg = "Decrypt/verify failed: ${it.message ?: "wrong passphrase or tampered data"}"
                                    isError = true
                                }
                            },
                            enabled = importEnvelope.isNotBlank() && passphrase.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("backup_restore_btn")
                        ) {
                            Icon(Icons.Default.LockOpen, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify & Restore Workspace")
                        }
                    }

                    else -> {
                        Text(
                            text = plaintextPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.neonIndigo
                        )
                    }
                }

                statusMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) glass.neonCoral else glass.neonMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
