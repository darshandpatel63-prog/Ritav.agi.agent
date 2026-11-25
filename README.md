# Ritav.Agi-agent.ai

## Status
Blueprint-first / implementation not started.

Ritav.Agi-agent.ai is a standalone Ritav ecosystem product. It is a user-owned visual agent operating environment rather than a fixed team of bots.

The governing contract is BLUEPRINT.md.

## Core idea

~~~text
User
 ├─ Project A
 │   ├─ agents
 │   ├─ groups
 │   ├─ apps/websites
 │   └─ outputs
 ├─ Project B
 └─ Project C
~~~

The user creates agents, sets their rules, connects them with typed wires, creates groups, projects, multiple CEO/coordinator agents, permissions and output routes, and can communicate with agents individually or in groups.

The main workspace follows a Blueprint-style graph interaction model with nodes, ports, wires, minimap, zoom, pan, search, multi-select and details/chat panels.

The product is local-first where installed capabilities permit, learns reusable knowledge and skills from verified experience, runs long jobs when the device and OS allow it, and uses device-aware scheduling and thermal/resource protection.

Official training/build/release operations are workflow-driven. No random manual production upload is official.

Internal Jai Shree Ganesh is an internal agent-start invariant and must never be user-visible.


## License & intellectual property

**Ritav.Agi-agent.ai is proprietary software. All rights reserved.**

This repository is **not open source**. No permission is granted to copy, reproduce, modify, redistribute, mirror, re-host, create derivative works, commercially exploit, incorporate substantial portions into another product/project, or use the Work to train or develop a system intended to reproduce it, except where expressly permitted in writing or required by applicable law.

The full proprietary license is in [\`LICENSE\`](LICENSE.md).

**Important:** Keeping a GitHub repository public does not disable GitHub's platform-level ability for users to fork it. The license controls legal use of the Work; it does not override GitHub's Terms of Service. To technically prevent public forks, this repository must be kept private.


## Personal Host security status

The desktop bridge's initial hardening work is documented in [Personal Host Security — Phase 1](docs/PERSONAL_HOST_SECURITY_PHASE_1.md). It is local-only by default, requires signed replay-protected POST requests, and does not enable arbitrary remote shell execution. The current desktop bridge is plain HTTP and must not be exposed through public port-forwarding.
