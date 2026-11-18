# Event Model

## Event envelope

~~~text
eventId
eventType
schemaVersion
projectId
agentId
taskId
source
payload
provenance
timestamp
requestId
~~~

## Important events

ProjectCreated/Deleted, AgentCreated/Updated, AgentPaused/Resumed, GroupCreated/Deleted, EdgeCreated/Deleted, TaskCreated/Assigned/Started/Blocked/Completed/Cancelled, PermissionRequested/Granted/Denied/Revoked, ConnectorConnected/Disconnected, ToolStarted/Completed/Failed, CheckpointCreated, OutputProduced, LearningCandidateCreated, SkillVerified, DeviceHealthChanged, ThermalPause, SleepStarted/Ended.

## Idempotency

Retryable requests need stable IDs so a retry does not duplicate an external side effect.

## Ordering

Events should be correlated by task and project. External UI ordering cannot be treated as authoritative.

## Audit

Security-relevant events remain auditable according to retention policy.
