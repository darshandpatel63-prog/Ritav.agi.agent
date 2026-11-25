package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.GroupFrame
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Versioned portable Blueprint Workflow JSON format (Section 3.5 & 9.5).
 * Strictly strips all API keys, secrets, and runtime tokens before serialization.
 */
@Serializable
data class RitavWorkflowBundleV1(
    val schemaVersion: Int = 1,
    val format: String = "ritav.workflow.v1",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val projectName: String,
    val projectGoal: String,
    val isLocalOnly: Boolean = true,
    val nodes: List<AgentNode>,
    val wires: List<GraphWire>,
    val frames: List<GroupFrame> = emptyList()
)

data class ImportedWorkflowBundle(
    val bundle: RitavWorkflowBundleV1,
    val remappedNodes: List<AgentNode>,
    val remappedWires: List<GraphWire>,
    val remappedFrames: List<GroupFrame>,
    val warnings: List<String> = emptyList()
)

object WorkflowPortabilityManager {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * Exports a project's Blueprint Graph into a clean, secret-free JSON bundle.
     */
    fun exportProjectWorkflowJson(
        project: Project,
        nodes: List<AgentNode>,
        wires: List<GraphWire>,
        frames: List<GroupFrame>
    ): Result<String> = runCatching {
        val sanitizedNodes = nodes.map { node ->
            val safeConfig = node.nodeConfig.filterKeys { key ->
                val lower = key.lowercase()
                !lower.contains("secret") &&
                    !lower.contains("token") &&
                    !lower.contains("password") &&
                    !lower.contains("apikey") &&
                    lower != "connectorid"
            }.mapValues { (_, v) ->
                if (!SecurityEngine.inspectOutboundText(v).allowed) "[REDACTED_BY_FIREWALL]" else v
            }
            node.copy(
                status = AgentStatus.READY,
                progress = 0f,
                hasPendingApproval = false,
                assignedKeyId = null, // Never bind private key IDs in portable workflow exports
                nodeConfig = safeConfig
            )
        }
        val sanitizedWires = wires.map { it.copy(isActivePulse = false) }
        val bundle = RitavWorkflowBundleV1(
            schemaVersion = 1,
            projectName = project.name,
            projectGoal = project.instructions,
            isLocalOnly = project.isLocalOnly,
            nodes = sanitizedNodes,
            wires = sanitizedWires,
            frames = frames
        )
        val encoded = prettyJson.encodeToString(bundle)
        // Double-check Zero-Trust Secret Firewall before leaving the app
        val firewall = SecurityEngine.inspectOutboundText(encoded)
        if (!firewall.allowed) {
            error("Export blocked by Secret Firewall: ${firewall.reason}")
        }
        encoded
    }

    /**
     * Validates and parses an imported Ritav Workflow JSON bundle, remapping all node/wire/frame IDs
     * to prevent collisions inside [targetProjectId].
     */
    fun parseAndValidateImport(
        rawJson: String,
        targetProjectId: String
    ): Result<ImportedWorkflowBundle> = runCatching {
        require(rawJson.isNotBlank()) { "Workflow JSON is empty." }
        require(rawJson.length <= 2_000_000) { "Workflow JSON exceeds 2MB safety limit." }

        val bundle = prettyJson.decodeFromString<RitavWorkflowBundleV1>(rawJson)
        require(bundle.schemaVersion == 1) { "Unsupported workflow schema version: ${bundle.schemaVersion}" }
        require(bundle.nodes.isNotEmpty()) { "Imported workflow contains zero nodes." }

        val warnings = mutableListOf<String>()
        val idMap = mutableMapOf<String, String>()

        val remappedNodes = bundle.nodes.map { node ->
            val newId = "imp_node_${UUID.randomUUID().toString().take(8)}"
            idMap[node.id] = newId
            val cleanConfig = node.nodeConfig.filterKeys { key ->
                val lower = key.lowercase()
                !lower.contains("secret") && !lower.contains("token") && !lower.contains("password")
            }
            node.copy(
                id = newId,
                projectId = targetProjectId,
                status = AgentStatus.READY,
                progress = 0f,
                hasPendingApproval = false,
                assignedKeyId = null,
                nodeConfig = cleanConfig
            )
        }

        val remappedWires = bundle.wires.mapNotNull { wire ->
            val newSrc = idMap[wire.sourceNodeId]
            val newDst = idMap[wire.targetNodeId]
            if (newSrc == null || newDst == null || newSrc == newDst) {
                warnings.add("Skipped orphan/self wire '${wire.label.ifBlank { wire.id }}'.")
                null
            } else {
                wire.copy(
                    id = "imp_wire_${UUID.randomUUID().toString().take(8)}",
                    projectId = targetProjectId,
                    sourceNodeId = newSrc,
                    targetNodeId = newDst,
                    isActivePulse = false
                )
            }
        }

        val remappedFrames = bundle.frames.map { fr ->
            fr.copy(
                id = "imp_frame_${UUID.randomUUID().toString().take(8)}",
                projectId = targetProjectId
            )
        }

        ImportedWorkflowBundle(
            bundle = bundle,
            remappedNodes = remappedNodes,
            remappedWires = remappedWires,
            remappedFrames = remappedFrames,
            warnings = warnings
        )
    }
}
