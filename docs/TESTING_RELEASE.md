# Testing and Release

## Static

- lint;
- type check;
- dependency policy;
- secret scan;
- schema validation;
- documentation checks.

## Unit

- graph;
- ports;
- wires;
- routing;
- project isolation;
- permissions;
- queue;
- scheduler;
- memory;
- model registry.

## Integration

- multi-agent;
- multiple CEOs;
- multiple projects;
- groups;
- cross-project bridge;
- connector lifecycle;
- approval queue;
- model reuse.

## End-to-end scenarios

1. User creates project + CEO.
2. CEO creates specialist team.
3. User connects agents with wires.
4. Multiple agents run in parallel.
5. One agent gets a permission request.
6. Unrelated tasks continue.
7. User approves.
8. Blocked task resumes from checkpoint.
9. Output reaches correct destination.
10. Wrong destination is detected and corrected.
11. Project is cloned.
12. External permissions are not silently inherited.
13. Sleep timer pauses.
14. Device recovers and work resumes.
15. User stops all work.

## Security

Prompt injection, cross-project leakage, secret exposure, permission escalation, malicious import, fake connector, resource exhaustion.

## Device

CPU-only, accelerator, low RAM, high RAM, low storage, thermal throttling, background suspension, mobile touch.

## Release

PR -> CI -> security -> build -> artifact verification -> approved release workflow -> GitHub Release.

Random manual artifact upload is not official.

## Completion

Feature is verified only when required tests and evidence pass.


## Official release gates

- An official Android release requires all four production keystore secrets and cannot be published from a Debug Android build. The local debug keystore is for development builds only.
- The release job runs only when every selected platform build and the enabled security gate succeed. Unselected platform builds may be skipped.
- Cross-job build artifacts use one-day retention; verified GitHub Release assets are the durable published copy.
