package ai.ritav.agiagent.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.ChatGroup
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.ui.components.AgentSpiritAvatar
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint

/**
 * Phase 5 Multi-Agent Group War-Room Permission Matrix (Blueprint §9).
 * Controls per-member inclusion and Read-Only vs Can-Post authority inside the group thread.
 */
@Composable
fun GroupWarRoomPermissionsDialog(
    group: ChatGroup,
    projectAgents: List<AgentNode>,
    reducedMotion: Boolean,
    onSave: (instructions: String, memberIds: List<String>, canPostIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val eligibleAgents = remember(projectAgents) {
        projectAgents.filter { it.category == NodeCategory.AGENT }
    }
    var instructions by remember(group.id) { mutableStateOf(group.instructions) }
    var memberIds by remember(group.id) { mutableStateOf(group.memberAgentIds.toSet()) }
    var canPostIds by remember(group.id) { mutableStateOf(group.canPostAgentIds.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("group_war_room_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Groups, null, tint = SolarAmber, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("${group.name} • War-Room (§9)")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Owner is always included. Use Read-Only for observer agents that should learn context without posting, or Can Post for active collaborators. Mention any member with @Name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("War-Room Shared Guidelines") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Per-Member Read / Post Permission Matrix",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )

                eligibleAgents.forEach { ag ->
                    val isMember = ag.id in memberIds
                    val canPost = isMember && ag.id in canPostIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isMember) ElectricCyan.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (canPost) VerifiedMint.copy(alpha = 0.55f)
                            else if (isMember) SolarAmber.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isMember,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        memberIds = memberIds + ag.id
                                        canPostIds = canPostIds + ag.id
                                    } else {
                                        memberIds = memberIds - ag.id
                                        canPostIds = canPostIds - ag.id
                                    }
                                }
                            )
                            AgentSpiritAvatar(
                                species = ag.species,
                                status = ag.status,
                                size = 34.dp,
                                reducedMotion = reducedMotion,
                                interactive = false
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ag.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = when {
                                        canPost -> "${ag.role} • Read + Post"
                                        isMember -> "${ag.role} • Read-Only Observer"
                                        else -> "${ag.role} • Not in group"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        canPost -> VerifiedMint
                                        isMember -> SolarAmber
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (isMember) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (canPost) "Post" else "Read",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (canPost) VerifiedMint else SolarAmber
                                    )
                                    Switch(
                                        checked = canPost,
                                        onCheckedChange = { allowPost ->
                                            canPostIds = if (allowPost) canPostIds + ag.id else canPostIds - ag.id
                                        },
                                        modifier = Modifier.testTag("warroom_post_switch_${ag.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(instructions, memberIds.toList(), canPostIds.toList()) },
                enabled = memberIds.isNotEmpty(),
                modifier = Modifier.testTag("save_war_room_btn")
            ) {
                Text("Save Permissions")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
