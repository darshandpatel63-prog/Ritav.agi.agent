package ai.ritav.agiagent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.ritav.agiagent.data.vector.UserPreferenceContextEntity
import ai.ritav.agiagent.data.vector.VectorMemoryEntity
import ai.ritav.agiagent.data.vector.VectorSearchHit
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

/**
 * Pro-Max Local Room Vector Database Search Studio & Personal Preferences Context Manager.
 * Runs 100% locally on-device (128-dim Float32 BLOB embeddings in SQLite, ₹0/$0 cloud cost).
 */
@Composable
fun VectorMemoryStudioDialog(
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Semantic Vector Search, 1 = Personal Preferences
    var query by remember { mutableStateOf(uiState.vectorSearchQuery) }
    var showQuarantined by remember { mutableStateOf(false) }
    var showAddComposer by remember { mutableStateOf(false) }

    // New Vector Memory form state
    var newTitle by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }
    var newClass by remember { mutableStateOf("PROCEDURAL") }
    var newTags by remember { mutableStateOf("") }

    // New Preference form state
    var prefCat by remember { mutableStateOf("STYLE") }
    var prefKey by remember { mutableStateOf("") }
    var prefVal by remember { mutableStateOf("") }

    LaunchedEffect(query, showQuarantined, uiState.vectorMemories.size) {
        viewModel.searchVectorMemories(query, includeQuarantined = showQuarantined)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("vector_memory_studio_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = glass.canvasDeep,
            border = BorderStroke(1.2.dp, glass.dockBorder),
            shadowElevation = 20.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                ProMaxSectionHeader(
                    icon = Icons.Default.Memory,
                    title = "Local Vector DB Studio",
                    subtitle = "${uiState.vectorStats.dimensions}-dim Room SQLite • ${uiState.vectorStats.totalVectors} vectors • ${uiState.vectorStats.approxSizeKb} KB on-device",
                    tint = ElectricCyan,
                    trailing = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Vector Studio")
                        }
                    }
                )

                // Live Telemetry Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveStatusBeacon(
                        label = "SEARCH ${String.format("%.2f", uiState.vectorStats.lastSearchLatencyMs)}ms",
                        tint = VerifiedMint,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                    LiveStatusBeacon(
                        label = "${uiState.vectorStats.pinnedCount} PINNED",
                        tint = SolarAmber,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                    LiveStatusBeacon(
                        label = "${uiState.vectorStats.preferenceCount} PREFS • ₹0 CLOUD",
                        tint = ElectricCyan,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }

                // Mode Switcher Tabs + Add Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0; showAddComposer = false },
                        label = { Text("Vector Search (${uiState.vectorMemories.size})") },
                        leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("vector_tab_search")
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1; showAddComposer = false },
                        label = { Text("Preferences (${uiState.userPreferences.size})") },
                        leadingIcon = { Icon(Icons.Default.Person, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("vector_tab_prefs")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = { showAddComposer = !showAddComposer },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricCyan.copy(alpha = 0.18f))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .testTag("vector_add_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (showAddComposer) Icons.Default.Close else Icons.Default.Add,
                            contentDescription = "Add memory or preference",
                            tint = ElectricCyan
                        )
                    }
                }

                // Inline Add Composer
                if (showAddComposer) {
                    SpatialGlassCard(
                        accentColor = if (activeTab == 0) ElectricCyan else SolarAmber,
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (activeTab == 0) {
                            Text("Index New On-Device Vector Memory", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("PROCEDURAL", "SEMANTIC", "PREFERENCE", "EPISODIC").forEach { cls ->
                                    FilterChip(selected = newClass == cls, onClick = { newClass = cls }, label = { Text(cls, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            OutlinedTextField(
                                value = newTitle,
                                onValueChange = { newTitle = it },
                                label = { Text("Memory Title *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("new_vector_title_input")
                            )
                            OutlinedTextField(
                                value = newContent,
                                onValueChange = { newContent = it },
                                label = { Text("Knowledge / Context * (Firewall protected)") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth().testTag("new_vector_content_input")
                            )
                            OutlinedTextField(
                                value = newTags,
                                onValueChange = { newTags = it },
                                label = { Text("Tags (comma separated)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    viewModel.storeVectorMemory(newTitle, newContent, newClass, newTags)
                                    newTitle = ""
                                    newContent = ""
                                    newTags = ""
                                    showAddComposer = false
                                },
                                enabled = newTitle.isNotBlank() && newContent.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().testTag("confirm_store_vector_btn")
                            ) {
                                Text("Embed 128-Dim Vector & Save Locally")
                            }
                        } else {
                            Text("Add Personal Context & Preference", style = MaterialTheme.typography.titleSmall, color = SolarAmber)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("STYLE", "WORKFLOW", "LANGUAGE", "PRIVACY", "PERSONAL_FACT").forEach { cat ->
                                    FilterChip(selected = prefCat == cat, onClick = { prefCat = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                            OutlinedTextField(
                                value = prefKey,
                                onValueChange = { prefKey = it },
                                label = { Text("Preference Name *") },
                                placeholder = { Text("e.g. Response Tone") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = prefVal,
                                onValueChange = { prefVal = it },
                                label = { Text("Personal Rule / Fact *") },
                                placeholder = { Text("e.g. Prefer concise steps with Gujarati greetings") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    viewModel.saveUserPreference(prefCat, prefKey, prefVal)
                                    prefKey = ""
                                    prefVal = ""
                                    showAddComposer = false
                                },
                                enabled = prefKey.isNotBlank() && prefVal.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Personal Context Locally")
                            }
                        }
                    }
                }

                // Tab 0: Semantic Hybrid Vector Search
                if (activeTab == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Semantic search (e.g. 'privacy firewall', 'sleek UI', 'offline')...") },
                            leadingIcon = { Icon(Icons.Default.Search, null, tint = ElectricCyan) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).testTag("vector_semantic_search_input")
                        )
                        FilterChip(
                            selected = showQuarantined,
                            onClick = { showQuarantined = !showQuarantined },
                            label = { Text("Quar.", style = MaterialTheme.typography.labelSmall) }
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (uiState.vectorSearchResults.isEmpty()) {
                            item {
                                SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("No matching vectors found for \"$query\".", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Try broader concepts like 'security', 'local', 'graph', or tap + to embed a new memory.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(uiState.vectorSearchResults, key = { it.entity.id }) { hit ->
                                VectorHitCard(
                                    hit = hit,
                                    showSimilarityBar = query.isNotBlank(),
                                    onTogglePin = { viewModel.togglePinVectorMemory(hit.entity.id, !hit.entity.isPinned) },
                                    onPromote = { viewModel.promoteVectorMemory(hit.entity) },
                                    onToggleQuarantine = { viewModel.toggleQuarantineVectorMemory(hit.entity.id, !hit.entity.isQuarantined) },
                                    onDelete = { viewModel.deleteVectorMemory(hit.entity.id) }
                                )
                            }
                        }
                    }
                } else {
                    // Tab 1: Personal Preferences & Context
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.userPreferences, key = { it.id }) { pref ->
                            UserPreferenceCard(
                                pref = pref,
                                onDelete = { viewModel.deleteUserPreference(pref.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VectorHitCard(
    hit: VectorSearchHit,
    showSimilarityBar: Boolean,
    onTogglePin: () -> Unit,
    onPromote: () -> Unit,
    onToggleQuarantine: () -> Unit,
    onDelete: () -> Unit
) {
    val entity = hit.entity
    val accent = when {
        entity.isQuarantined -> BiolumCoral
        entity.isPinned -> SolarAmber
        entity.memoryClass == "PREFERENCE" -> VerifiedMint
        else -> ElectricCyan
    }
    val pct = (hit.hybridScore * 100).toInt().coerceIn(1, 100)
    val cosPct = (hit.cosineScore * 100).toInt().coerceIn(0, 100)

    SpatialGlassCard(
        accentColor = accent,
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entity.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (entity.isQuarantined) "QUARANTINED" else "${entity.memoryClass} • ${entity.trustZone}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = entity.content,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (showSimilarityBar) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(hit.matchReason, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    Text("Hybrid $pct% • Cosine $cosPct%", style = MaterialTheme.typography.labelSmall, color = VerifiedMint, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { hit.hybridScore.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                    color = VerifiedMint,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Conf ${(entity.confidence * 100).toInt()}% • ${entity.evidenceCount}× reviewed • ${if (entity.agentId == null) "Project Shared" else "Private Mind"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = "Pin vector",
                        tint = if (entity.isPinned) SolarAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onPromote, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        contentDescription = "Promote trust zone",
                        tint = VerifiedMint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onToggleQuarantine, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = "Toggle quarantine",
                        tint = if (entity.isQuarantined) BiolumCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete vector",
                        tint = BiolumCoral.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UserPreferenceCard(
    pref: UserPreferenceContextEntity,
    onDelete: () -> Unit
) {
    SpatialGlassCard(
        accentColor = SolarAmber,
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Verified, null, tint = SolarAmber, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(pref.keyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(pref.category, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete preference", tint = BiolumCoral, modifier = Modifier.size(17.dp))
            }
        }
        Text(pref.valueText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
