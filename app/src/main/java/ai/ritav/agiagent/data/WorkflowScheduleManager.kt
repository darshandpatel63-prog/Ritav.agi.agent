package ai.ritav.agiagent.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.domain.AuditEvent
import ai.ritav.agiagent.domain.NodeCategory
import ai.ritav.agiagent.domain.WorkflowRunStatus
import ai.ritav.agiagent.notifications.RitavNotificationCategory
import ai.ritav.agiagent.notifications.RitavNotificationManager
import ai.ritav.agiagent.security.KeystoreSecretVault
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Real AndroidX WorkManager durable background scheduler for SCHEDULE_TRIGGER workflow nodes.
 * Survives app restarts and device reboots cleanly within Android's real battery/OS boundaries
 * (minimum periodic interval = 15 minutes).
 */
object WorkflowScheduleManager {
    const val KEY_PROJECT_ID = "project_id"
    const val KEY_NODE_ID = "node_id"
    const val KEY_TRIGGER_PAYLOAD = "trigger_payload"
    const val MIN_PERIODIC_MINUTES = 15L

    private fun uniqueWorkName(projectId: String, nodeId: String): String =
        "ritav_wf_schedule_${projectId}_$nodeId"

    fun schedulePeriodicWorkflow(
        context: Context,
        projectId: String,
        nodeId: String,
        intervalMinutes: Long,
        triggerPayload: String
    ): Long {
        val safeMinutes = intervalMinutes.coerceAtLeast(MIN_PERIODIC_MINUTES)
        val input = Data.Builder()
            .putString(KEY_PROJECT_ID, projectId)
            .putString(KEY_NODE_ID, nodeId)
            .putString(KEY_TRIGGER_PAYLOAD, triggerPayload.ifBlank { "Scheduled durable trigger run" })
            .build()

        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<WorkflowScheduleWorker>(safeMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInputData(input)
            .addTag("ritav_workflow_schedule")
            .addTag("project_$projectId")
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            uniqueWorkName(projectId, nodeId),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        return safeMinutes
    }

    fun cancelScheduledWorkflow(context: Context, projectId: String, nodeId: String) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(uniqueWorkName(projectId, nodeId))
    }
}

class WorkflowScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val projectId = inputData.getString(WorkflowScheduleManager.KEY_PROJECT_ID) ?: return Result.failure()
        val nodeId = inputData.getString(WorkflowScheduleManager.KEY_NODE_ID)
            ?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val triggerPayload = inputData.getString(WorkflowScheduleManager.KEY_TRIGGER_PAYLOAD)
            ?: "Scheduled durable trigger run"

        val db = RitavLocalDatabase.getInstance(applicationContext)
        val workspaceRepo = LocalWorkspaceRepository(db.workspaceDao())
        val vectorRepo = LocalVectorMemoryRepository(db.vectorMemoryDao())
        val vault = KeystoreSecretVault(applicationContext)
        val aiRepo = LocalAndByokIntelligenceRepository(applicationContext, vault)
        val engine = WorkflowExecutionEngine(applicationContext, aiRepo, vectorRepo)

        val snapshot = workspaceRepo.loadOrSeed { SeedWorkspaceFactory.createInitialWorkspace() }
        val project = snapshot.projects.firstOrNull { it.id == projectId } ?: return Result.success()
        val nodes = snapshot.agents.filter { it.projectId == project.id }
        val wires = snapshot.wires.filter { it.projectId == project.id }
        if (nodes.none { it.id == nodeId && it.category == NodeCategory.SCHEDULE_TRIGGER }) {
            // The persisted schedule may outlive its graph node. Never fall back to all roots.
            return Result.failure()
        }

        val outcome = engine.executeGraph(
            project = project,
            nodes = nodes,
            wires = wires,
            initialInput = triggerPayload,
            availableKeys = snapshot.apiKeys,
            autoSwitchOnLimit = project.autoSwitchOnLimit,
            reducedMotion = true,
            isCancelled = { isStopped },
            onNodeActive = { _, _, _ -> },
            onNodeDone = { _, _, _ -> },
            onWirePacket = { _ -> },
            allProjects = snapshot.projects,
            allWorkspaceNodes = snapshot.agents,
            allWorkspaceWires = snapshot.wires,
            vault = vault,
            savedIntegrations = snapshot.savedIntegrations,
            startNodeIds = setOf(nodeId)
        )

        val updatedSnapshot = snapshot.copy(
            workflowRuns = (listOf(outcome.run) + snapshot.workflowRuns).take(40),
            workflowCheckpoints = if (outcome.savedCheckpoint != null) {
                (listOf(outcome.savedCheckpoint) + snapshot.workflowCheckpoints.filterNot { it.runId == outcome.savedCheckpoint.runId }).take(15)
            } else {
                snapshot.workflowCheckpoints
            },
            audits = listOf(
                AuditEvent(
                    id = "aud_${UUID.randomUUID().toString().take(6)}",
                    projectId = project.id,
                    category = "WORKFLOW_SCHEDULE",
                    summary = "Scheduled WorkManager run ${outcome.run.id} finished: ${outcome.run.status.label} (${outcome.run.steps.size} steps).",
                    provenance = "WorkflowScheduleWorker",
                    timestampMs = System.currentTimeMillis(),
                    severity = if (outcome.run.status == WorkflowRunStatus.FAILED) "WARN" else "INFO"
                )
            ) + snapshot.audits
        )
        workspaceRepo.saveWorkspace(updatedSnapshot)

        RitavNotificationManager.postNotification(
            context = applicationContext,
            category = RitavNotificationCategory.AGENT_REPLIES,
            title = "Scheduled Run ${outcome.run.status.label} • ${project.name}",
            body = "${outcome.run.steps.size} step(s) ran via WorkManager (${outcome.run.executionLocationSummary})."
        )
        return Result.success()
    }
}
