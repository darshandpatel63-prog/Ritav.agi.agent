# Device Adaptation and Resource Governor

## Capability profile

At install/startup and when required, use supported OS signals to discover:
- CPU architecture/details;
- RAM;
- GPU;
- NPU/accelerator;
- storage;
- display;
- battery state;
- thermal state;
- CPU/GPU pressure;
- automation capability.

## Modes

Conservative:
For low-resource or high-thermal conditions.

Balanced:
Default.

Performance:
For safe high-capability devices.

Interactive:
Prioritize user interaction.

Emergency:
Protect the device and pause heavy work.

## Safe scheduling

Logical agents are unlimited only within resource practicality. Physical execution is bounded.

Example:
100 agents can exist while only 4 perform heavy inference concurrently.

## Thermal response

When thermal/resource risk increases:
- identify contributing workloads;
- reduce concurrency;
- lower work intensity;
- checkpoint;
- pause safe-to-pause projects;
- notify agents.

## Automatic recovery

When device conditions normalize:
- verify safe thresholds;
- restore capacity gradually;
- resume checkpointed work.

## Hysteresis

Use a higher pause threshold and a lower resume threshold plus cooldown to avoid oscillation.

## Scoped sleep and wake

- Sleep deadlines are persisted per agent as absolute timestamps; the countdown is derived from the earliest eligible auto-resume deadline and restored after process restart. Manual-only sleeping agents do not trigger the automatic countdown.
- Expired wake attempts are derived from persisted sleeping-agent deadlines, not an in-memory timer. Automatic wake runs only for expired opted-in targets after thermal/battery/RAM checks and is retried only when relevant deadline, approval, model, or safety state changes.
- Sleep requests affect only idle READY or PAUSED agents in the selected scope. Working agents and agents with unresolved approvals are never force-paused.
- Automatic wake applies only to agents whose own deadline has expired and whose auto-resume flag is enabled. Manual wake applies only to the selected agent, project, or workspace scope.
- Wake verifies saved workspace state, project ownership, current thermal/battery/RAM limits, unresolved approvals, scoped vector context, and the selected GGUF file when one is configured.
- The final wake operation rechecks status, approval and deadline to prevent stale state changes. Workflow checkpoints remain paused for explicit resume; no workflow queue is claimed to have run automatically.

## Durable periodic scheduler

AndroidX WorkManager periodic schedules have a 15-minute minimum and are not exact wall-clock alarms. Each scheduled workflow is tied to its explicit SCHEDULE_TRIGGER node ID and requires Battery Not Low and Storage Not Low constraints.

## Platform limitation

Some platforms do not expose exact temperature. Use the strongest available OS signals and fail conservatively.

## User policy

User can set:
- maximum concurrency;
- project priority;
- background policy;
- thermal policy;
- resource limits;
- sleep timers.
