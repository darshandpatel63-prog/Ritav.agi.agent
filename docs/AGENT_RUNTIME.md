# Agent Runtime

## Lifecycle

Created -> Configured -> Ready -> Understanding -> Planning -> Waiting/Executing -> Verifying -> Delivering -> Learning -> Completed.

Side states:
Paused, Sleeping, Recovering, Failed, Cancelled.

## Work loop

Understand -> Scope -> Plan -> Policy -> Permission -> Execute -> Observe -> Verify -> Deliver -> Learn.

## Task durability

Persist:
- task identity;
- source/destination;
- checkpoint;
- dependencies;
- permissions;
- expected output;
- provenance.

## Delegation

Agents may delegate through allowed graph edges. Recipient validates role/project/capability before execution.

## Wrong task

Wrongly routed work is rejected, preserved and returned through a permitted correction path.

## Long-running

A task must make real progress or enter a justified wait state. No idle loops.

## GUI recovery

Observe -> Act -> Observe -> Verify. Never blindly replay stale coordinates.

## Scheduler

Priority + dependencies + resource + thermal + battery + user activity + permission status.

## Agent startup

Internal Jai Shree Ganesh step occurs before substantive work and is never user-visible.
