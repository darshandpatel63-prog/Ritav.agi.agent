# Output Routing and Anti-Misdelivery

## Message envelope

~~~text
messageId
taskId
sourceProjectId
sourceAgentId
sourcePort
destinationProjectId
destinationAgentId
destinationPort
type
sensitivity
provenance
permissionContext
parentMessageIds
createdAt
~~~

## Destination verification

Before delivery:
1. identify intended target;
2. validate graph edge;
3. validate project;
4. validate role/capability;
5. validate destination permission;
6. validate schema/type;
7. deliver;
8. acknowledge;
9. audit.

## Fan-out

One agent may send distinct outputs to multiple authorized destinations. Each branch retains the original task lineage.

## Fan-in

Many agents may feed one coordinator. The coordinator must keep the source identity of each input.

## Wrong routing

A recipient can reject a mismatched task. Rejection is not silent:
- original task preserved;
- mismatch reason recorded;
- corrected route suggested;
- upstream informed.

## Example

A Common Agent sends a WhatsApp client-message command to a YouTube Agent.

YouTube Agent checks:
- project;
- task;
- role;
- capability;
- message type.

If not YouTube work, it refuses to send and routes the task to the appropriate permitted coordinator.

This protects against fast accidental cross-tool execution.

## Cross-project

Cross-project delivery requires an explicit bridge.

## Manual output routing

User selection of an output destination is authoritative intent but remains subject to permission and project-isolation checks.
