# Core Data Model

## Workspace

Contains projects, global policies, device profile, model registry and global audit references.

## Project

~~~text
Project {
  id
  name
  description
  instructions
  agentIds[]
  groupIds[]
  taskIds[]
  connectorIds[]
  outputIds[]
  bridgeIds[]
  memoryScope
  resourcePolicy
  schedule
}
~~~

## Agent

~~~text
Agent {
  id
  projectRefs[]
  name
  role
  personalInstructions
  modelRef
  memoryScope
  inputPorts[]
  outputPorts[]
  connectionRefs[]
  permissions
  queue
  schedule
  resourcePolicy
  status
}
~~~

## Group

Contains project ID, members, instructions, read/post policy, cross-group links and history.

## Edge

Contains stable source/destination node/port IDs, type, allowed classes, filters/transforms, project bridge and permission references.

## Task

Contains stable task ID, project, source, owner/assigned agent, intent, dependencies, state, checkpoint, permissions, outputs and provenance.

## Permission

Contains subject, project, agent, connector, capability, scope, mode, expiry and revocation.

## Memory

Contains memory type, content, evidence, confidence, source/provenance, validation, contradictions and retention.
