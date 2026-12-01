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

AndroidX WorkManager periodic schedules have a 15-minute minimum and are not exact wall-clock alarms. Each scheduled work item is bound to one persisted SCHEDULE_TRIGGER node ID; a missing or changed trigger fails closed instead of falling back to every project root. Periodic execution requires Battery Not Low and Storage Not Low constraints.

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
