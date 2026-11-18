# Tasks, Approvals and Recovery

## Task lifecycle

~~~text
Created
  ↓
Understanding
  ↓
Planning
  ↓
Waiting Permission / Waiting Dependency
  ↓
Executing
  ↓
Verifying
  ↓
Delivering
  ↓
Learning
  ↓
Completed
~~~

Additional states: Paused, Sleeping, Recovering, Failed, Cancelled.

## Durable task record

A task keeps:
- task ID;
- project ID;
- owner/assigned agent;
- original user instruction;
- normalized intent;
- dependencies;
- permission requests;
- checkpoint;
- expected outputs;
- output destinations;
- provenance;
- retry state.

## Approval wait

If a task needs permission:
- create a permission request ID;
- persist exact operation;
- persist checkpoint;
- continue independent work;
- notify coordinator/dependents as appropriate.

## Resume

After approval:
- validate that permission is still valid;
- validate current app/device state;
- restore checkpoint;
- continue from the next safe step.

## Recovery

Failures are classified:
- transient;
- external state changed;
- permission changed;
- resource constraint;
- permanent;
- unsafe.

Retry only when safe.

## Cancellation

User cancellation blocks new work, performs safe stop and records final state. Dependent tasks are informed.

## No forgotten work

A task cannot disappear merely because:
- agent changed;
- project view changed;
- app closed;
- user left;
- permission remained pending.

