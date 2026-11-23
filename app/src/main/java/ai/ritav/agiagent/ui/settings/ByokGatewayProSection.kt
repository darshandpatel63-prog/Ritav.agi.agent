package ai.ritav.agiagent.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.compose.runtime.rememberCoroutineScope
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
import ai.ritav.agiagent.data.KeyTestOutcome
import ai.ritav.agiagent.domain.ApiKeyRecord
import ai.ritav.agiagent.domain.KeyState
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.security.SecurityEngine
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import kotlinx.coroutines.launch

val STANDARD_AGENT_ROLE_TAGS: List<String> = listOf(
    "Backend",
    "Frontend",
    "Coding",
    "UI/Design",
    "Research",
    "Writing",
    "Security",
    "Coordinator"
)

fun openOfficialExternalUrl(context: Context, rawUrl: String) {
    val clean = rawUrl.trim()
    if (clean.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

@Composable
internal fun keyStateColor(state: KeyState): Color {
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
 * Pro-Max BYOK Multi-Provider Gateway:
 * - Multiple keys per provider + Per-Role Agent Routing
 * - Official "All Models" & "Get API Key" vendor links
 * - Live "Check Connection & Exact Model" verification
 * - Priority reorder (Up/Down), Circuit-Breaker controls & Spend Guard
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
    onOpenDedicatedManager: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    val context = LocalContext.current
    val orderedKeys = remember(apiKeys) { apiKeys.sortedBy { it.priority } }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ProMaxSectionHeader(
            icon = Icons.Default.Key,
            title = strings.aiProvidersByok,
            subtitle = "Multi-AI, Multi-Key Keystore Vault • Assign Backend, Frontend, Design & Research roles",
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

        // Dedicated API Keys & Role Routing Studio launcher
        if (onOpenDedicatedManager != null) {
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                cornerRadius = 18.dp,
                onClick = onOpenDedicatedManager,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_dedicated_api_manager_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Hub, null, tint = glass.neonCyan, modifier = Modifier.size(26.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "API Keys & Agent Role Routing Studio",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pin Claude/GPT to Backend, Gemini to Frontend, add multiple keys per AI & open official model/key pages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenDedicatedManager,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("open_api_keys_studio_btn")
                    ) {
                        Text("Open")
                    }
                }
            }
        }

        // Global Failover / Auto-Switch Control Card
        SpatialGlassCard(
            accentColor = glass.neonAmber,
            cornerRadius = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("byok_autoswitch_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        strings.autoSwitchLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Automatically fails over to your next backup key (same AI or fallback) on HTTP 429/402/401, or falls back cleanly to On-Device Local Runtime.",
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
                        Text(
                            "100% On-Device Local Runtime Active",
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.neonMint,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "No external keys configured (₹0/$0 cloud cost). Tap Add Key to connect Gemini, OpenAI, Claude, Groq, Mistral, OpenRouter, or Local Ollama.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            orderedKeys.forEachIndexed { idx, key ->
                ByokKeyCardItem(
                    index = idx,
                    totalCount = orderedKeys.size,
                    key = key,
                    isTesting = testingKeyId == key.id,
                    anyTesting = testingKeyId != null,
                    diag = lastTestResults[key.id],
                    reducedMotion = reducedMotion,
                    onMovePriority = onMovePriority,
                    onTestKey = onTestKey,
                    onSetKeyState = onSetKeyState,
                    onResetUsage = onResetUsage,
                    onDeleteKey = onDeleteKey,
                    onOpenOfficialUrl = { url -> openOfficialExternalUrl(context, url) }
                )
            }
        }
    }
}

@Composable
internal fun ByokKeyCardItem(
    index: Int,
    totalCount: Int,
    key: ApiKeyRecord,
    isTesting: Boolean,
    anyTesting: Boolean,
    diag: String?,
    reducedMotion: Boolean,
    onMovePriority: (String, Boolean) -> Unit,
    onTestKey: (String) -> Unit,
    onSetKeyState: (String, KeyState) -> Unit,
    onResetUsage: (String) -> Unit,
    onDeleteKey: (String) -> Unit,
    onOpenOfficialUrl: (String) -> Unit,
    onUpdateRoles: ((List<String>) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    val stateTint = keyStateColor(key.state)
    val usageRatio = (key.requestsToday.toFloat() / key.dailyRequestLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val usageTint = when {
        usageRatio >= 0.95f -> glass.neonCoral
        usageRatio >= 0.75f -> glass.neonAmber
        else -> glass.neonMint
    }
    var showRoleEditor by remember(key.id) { mutableStateOf(false) }

    SpatialGlassCard(
        accentColor = stateTint,
        cornerRadius = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("byok_key_card_${key.id}")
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
                    text = "#${index + 1}",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.neonCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "${key.label} • ${key.maskedTail}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (key.lastVerifiedModelMatch == true) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Model verified",
                            tint = glass.neonMint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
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
                enabled = index > 0,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("byok_move_up_${key.id}")
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Increase Priority", modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = { onMovePriority(key.id, false) },
                enabled = index < totalCount - 1,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("byok_move_down_${key.id}")
            ) {
                Icon(Icons.Default.ArrowDownward, contentDescription = "Decrease Priority", modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = { onDeleteKey(key.id) },
                modifier = Modifier
                    .size(34.dp)
                    .testTag("byok_wipe_${key.id}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Wipe Key", tint = glass.neonCoral, modifier = Modifier.size(17.dp))
            }
        }

        // Assigned Role Tags + Official Vendor Links Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (key.assignedRoleTags.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "All Roles",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                key.assignedRoleTags.forEach { roleTag ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = glass.neonIndigo.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, glass.neonIndigo.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "Role: $roleTag",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.neonIndigo,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            if (onUpdateRoles != null) {
                TextButton(
                    onClick = { showRoleEditor = !showRoleEditor },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text(if (showRoleEditor) "Done Roles" else "Edit Roles", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (key.providerType.modelsPageUrl.isNotBlank()) {
                TextButton(
                    onClick = { onOpenOfficialUrl(key.providerType.modelsPageUrl) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Models ↗", style = MaterialTheme.typography.labelSmall, color = glass.neonCyan)
                }
            }
            if (key.providerType.apiKeyPageUrl.isNotBlank()) {
                TextButton(
                    onClick = { onOpenOfficialUrl(key.providerType.apiKeyPageUrl) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Get Key ↗", style = MaterialTheme.typography.labelSmall, color = glass.neonAmber)
                }
            }
        }

        if (showRoleEditor && onUpdateRoles != null) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                STANDARD_AGENT_ROLE_TAGS.forEach { tag ->
                    val selected = key.assignedRoleTags.any { it.equals(tag, ignoreCase = true) }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val next = if (selected) {
                                key.assignedRoleTags.filterNot { it.equals(tag, ignoreCase = true) }
                            } else {
                                key.assignedRoleTags + tag
                            }
                            onUpdateRoles(next)
                        },
                        label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.height(30.dp)
                    )
                }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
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
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("byok_state_${key.id}_${st.name}")
                )
            }
        }

        // Live Test Key & Exact Model Check Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { onTestKey(key.id) },
                enabled = !anyTesting,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("byok_test_key_${key.id}")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.NetworkPing, null, modifier = Modifier.size(15.dp))
                }
                Spacer(modifier = Modifier.width(5.dp))
                Text(if (isTesting) "Checking..." else "Check API & Model")
            }
            Text(
                text = diag ?: key.customBaseUrl.ifBlank { key.providerType.defaultBaseUrl },
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    diag != null && (diag.contains("Verified", ignoreCase = true) || diag.contains("OK")) -> glass.neonMint
                    diag != null -> glass.neonAmber
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Paste-and-Clear Secure BYOK Key Dialog with:
 * - Official "All Models" & "Get API Key" external vendor links for EVERY provider
 * - Dedicated Google Gemini API box & quick suggested model chips for EVERY provider
 * - Multi-select Agent Role assignment chips (Backend, Frontend, Coding, Design, Research, etc.)
 * - Live "Check Connection & Verify Exact Model" tester BEFORE saving!
 */
@Composable
fun AddByokKeyProDialog(
    initialProvider: ProviderType = ProviderType.GEMINI,
    onTestConnection: (suspend (ProviderType, String, String, String, Boolean) -> KeyTestOutcome)? = null,
    onDismiss: () -> Unit,
    onSave: (
        provider: ProviderType,
        label: String,
        rawSecret: String,
        modelId: String,
        customBaseUrl: String,
        dailyLimit: Int,
        isLocalServer: Boolean,
        assignedRoleTags: List<String>,
        verifiedModelMatch: Boolean?
    ) -> Unit
) {
    val context = LocalContext.current
    val glass = LocalRitavGlass.current
    val scope = rememberCoroutineScope()

    var provider by remember { mutableStateOf(initialProvider) }
    var label by remember {
        mutableStateOf(
            when (initialProvider) {
                ProviderType.GEMINI -> "My Gemini Key"
                ProviderType.LOCAL_SERVER -> "Local Ollama"
                else -> "${initialProvider.displayName} Key"
            }
        )
    }
    var rawKey by remember { mutableStateOf("") }
    var modelId by remember {
        mutableStateOf(initialProvider.suggestedModels.firstOrNull() ?: "gemini-2.5-flash")
    }
    var customUrl by remember { mutableStateOf(initialProvider.defaultBaseUrl) }
    var dailyCap by remember { mutableStateOf("200") }
    var isLocalServer by remember { mutableStateOf(initialProvider == ProviderType.LOCAL_SERVER) }
    var selectedRoles by remember { mutableStateOf(setOf<String>()) }
    var clipboardClearedNotice by remember { mutableStateOf(false) }

    var isTestingNow by remember { mutableStateOf(false) }
    var testOutcome by remember { mutableStateOf<KeyTestOutcome?>(null) }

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
        title = { Text("Add AI API Key & Role Routing") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Add multiple keys per AI & assign each key to specific roles (e.g., Claude for Backend, Gemini for Frontend). Encrypted in Android Keystore AES-256-GCM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Provider Selector Chips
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
                                testOutcome = null
                                label = when (pt) {
                                    ProviderType.GEMINI -> "My Gemini Key"
                                    ProviderType.LOCAL_SERVER -> "Local Ollama"
                                    else -> "${pt.displayName} Key"
                                }
                                modelId = pt.suggestedModels.firstOrNull() ?: "default-model"
                            },
                            label = {
                                Text(
                                    text = if (pt == ProviderType.GEMINI) "★ Gemini API" else pt.displayName.take(18),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("provider_chip_${pt.name}")
                        )
                    }
                }

                // Official Provider Links Bar (Two official pages per AI: All Models + Get API Key)
                if (provider.modelsPageUrl.isNotBlank() || provider.apiKeyPageUrl.isNotBlank()) {
                    Surface(
                        color = glass.neonIndigo.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, glass.neonIndigo.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("official_provider_links_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Official ${provider.displayName} Pages",
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.neonCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (provider.modelsPageUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { openOfficialExternalUrl(context, provider.modelsPageUrl) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("official_models_link_${provider.name}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("All Models", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                if (provider.apiKeyPageUrl.isNotBlank()) {
                                    FilledTonalButton(
                                        onClick = { openOfficialExternalUrl(context, provider.apiKeyPageUrl) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("official_apikey_link_${provider.name}")
                                    ) {
                                        Icon(Icons.Default.VpnKey, null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Get API Key", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Suggested Models Quick Chips for EVERY Provider
                if (provider.suggestedModels.isNotEmpty()) {
                    Text(
                        text = "Quick Select Official Model (or type any model ID below):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        provider.suggestedModels.forEach { suggested ->
                            FilterChip(
                                selected = modelId.equals(suggested, ignoreCase = true),
                                onClick = {
                                    modelId = suggested
                                    testOutcome = null
                                },
                                label = { Text(suggested, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Dedicated Google Gemini API Box when Gemini is selected
                if (provider == ProviderType.GEMINI) {
                    Surface(
                        color = glass.neonCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, glass.neonCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_box")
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
                            OutlinedTextField(
                                value = rawKey,
                                onValueChange = {
                                    rawKey = it
                                    testOutcome = null
                                },
                                label = { Text("Gemini API Key (Keystore AES-256-GCM)") },
                                placeholder = { Text("AIzaSy...") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("byok_gemini_key_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                    if (clipText.isNotEmpty()) {
                                        rawKey = clipText
                                        testOutcome = null
                                        cm?.setPrimaryClip(ClipData.newPlainText("", ""))
                                        clipboardClearedNotice = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("byok_paste_and_clear_btn")
                            ) {
                                Icon(Icons.Default.ContentPasteGo, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paste Gemini Key & Clear Clipboard")
                            }
                            if (clipboardClearedNotice) {
                                Text(
                                    text = "Key pasted into vault input and system clipboard cleared!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.neonMint
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Key Label (e.g. Backend Claude #1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelId,
                    onValueChange = {
                        modelId = it
                        testOutcome = null
                    },
                    label = { Text("Exact Model ID (verified live)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byok_model_id_input")
                )
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = {
                        customUrl = it
                        testOutcome = null
                    },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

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
                        onValueChange = {
                            rawKey = it
                            testOutcome = null
                        },
                        label = { Text("${provider.displayName} API Key (Keystore only)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byok_raw_key_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (clipText.isNotEmpty()) {
                                rawKey = clipText
                                testOutcome = null
                                cm?.setPrimaryClip(ClipData.newPlainText("", ""))
                                clipboardClearedNotice = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byok_paste_and_clear_btn")
                    ) {
                        Icon(Icons.Default.ContentPasteGo, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste Key & Clear Clipboard")
                    }
                }

                // Assign Key to Specific Agent Roles
                Text(
                    text = "Assign to Agent Roles (optional — leave empty for All Roles):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    STANDARD_AGENT_ROLE_TAGS.forEach { roleTag ->
                        val isSelected = roleTag in selectedRoles
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedRoles = if (isSelected) selectedRoles - roleTag else selectedRoles + roleTag
                            },
                            label = { Text(roleTag, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("add_key_role_chip_$roleTag")
                        )
                    }
                }

                // Live Check Connection & Exact Model Verification Button (BEFORE SAVING!)
                if (onTestConnection != null) {
                    FilledTonalButton(
                        onClick = {
                            isTestingNow = true
                            testOutcome = null
                            scope.launch {
                                testOutcome = onTestConnection(
                                    provider,
                                    customUrl.ifBlank { provider.defaultBaseUrl },
                                    rawKey,
                                    modelId.trim(),
                                    isLocalServer
                                )
                                isTestingNow = false
                            }
                        },
                        enabled = !isTestingNow && urlVerdict.allowed && (!provider.requiresKey || rawKey.isNotBlank()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_check_connection_btn")
                    ) {
                        if (isTestingNow) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking API & Verifying '${modelId.trim()}'...")
                        } else {
                            Icon(Icons.Default.NetworkPing, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check Connection & Verify Model")
                        }
                    }

                    testOutcome?.let { out ->
                        val outColor = when {
                            out.success && out.modelVerified -> glass.neonMint
                            out.success -> glass.neonAmber
                            else -> glass.neonCoral
                        }
                        Surface(
                            color = outColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, outColor.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialog_connection_result_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(9.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (out.success && out.modelVerified) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = outColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = when {
                                            out.success && out.modelVerified -> "Connected & Exact Model Verified (${out.latencyMs}ms)"
                                            out.success -> "API Connected, Model Needs Check (${out.latencyMs}ms)"
                                            else -> "Connection / Auth Failed (${out.latencyMs}ms)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = outColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = out.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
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
                    val verifiedFlag = testOutcome?.modelVerified
                    rawKey = ""
                    onSave(
                        provider,
                        label,
                        secretCopy,
                        modelId,
                        customUrl,
                        dailyCap.toIntOrNull() ?: 200,
                        isLocalServer,
                        selectedRoles.toList(),
                        verifiedFlag
                    )
                },
                enabled = urlVerdict.allowed && (!provider.requiresKey || rawKey.isNotBlank()),
                modifier = Modifier.testTag("dialog_save_key_btn")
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
                modifier = Modifier
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_export_passphrase")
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_generate_btn")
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_import_envelope")
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_import_passphrase")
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_restore_btn")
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
