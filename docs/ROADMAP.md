# Roadmap

## Phase 0 — Locked foundation
- blueprint;
- documentation;
- schemas;
- event model;
- workflow governance;
- security model.

## Phase 1 — Visual workspace
- Blueprint-style graph;
- nodes/ports/wires;
- desktop marquee;
- mobile long-press selection;
- pan/zoom/minimap;
- project/group panels;
- agent chat.

## Phase 2 — Agent factory
- user agent creation;
- CEO;
- prompt-based team generation;
- multiple CEO orchestration;
- agent-created groups/projects.

## Phase 3 — Runtime
- durable tasks;
- routing;
- wrong-task correction;
- approvals;
- dependencies;
- outputs;
- recovery.

## Phase 4 — Local intelligence
- model registry;
- model loading;
- shared runtime;
- memory;
- retrieval;
- procedural skills;
- offline execution.

## Phase 5 — Computer/app/web
- app discovery;
- browser;
- website nodes;
- permission engine;
- desktop/mobile computer use.

## Phase 6 — Learning
- curriculum;
- multimodal ingestion;
- evidence;
- generalization;
- continuous verified learning.

## Phase 7 — Device automation
- capability detection;
- scheduler;
- thermal/resource governor;
- sleep timer;
- safe auto-resume.

## Phase 8 — Integrations
- communication apps;
- IDEs;
- creative software;
- game engines;
- games;
- additional connectors.

### Phase 8 — delivered scope and remaining work

Phase 8 is **in progress**, not complete.

Delivered increments:
- Owner-configured API presets for GitHub, GitLab, Figma, Slack, Microsoft Graph, Linear, Notion, Telegram and Discord, with credentials held in Android Keystore.
- GitHub fixed GET-only shortcuts for repositories, repository details, issues, pull requests, commits, workflow runs, individual run details, jobs and artifact metadata.
- An 18-target desktop launch catalog spanning IDEs, creative software, API clients, game engines and Steam, with controller and host-side capability checks.
- Approved desktop project opening for supported IDEs and selected creative/game-engine project formats, constrained by owner-configured project roots.
- OAuth 2.0 Authorization Code + PKCE (S256) primitives and user-facing GitHub Device Flow: owner-supplied Client ID, explicit scopes, user-code verification, approval-gated polling, project-bound connector creation, access/refresh tokens and expiry metadata in Android Keystore, request-time auto-refresh within 60 seconds of expiry, per-connector refresh serialization, manual refresh and app-specific GitHub authorization settings link with owner-confirmed remote revoke followed by local credential wipe.

Still required before Phase 8 can close:
- Add provider-side remote revocation flows for other providers where they can be performed safely without embedding confidential client secrets; GitHub's remote revoke is owner-performed in the official app-specific settings page, then user-confirmed in Ritav. Add consent/login flows for additional providers, complete GitHub end-to-end tests, and add reliable token expiry/reauthorization recovery UX. GitHub refresh currently runs on demand before connector requests, not as a background schedule.
- Versioned, app-specific adapters for editing and verifying VS Code/JetBrains projects, creative documents, engine scenes and game projects; current generic project opening is not an editor plugin.
- Explicitly scoped, user-approved write operations and rollback/audit handling for each adapter.
- Deeper communication-app and game integrations beyond API/webhook connectors and curated app launch.
- End-to-end integration tests for each supported provider, desktop host OS and adapter version.

Security boundary: desktop quick-launch and approved project opening do not sandbox a launched application. The application retains the desktop user's normal OS permissions. See `docs/CONNECTOR_PROTOCOL.md` for the connector and host boundaries.

## Phase 9 — Ecosystem
- Ritav.ai interop;
- shared model registry;
- shared capability protocol;
- entitlement boundaries.

## Phase 10 — Hardening/release
- security;
- accessibility;
- platform testing;
- large-graph performance;
- model integrity;
- workflow-only production release.

No phase may remove a locked requirement.
