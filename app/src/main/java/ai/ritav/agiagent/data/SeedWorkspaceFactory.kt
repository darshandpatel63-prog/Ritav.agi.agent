package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentPort
import ai.ritav.agiagent.domain.AgentSpecies
import ai.ritav.agiagent.domain.AgentStatus
import ai.ritav.agiagent.domain.ApprovalRequest
import ai.ritav.agiagent.domain.AuditEvent
import ai.ritav.agiagent.domain.ChatGroup
import ai.ritav.agiagent.domain.ChatMessage
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.GraphWire
import ai.ritav.agiagent.domain.GroupFrame
import ai.ritav.agiagent.domain.LocalModelManifest
import ai.ritav.agiagent.domain.MemoryClass
import ai.ritav.agiagent.domain.MemoryRecord
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.ProjectBridge
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.domain.TaskItem
import ai.ritav.agiagent.domain.TaskLifecycleState
import ai.ritav.agiagent.domain.TrustZone
import ai.ritav.agiagent.domain.UserAccountProfile
import ai.ritav.agiagent.domain.WebsiteCapability
import ai.ritav.agiagent.domain.WorkspaceSnapshot

object SeedWorkspaceFactory {
    fun createInitialWorkspace(): WorkspaceSnapshot {
        val now = System.currentTimeMillis()
        val p1 = Project(
            id = "proj_studio",
            name = "Ritav Launchpad",
            description = "Primary local-first multi-agent workspace with Blueprint routing, approvals, and verified memory.",
            instructions = "Execute tasks safely on-device, verify outputs before delivery, and request explicit permission for external actions.",
            isLocalOnly = false,
            autoSwitchOnLimit = false,
            createdAtMs = now - 3600_000L
        )
        val p2 = Project(
            id = "proj_vault",
            name = "Private Vault (LOCAL-ONLY)",
            description = "Strict air-gapped local project. Zero external network egress permitted.",
            instructions = "Never transmit any prompt, document, or artifact outside local device storage.",
            isLocalOnly = true,
            autoSwitchOnLimit = false,
            createdAtMs = now - 1800_000L
        )

        val agentCeo = AgentNode(
            id = "ag_aria",
            projectId = p1.id,
            name = "Aurelia",
            role = "CEO Coordinator",
            species = AgentSpecies.AURELIA_ORB,
            personalInstructions = "Break goals into verified workstreams, coordinate connected specialists, and never self-grant permissions.",
            status = AgentStatus.READY,
            currentTaskSummary = "Ready to orchestrate or review team deliverables",
            progress = 0f,
            x = 240f,
            y = 120f,
            resourceCpuPct = 14,
            canSpawnAgents = true,
            canCreateProjects = true,
            capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH, WebsiteCapability.DRAFT)
        )
        val agentCode = AgentNode(
            id = "ag_koda",
            projectId = p1.id,
            name = "Koda",
            role = "Lead Developer",
            species = AgentSpecies.PIXEL_SPROUT,
            personalInstructions = "Write clean, memory-safe Kotlin & Rust modules with deterministic unit verification.",
            status = AgentStatus.READY,
            currentTaskSummary = "Ready for Kotlin, Rust & API development tasks",
            progress = 0f,
            x = 60f,
            y = 410f,
            resourceCpuPct = 22,
            capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.EDIT, WebsiteCapability.DRAFT)
        )
        val agentDesign = AgentNode(
            id = "ag_lumi",
            projectId = p1.id,
            name = "Lumi",
            role = "UI/UX Designer",
            species = AgentSpecies.PRISM_FOX,
            personalInstructions = "Craft adaptive Material 3 & spatial 3D interfaces with accessible 48dp touch ergonomics.",
            status = AgentStatus.READY,
            currentTaskSummary = "Polishing animated avatar rig",
            progress = 1.0f,
            x = 420f,
            y = 410f,
            resourceCpuPct = 7,
            capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.DRAFT)
        )
        val agentSec = AgentNode(
            id = "ag_aegis",
            projectId = p1.id,
            name = "Aegis",
            role = "Security Guardian",
            species = AgentSpecies.AEGIS_CUB,
            personalInstructions = "Enforce Zero-Trust authority, Sensitive-Info Firewall, and prompt-injection isolation.",
            status = AgentStatus.WAITING_PERMISSION,
            currentTaskSummary = "Awaiting site permission for github.com",
            progress = 0.45f,
            x = 240f,
            y = 700f,
            resourceCpuPct = 9,
            hasPendingApproval = true,
            capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH)
        )
        val outputNode = AgentNode(
            id = "node_out_1",
            projectId = p1.id,
            name = "Verified Delivery",
            role = "Output Sink",
            species = AgentSpecies.BOT_PUFF,
            category = NodeCategory.OUTPUT,
            personalInstructions = "Collects verified project artifacts and routes only to authorized destinations.",
            status = AgentStatus.COMPLETED,
            currentTaskSummary = "2 verified deliverables ready",
            progress = 1.0f,
            x = 240f,
            y = 980f,
            resourceCpuPct = 1,
            inputPorts = listOf(
                AgentPort("in_out", "Output", PortType.OUTPUT, true),
                AgentPort("in_data", "Data", PortType.DATA, true)
            ),
            outputPorts = emptyList()
        )

        val vaultAgent = AgentNode(
            id = "ag_nova",
            projectId = p2.id,
            name = "Nova",
            role = "Offline Researcher",
            species = AgentSpecies.LUMA_OWL,
            personalInstructions = "Operate strictly offline on local device NPU/CPU. Zero external calls.",
            status = AgentStatus.SLEEPING,
            currentTaskSummary = "Sleep timer active (3h 40m)",
            progress = 0.5f,
            x = 200f,
            y = 220f,
            resourceCpuPct = 2,
            sleepMinutesRemaining = 220,
            providerType = ProviderType.ON_DEVICE_LOCAL
        )

        val wires = listOf(
            GraphWire(
                id = "w_1",
                projectId = p1.id,
                sourceNodeId = agentCeo.id,
                sourcePortId = "out_task",
                targetNodeId = agentCode.id,
                targetPortId = "in_task",
                portType = PortType.TASK,
                label = "Build Tasks"
            ),
            GraphWire(
                id = "w_2",
                projectId = p1.id,
                sourceNodeId = agentCeo.id,
                sourcePortId = "out_msg",
                targetNodeId = agentDesign.id,
                targetPortId = "in_msg",
                portType = PortType.MESSAGE,
                label = "Design Brief"
            ),
            GraphWire(
                id = "w_3",
                projectId = p1.id,
                sourceNodeId = agentCode.id,
                sourcePortId = "out_out",
                targetNodeId = agentSec.id,
                targetPortId = "in_data",
                portType = PortType.DATA,
                label = "Security Review"
            ),
            GraphWire(
                id = "w_4",
                projectId = p1.id,
                sourceNodeId = agentDesign.id,
                sourcePortId = "out_out",
                targetNodeId = agentSec.id,
                targetPortId = "in_data",
                portType = PortType.DATA,
                label = "UI Assets"
            ),
            GraphWire(
                id = "w_5",
                projectId = p1.id,
                sourceNodeId = agentSec.id,
                sourcePortId = "out_out",
                targetNodeId = outputNode.id,
                targetPortId = "in_out",
                portType = PortType.OUTPUT,
                label = "Verified Bundle"
            )
        )

        val frames = listOf(
            GroupFrame(
                id = "frame_core",
                projectId = p1.id,
                title = "Core Engineering & Design Squad",
                x = 24f,
                y = 355f,
                width = 650f,
                height = 285f,
                accentHex = 0xFF00E5CC
            )
        )

        val groups = listOf(
            ChatGroup(
                id = "grp_launch",
                projectId = p1.id,
                name = "Launch War-Room",
                instructions = "Collaborate across Coordinator, Developer, Designer, and Security Guardian.",
                memberAgentIds = listOf(agentCeo.id, agentCode.id, agentDesign.id, agentSec.id),
                canPostAgentIds = listOf(agentCeo.id, agentCode.id, agentDesign.id, agentSec.id)
            )
        )

        val messages = listOf(
            ChatMessage(
                id = "m_1",
                projectId = p1.id,
                threadId = agentCeo.id,
                isGroupThread = false,
                senderId = agentCeo.id,
                senderName = agentCeo.name,
                senderRole = agentCeo.role,
                senderSpecies = agentCeo.species,
                isUser = false,
                content = "Welcome to Ritav.Agi-agent.ai! All workspaces run 100% locally on your device CPU/GPU/NPU and SQLite storage. Tap any agent node on the Blueprint Graph, or ask me to orchestrate a task.",
                timestampMs = now - 600_000L,
                provenanceTag = "On-Device Local Runtime"
            ),
            ChatMessage(
                id = "m_2",
                projectId = p1.id,
                threadId = "grp_launch",
                isGroupThread = true,
                senderId = agentCode.id,
                senderName = agentCode.name,
                senderRole = agentCode.role,
                senderSpecies = agentCode.species,
                isUser = false,
                content = "Room local checkpoint engine is active. Zero cloud database traffic detected.",
                timestampMs = now - 300_000L,
                provenanceTag = "On-Device Local Runtime"
            ),
            ChatMessage(
                id = "m_3",
                projectId = p1.id,
                threadId = "grp_launch",
                isGroupThread = true,
                senderId = agentSec.id,
                senderName = agentSec.name,
                senderRole = agentSec.role,
                senderSpecies = agentSec.species,
                isUser = false,
                content = "Sensitive-Info Firewall & Project Isolation verified. Waiting for your explicit approval on github.com read/search capability — independent agent work continues uninterrupted.",
                timestampMs = now - 120_000L,
                provenanceTag = "Zero-Trust Guard"
            )
        )

        val tasks = listOf(
            TaskItem(
                id = "t_1",
                projectId = p1.id,
                assignedAgentId = agentCeo.id,
                title = "Coordinate multi-device release pipeline",
                expectedRole = "CEO Coordinator",
                state = TaskLifecycleState.EXECUTING,
                checkpoint = "Checkpoint #4 — Android & Rust workflow manifest validated",
                nextStep = "Verify SHA-256 digest matrix",
                progress = 0.68f,
                createdAtMs = now - 900_000L
            ),
            TaskItem(
                id = "t_2",
                projectId = p1.id,
                assignedAgentId = agentCode.id,
                title = "Verify local-first Room snapshot recovery",
                expectedRole = "Lead Developer",
                state = TaskLifecycleState.VERIFYING,
                checkpoint = "Checkpoint #7 — Schema v1 roundtrip passed",
                nextStep = "Deliver verified checksum to Aegis",
                progress = 0.82f,
                createdAtMs = now - 500_000L
            ),
            TaskItem(
                id = "t_3",
                projectId = p1.id,
                assignedAgentId = agentSec.id,
                title = "Inspect GitHub Actions workflow permissions",
                expectedRole = "Security Guardian",
                state = TaskLifecycleState.WAITING_PERMISSION,
                checkpoint = "Paused cleanly before external browser read",
                nextStep = "Resume upon explicit user approval",
                progress = 0.45f,
                createdAtMs = now - 250_000L
            )
        )

        val approvals = listOf(
            ApprovalRequest(
                id = "apr_1",
                projectId = p1.id,
                projectName = p1.name,
                agentId = agentSec.id,
                agentName = agentSec.name,
                taskTitle = "Inspect GitHub Actions workflow permissions",
                targetName = "Browser -> github.com",
                requestedAction = "Read & Search repository workflow runs (read-only)",
                reason = "Verify workflow permissions and SHA-256 release digests without write access.",
                riskLevel = "Medium (External Origin)",
                requestedCapabilities = listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH),
                timestampMs = now - 180_000L
            )
        )

        val connectors = listOf(
            ConnectorEntry(
                id = "conn_browser",
                projectId = p1.id,
                name = "Ritav Scoped Browser",
                kind = "Browser",
                originOrPackage = "browser://scoped-sandbox",
                status = ConnectorStatus.CONNECTED,
                capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH, WebsiteCapability.NAVIGATE),
                assignedAgentIds = listOf(agentCeo.id, agentSec.id)
            ),
            ConnectorEntry(
                id = "conn_gh",
                projectId = p1.id,
                name = "github.com",
                kind = "Website",
                originOrPackage = "https://github.com",
                status = ConnectorStatus.PENDING_CONSENT,
                capabilities = listOf(WebsiteCapability.READ, WebsiteCapability.SEARCH),
                assignedAgentIds = listOf(agentSec.id)
            )
        )

        val memories = listOf(
            MemoryRecord(
                id = "mem_1",
                projectId = p1.id,
                agentId = agentCode.id,
                memoryClass = MemoryClass.PROCEDURAL,
                trustZone = TrustZone.VERIFIED,
                title = "Atomic Checkpoint Before Thermal Throttle",
                mechanism = "Persist Room state before lowering concurrency so sleeping tasks resume cleanly without duplicate actions.",
                confidence = 0.96f,
                evidenceCount = 12,
                updatedAtMs = now - 400_000L
            ),
            MemoryRecord(
                id = "mem_2",
                projectId = p1.id,
                agentId = agentSec.id,
                memoryClass = MemoryClass.SEMANTIC,
                trustZone = TrustZone.ACTIVE,
                title = "Effective Authority Intersection",
                mechanism = "Action executes only if User, Project, Agent, Connector, OS, and Safety Policy all permit the capability.",
                confidence = 0.99f,
                evidenceCount = 24,
                updatedAtMs = now - 200_000L
            ),
            MemoryRecord(
                id = "mem_3",
                projectId = p1.id,
                agentId = agentDesign.id,
                memoryClass = MemoryClass.EPISODIC,
                trustZone = TrustZone.VALIDATED,
                title = "Adaptive Tablet Navigation Rail Layout",
                mechanism = "Switching from bottom NavigationBar to side NavigationRail above 600dp maximizes vertical Blueprint canvas area.",
                confidence = 0.91f,
                evidenceCount = 6,
                updatedAtMs = now - 100_000L
            )
        )

        val bridges = listOf(
            ProjectBridge(
                id = "br_1",
                sourceProjectId = p1.id,
                sourceAgentId = agentSec.id,
                targetProjectId = p2.id,
                targetAgentId = vaultAgent.id,
                allowedType = PortType.STATUS,
                purpose = "One-way security health summary (no files or secrets)",
                expiresLabel = "24h Scoped Bridge",
                active = true
            )
        )

        val localModels = listOf(
            LocalModelManifest(
                id = "ritav-core-nano-3b",
                name = "Ritav Local Core 3B (INT4)",
                version = "2.1.0-local",
                runtime = "On-Device NNAPI / Vulkan",
                accelerator = "CPU + GPU + NPU",
                sizeMb = 1850,
                sha256Short = "",
                isLatest = false,
                isInstalledLocally = false,
                verifiedIntegrity = false,
                sharedWithRitavEcosystem = false
            ),
            LocalModelManifest(
                id = "ritav-vision-edge-2b",
                name = "Ritav Vision Edge 2B (GGUF)",
                version = "2.0.4-edge",
                runtime = "Local Edge Runtime",
                accelerator = "GPU / CPU",
                sizeMb = 1280,
                sha256Short = "",
                isLatest = false,
                isInstalledLocally = false,
                verifiedIntegrity = false,
                sharedWithRitavEcosystem = false
            )
        )

        val audits = listOf(
            AuditEvent(
                id = "aud_1",
                projectId = p1.id,
                category = "SECURITY",
                summary = "Zero-Trust Local Workspace initialized (Room SQLite + Android Keystore Vault).",
                provenance = "Device Local Boot",
                timestampMs = now - 500_000L,
                severity = "INFO"
            ),
            AuditEvent(
                id = "aud_2",
                projectId = p1.id,
                category = "ISOLATION",
                summary = "Project isolation active between 'Ritav Launchpad' and 'Private Vault (LOCAL-ONLY)'.",
                provenance = "Policy Engine",
                timestampMs = now - 200_000L,
                severity = "INFO"
            )
        )

        return WorkspaceSnapshot(
            projects = listOf(p1, p2),
            activeProjectId = p1.id,
            agents = listOf(agentCeo, agentCode, agentDesign, agentSec, outputNode, vaultAgent),
            wires = wires,
            frames = frames,
            groups = groups,
            messages = messages,
            tasks = tasks,
            approvals = approvals,
            connectors = connectors,
            memories = memories,
            bridges = bridges,
            audits = audits,
            apiKeys = emptyList(),
            localModels = localModels,
            accountProfile = UserAccountProfile()
        )
    }
}
