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


## AI Models, Agents & Tools — Phase 4

Phase 4 adds real concurrent specialist execution, bounded local tool calls with a model synthesis pass, user-approved MCP Streamable HTTP tool invocation, and user-approved A2A task submission. Team traces include deterministic execution reliability telemetry. Public protocol endpoints require HTTPS; remote tool calls are never auto-approved. Compatibility limits and verification details are documented in [AI Models, Agents & Tools — Phase 4](docs/AI_MODELS_AGENTS_TOOLS_PHASE_4.md).

## Personal Host security status

The desktop bridge's hardening work is documented in [Personal Host Security — Phase 1](docs/PERSONAL_HOST_SECURITY_PHASE_1.md) and [Personal Host Direct Access — Phase 3](docs/PERSONAL_HOST_SECURITY_PHASE_3.md). It is local-only by default, requires signed replay-protected POST requests, and independently enforces the host owner's `RITAV_ALLOWED_CAPABILITIES` allowlist (default: `system-info` only). Actions are recorded in a local metadata-only JSONL audit log. Auto transport uses direct LAN/VPN only; no relay server or public NAT traversal service is bundled. The current desktop bridge is plain HTTP and must not be exposed through public port-forwarding.

## True on-device GGUF runtime

Android can run imported GGUF instruct models locally through the pinned
[`tensai-app/llama.kt`](https://github.com/tensai-app/llama.kt) JNI runtime
(`llama.cpp`). Import a model from **Settings → AI Models → On-device GGUF**.
The file is copied to Ritav's private, non-backed-up app storage. Inference uses
the device CPU by default and does not call Ollama, a hosted endpoint, or a
developer server. No model is bundled or downloaded automatically.

This runtime currently targets **Android 10+ (API 29+) and arm64-v8a only**.
GPU offload is intentionally not enabled by default. The legacy deterministic
local response templates remain available only as an explicitly labelled
fallback when no GGUF model is selected; they are not generative AI.
Builds must initialize the pinned submodule and native prerequisites before
running Gradle:

```bash
git submodule update --init --depth 1 third_party/llama.kt
git -C third_party/llama.kt submodule update --init --depth 1 \
  third_party/OpenCL-Headers third_party/OpenCL-ICD-Loader third_party/llama.cpp
```

## Phase 4 — AI Models, Agents & Tools (verification notes)

The existing runtime in `AiModelRuntimeEngine` includes structured local tool-call parsing and execution for safe arithmetic, JSON dot-path extraction, project-scoped local-memory search, and the device UTC clock. Calls are bounded and allowlisted; tool results are treated as untrusted evidence. MCP/A2A external calls are approval-gated and endpoint-policy checked. This phase does not claim a complete multi-agent supervisor/crew runtime or production-grade MCP schema negotiation/A2A handoff reliability. Physical device testing remains deferred until all phases are complete.
