package ai.ritav.agiagent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.ProjectBridge
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

@Composable
fun CreateAgentDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, AgentSpecies, String, NodeCategory, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var selectedSpecies by remember { mutableStateOf(AgentSpecies.PIXEL_SPROUT) }
    var isOutputNode by remember { mutableStateOf(false) }
    var canSpawn by remember { mutableStateOf(false) }

    val roleSuggestions = listOf("Developer", "Designer", "Security", "Researcher", "CEO", "QA Reviewer", "Automation", "Game Co-Play")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create User-Owned Agent") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Blueprint §65: You define the agent's identity & role. No forced CEO hierarchy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Cute Animated Avatar Species Carousel
                Text("Choose Cute Animated Avatar", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AgentSpecies.entries.forEach { species ->
                        val active = species == selectedSpecies
                        Surface(
                            modifier = Modifier
                                .clickable { selectedSpecies = species }
                                .testTag("species_${species.name}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) Color(species.accentHex).copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Color(species.accentHex) else MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AgentSpiritAvatar(species = species, status = AgentStatus.READY, size = 44.dp, interactive = false)
                                Text(species.displayName, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Agent Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_agent_name_input")
                )

                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role / Post * (e.g. Developer, CEO, Custom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_agent_role_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    roleSuggestions.forEach { preset ->
                        FilterChip(
                            selected = role.equals(preset, ignoreCase = true),
                            onClick = { role = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Private Agent Instructions") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = canSpawn, onCheckedChange = { canSpawn = it })
                    Text("Authorize Agent Factory spawning", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isOutputNode, onCheckedChange = { isOutputNode = it })
                    Text("Create as Explicit Output Node", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        name,
                        if (isOutputNode && role.isBlank()) "Output Sink" else role,
                        selectedSpecies,
                        instructions,
                        if (isOutputNode) NodeCategory.OUTPUT else NodeCategory.AGENT,
                        canSpawn
                    )
                },
                enabled = name.isNotBlank() && (role.isNotBlank() || isOutputNode),
                modifier = Modifier.testTag("confirm_create_agent_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CeoAgentFactoryDialog(
    onDismiss: () -> Unit,
    onLaunchFactory: (String) -> Unit
) {
    var goal by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CEO Agent Factory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Describe your project goal. An authorized Coordinator will spawn a connected specialist team, typed wires, Group Frame, and Group Chat within strict safety limits (cannot self-grant permissions).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text("Project Goal Prompt") },
                    placeholder = { Text("e.g. Build a cross-platform mobile game & QA pipeline") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("ceo_factory_goal_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onLaunchFactory(goal) },
                enabled = goal.isNotBlank(),
                modifier = Modifier.testTag("confirm_ceo_factory_btn")
            ) {
                Text("Spawn Team")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ProjectSwitcherDialog(
    projects: List<Project>,
    activeProjectId: String,
    onDismiss: () -> Unit,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, String, String, Boolean) -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var instr by remember { mutableStateOf("") }
    var localOnly by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "Create Isolated Project" else "Projects (Strict Isolation)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!creating) {
                    projects.forEach { proj ->
                        val active = proj.id == activeProjectId
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onSelectProject(proj.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) ElectricCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) ElectricCyan else MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(proj.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (proj.isLocalOnly) "LOCAL-ONLY" else "Local-First",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (proj.isLocalOnly) VerifiedMint else SolarAmber
                                    )
                                }
                                Text(proj.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { creating = true },
                        modifier = Modifier.fillMaxWidth().testTag("new_project_toggle_btn")
                    ) {
                        Text("+ New Isolated Project")
                    }
                } else {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = instr, onValueChange = { instr = it }, label = { Text("Project Instructions") }, modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LOCAL-ONLY Mode", style = MaterialTheme.typography.titleSmall)
                            Text("Blocks all external BYOK network egress.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = localOnly, onCheckedChange = { localOnly = it })
                    }
                }
            }
        },
        confirmButton = {
            if (creating) {
                Button(onClick = { onCreateProject(name, desc, instr, localOnly) }, enabled = name.isNotBlank()) {
                    Text("Create")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (creating) creating = false else onDismiss() }) {
                Text(if (creating) "Back" else "Close")
            }
        }
    )
}

@Composable
fun CloneProjectDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onClone: (String, Boolean) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var preserveWires by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copy Graph to New Project (§30)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Clones $selectedCount agent(s) into a fresh isolated project. Old external app/site connections are automatically stripped for security.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Project Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = preserveWires, onCheckedChange = { preserveWires = it })
                    Text("Preserve selected internal agent wires", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onClone(newName, preserveWires) }, enabled = newName.isNotBlank()) {
                Text("Clone")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CrossProjectBridgeDialog(
    projects: List<Project>,
    activeProjectId: String,
    existingBridges: List<ProjectBridge>,
    onDismiss: () -> Unit,
    onCreateBridge: (String, String, PortType) -> Unit
) {
    val others = projects.filter { it.id != activeProjectId }
    var targetId by remember { mutableStateOf(others.firstOrNull()?.id.orEmpty()) }
    var purpose by remember { mutableStateOf("") }
    var portType by remember { mutableStateOf(PortType.STATUS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cross-Project Bridges (§11)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Projects are strictly isolated by default. A Bridge grants explicit, scoped transfer for one data type only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (existingBridges.isNotEmpty()) {
                    Text("Active Bridges:", style = MaterialTheme.typography.labelLarge)
                    existingBridges.forEach { b ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                Text("${b.allowedType.label} • ${b.expiresLabel}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                                Text(b.purpose, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    Text("Target Project:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        others.forEach { p ->
                            FilterChip(selected = p.id == targetId, onClick = { targetId = p.id }, label = { Text(p.name) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(PortType.STATUS, PortType.OUTPUT, PortType.DATA, PortType.MESSAGE).forEach { pt ->
                            FilterChip(selected = pt == portType, onClick = { portType = pt }, label = { Text(pt.label) })
                        }
                    }
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it },
                        label = { Text("Explicit Purpose *") },
                        placeholder = { Text("e.g. Share final verified summary only") },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("Create a second project to configure explicit bridges.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (others.isNotEmpty()) {
                Button(onClick = { onCreateBridge(targetId, purpose, portType) }, enabled = purpose.isNotBlank() && targetId.isNotBlank()) {
                    Text("Create Bridge")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
