# RITAV — Complete Agentic AI, Workflow Automation & Local-First Computing Platform

**Document type:** Product Research, Functional Specification, Architecture Blueprint and Implementation Requirements  
**Prepared:** 24 November 2026  
**Product:** Ritav / ritav.agi-agent.ai  
**Status:** Research and proposed specification — not a claim that these capabilities already exist in the current codebase  
**Primary design principle:** Local-first, user-controlled, privacy-preserving, remotely accessible, genuinely functional and performance-optimized.

---

## 0. Executive summary

Ritav should become a unified platform in which a user can:

1. Chat with AI models and local models.
2. Create, configure and operate AI agents.
3. Create teams of specialist agents and coordinate their work.
4. Design visual workflows using a real drag-and-drop node editor.
5. Connect apps, services, APIs, files, databases, browsers and devices.
6. Give agents carefully controlled access to local files, applications, terminals, browsers and other computer capabilities.
7. Build knowledge bases from local documents and approved external sources.
8. Run automations locally, on a user's own computer, on a dedicated server, or across a team-owned infrastructure.
9. Control a paired computer from a phone, tablet or another computer while travelling.
10. Keep data and execution on user-controlled machines by default. Send only the specific data that must be sent to a user-selected external model/API or external service.

Ritav must learn from the relevant capabilities of n8n, Zapier, Make, Activepieces, Pipedream, Node-RED, Power Automate, Workato, Windmill, Kestra, Temporal, Dify, Flowise, Langflow, CrewAI, LangGraph, Microsoft AutoGen, Microsoft Agent Framework, OpenAI Agents SDK, LlamaIndex, Agno, OpenAI Agent Builder, Google's agent tools, Amazon Bedrock Agents, Microsoft Copilot Studio, Salesforce Agentforce, Lindy, Gumloop, Relevance AI, Botpress, Voiceflow, OpenHands, OpenClaw, AutoGPT, Devin, SWE-agent, Browser Use, Skyvern and OpenAI computer-use capabilities.

**Important:** The goal is not to copy their source code, branding, hosted backend, proprietary services or license-restricted product. The goal is to study their documented user-facing capabilities and engineering patterns, then implement original Ritav components with suitable licenses and a local-first architecture.

This document defines the target product. Every item marked **MUST** is a real implementation requirement, not permission to add a decorative screen, demo button, mock response or non-functional placeholder.

---

## 1. Non-negotiable product principles

### 1.1 Local-first by default

- The default execution location is the user's current device or a device explicitly selected by the user.
- Local files, workflow state, local model execution, local vector indexes, local logs and local application operations must remain on the user's device unless the user explicitly enables synchronization, remote execution, an external integration or a cloud model.
- Ritav must not silently upload user files, prompts, source code, browser content, workflow payloads, screenshots, logs or credentials to Ritav-operated servers.
- A user's chosen cloud model/API receives only the data required for that specific model request. The UI must show which provider is selected and which content is about to leave the device when the data sensitivity warrants it.
- A chosen external service (for example Gmail, GitHub, Google Drive or Telegram) necessarily receives the request/data required to perform the requested external action. This is a connection to that service, not a reason to route all processing through a Ritav cloud backend.
- External API costs, provider data-retention policies, regional processing and limitations must be visible where possible.

### 1.2 Local, remote and hybrid execution are all supported

Ritav must distinguish three execution locations:

1. **Local runtime:** executes on the currently used device.
2. **User-owned remote runtime:** executes on the user's paired desktop/laptop, home computer, NAS, mini-PC or dedicated server.
3. **Optional cloud runtime:** executes only on a cloud/server that the user or organization deliberately selects and configures.

A user must be able to select the runtime for each workflow, agent, tool or task. A workflow may have local steps and remote steps, but the location and data transfer of each step must be explicit.

### 1.3 No silent dependence on Ritav infrastructure

- Core workflow execution, agent execution, local model inference and local file processing must not require a Ritav-owned compute server.
- A minimal optional rendezvous/identity/relay service may be used for device discovery or connectivity when the user wants convenient internet-wide access. It must not be the default place where user tasks are executed or decrypted.
- Users who want complete self-hosting must be able to run the control/rendezvous services on infrastructure they own, or use a supported direct VPN/tunnel configuration.
- If no relay/control service is configured, local/LAN/VPN access must still work.

### 1.4 Functional completeness

Every released capability must have:

- Real user interface and interaction.
- Real backend/runtime implementation.
- Real persistence when persistence is required.
- Actual permissions and security checks.
- Real error handling and recoverability.
- Real loading, empty, success and failure states.
- Automated tests and a documented acceptance test.
- A visible execution/result record where applicable.

A button that only changes its label, a node that cannot execute, a connector that only shows a logo, a fake progress bar, or a demo response presented as a real result is not an implementation.

### 1.5 Performance is a core feature

Ritav must be built to remain responsive with large workflows, many nodes, long histories, large files and multiple connected runtimes. Do not load or render every item at once. Use virtualization, streaming, pagination, lazy loading, background workers, bounded concurrency, cancellation and incremental updates.

### 1.6 Mobile, tablet and desktop

- Desktop/laptop support is mandatory for the full professional feature set.
- Mobile and tablet support must be implemented as real first-class clients, not merely a desktop page squeezed into a small viewport.
- Implement as much functionality as device OS limits reasonably permit: chat, approvals, agent management, workflow monitoring, workflow creation/editing, remote computer control, file browsing under granted permissions, connection management, logs and notifications.
- Full visual workflow editing on mobile should be supported with a touch-friendly canvas, node list, minimap, bottom sheets and accessible configuration forms. If a specialized task genuinely requires a larger screen, keep it available on mobile in a simplified or guided mode rather than silently omitting it.
- Native desktop runtime capabilities will be broader than browser/mobile capabilities because desktop operating systems provide process, filesystem, shell, browser and container APIs that mobile operating systems restrict.

---

## 2. Research set: all named products and what Ritav should learn

The following list preserves all 39 named products/capabilities from the research discussion, counting n8n itself and OpenAI computer-use capabilities separately. “Developer” means the company, project team or identifiable creator that develops/maintains the product. Where a reliable individual founder is not necessary or not established in the official source, the organization/team is given instead of guessing.

### 2.1 Workflow automation and orchestration

| # | Product | Developer / creator | Core capabilities to study | Ritav application |
|---:|---|---|---|---|
| 1 | [n8n](https://n8n.io/) | n8n GmbH / n8n team | Visual node workflows, triggers, app nodes, HTTP/API, expressions, code, sub-workflows, AI Agent nodes, tool connections, credentials, execution history, retries, error workflows, human approval, MCP, queue workers, self-hosting | Baseline workflow editor, node model, execution inspection and AI-workflow integration. Do not reuse n8n code or offer a workflow-builder service on its SUL terms without the required commercial permission. |
| 2 | [Zapier](https://zapier.com/) | Zapier, Inc.; founded by Wade Foster, Mike Knoop and Bryan Helmig | Trigger/action automation, broad app catalog, AI steps/agents, custom actions and private apps, governance and business workflow patterns | Connector catalog, simple onboarding, trigger/action mapping, reusable app actions and non-technical UX. |
| 3 | [Make](https://www.make.com/) | Make, originally Integromat; now part of Celonis | Visual scenarios, routers, filters, iterators, aggregators, scheduling, webhooks, error handlers and data mapping | Visual graph UX, branching, bundles/items, mapping and readable workflow composition. |
| 4 | [Activepieces](https://www.activepieces.com/) | Activepieces project/company | Open-source-oriented automation, “pieces”, triggers/actions, AI steps, MCP tools, self-hosted deployments and connector ecosystem | Extensible connector SDK, local/self-hosted deployment patterns and MCP-to-app actions. |
| 5 | [Pipedream](https://pipedream.com/) | Pipedream, Inc. / Pipedream engineering team | API-first integrations, trigger sources, actions, code steps, event sources, connected accounts, developer-focused workflow runtime and component ecosystem | Developer-grade API connectors, reusable actions, event subscriptions and code-friendly automation. |
| 6 | [Node-RED](https://nodered.org/) | Originated at IBM Emerging Technology Services by Nick O’Leary and Dave Conway-Jones; now an OpenJS Foundation project | Event-driven flows, browser-based editor, lightweight Node.js runtime, palette nodes, custom nodes, JSON flow export, IoT and edge processing | Lightweight local/edge runtime, custom node model and low-resource operation. |
| 7 | [Microsoft Power Automate](https://www.microsoft.com/power-platform/products/power-automate) | Microsoft | Cloud flows, scheduled/automated/instant flows, desktop flows/RPA, machine connections, approvals, process mining and Copilot assistance | Desktop automation, native app/OS actions, business approvals and process-level monitoring. |
| 8 | [Workato](https://www.workato.com/) | Workato, Inc.; Workato product and engineering teams | Enterprise recipes, connectors, API platform, data pipelines, process automation, AIRO, Agent Studio, MCP, identity/governance, audit and model gateway capabilities | Enterprise connector governance, reusable business assets, policy enforcement and AI-assisted automation authoring. |
| 9 | [Windmill](https://www.windmill.dev/) | Windmill Labs | Code-first scripts and workflows, multi-language runtimes, worker fleet, visual/YAML/code workflows, internal apps, schedules, data tables and AI sessions | Hybrid visual/code workflow authoring, worker execution, typed scripts and developer-friendly internal tools. |
| 10 | [Kestra](https://kestra.io/) | Kestra; co-founders Emmanuel Darras and Ludovic Dehon | Declarative event-driven orchestration, plugins, schedules, triggers, namespaces, workers, queues, task execution, Git/Terraform integrations and AI workflow capabilities | Event-driven orchestration, plugin model, control/data-plane separation, task isolation and infrastructure-as-code patterns. |
| 11 | [Temporal](https://temporal.io/) | Temporal; co-founders Samar Abbas and Maxim Fateev | Durable execution, deterministic workflow code, activities, timers, signals, retries, event history, worker fleets, versioning and recovery after process failures | Reliability foundation for long-running tasks, resumable workflows, checkpoints, durable timers and safe retry semantics. |

### 2.2 AI application builders, agent frameworks and knowledge systems

| # | Product | Developer / creator | Core capabilities to study | Ritav application |
|---:|---|---|---|---|
| 12 | [Dify](https://dify.ai/) | LangGenius / Dify team | AI application studio, visual workflows, agent apps, model providers, knowledge pipelines, datasets, tools, plugins, APIs, monitoring and publishing | End-to-end AI app creation, model provider registry, knowledge pipeline and publishable agent/workflow packages. Check its current license before incorporating any code. |
| 13 | [Flowise](https://flowiseai.com/) | FlowiseAI, initiated by Henry Heng Zhi Li and contributors | Assistant, Chatflow and Agentflow builders, visual LLM chains, RAG, vector stores, tools, MCP, APIs, evaluations, tracing and embedded chat | Historical reference for visual AI flow UX and Agentflow concepts. **Do not select as a new core dependency:** official Flowise sunset notice says PR review stopped 10 Aug 2026, repository archival 10 Aug 2026 and core-team EOL 31 Aug 2026. The code is Apache-2.0, but the project is archived/EOL. |
| 14 | [Langflow](https://www.langflow.org/) | Langflow project; originally created by the Langflow team and later associated with DataStax | Python visual components, agents, model providers, data stores, custom components, API serving, MCP client/server, templates and deployment | Component graph design, Python extension model and AI app prototyping. Verify the current project governance and licensing at the chosen release. |
| 15 | [CrewAI](https://www.crewai.com/) | CrewAI; founded by João Moura | Agents, crews, roles, tasks, tools, memory, knowledge, flows, guardrails, structured outputs, observability and enterprise deployment | Multi-agent team abstraction, role/task delegation, flow-level control and team reporting. |
| 16 | [LangGraph](https://www.langchain.com/langgraph) | LangChain; founded by Harrison Chase and co-founder Ankush Gola | Stateful graph agents, nodes/edges, conditional routes, cycles, checkpoints, persistence, interrupt/resume, human review, subgraphs and streaming | Stateful agent orchestration, explicit state transitions, checkpoints and human-in-the-loop execution. |
| 17 | [Microsoft AutoGen](https://microsoft.github.io/autogen/) | Microsoft Research / Microsoft agent framework team | Multi-agent conversation patterns, group chat, tools, runtime, agent collaboration and code-oriented examples | Historical/research reference for agent-to-agent messaging and conversation patterns. For new Microsoft-aligned implementations, use the successor framework below. |
| 18 | [Microsoft Agent Framework](https://learn.microsoft.com/agent-framework/overview) | Microsoft | Agents, harness agents, workflows, model clients, sessions, context providers, middleware, MCP clients, orchestration, tools and observability | Unified agent/workflow primitives, session management, middleware and model/provider abstraction. Microsoft describes it as the successor to AutoGen and Semantic Kernel. |
| 19 | [OpenAI Agents SDK](https://developers.openai.com/api/docs/guides/agents/sdk) | OpenAI | Agent definitions, model/provider configuration, tool calling, handoffs, sessions, guardrails, structured outputs, tracing, MCP integrations, sandbox agents and voice patterns | Typed agent runtime, handoff contracts, reusable tools, sessions, guardrails and run tracing. Remember that OpenAI API use sends requests to OpenAI; the SDK itself can run in the user's own application runtime. |
| 20 | [LlamaIndex](https://www.llamaindex.ai/) | LlamaIndex; founded by Jerry Liu | Data connectors, ingestion, parsing, indexes, retrievers, vector stores, RAG, query engines, agents, workflows, evaluation and observability | Document/data ingestion, retriever abstractions, knowledge pipelines and data-centric agents. |
| 21 | [Agno](https://www.agno.com/) | Agno team; associated with founder Vihar Kurama | Agents, teams, workflows, tools, memory, knowledge, AgentOS runtime, control plane, approvals, tracing, schedules, MCP and A2A interfaces | Local/deployed runtime with a separate management UI, multi-agent teams, state, approval and operational control plane. |

### 2.3 Hosted/managed agent platforms and business agent products

| # | Product | Developer / creator | Core capabilities to study | Ritav application |
|---:|---|---|---|---|
| 22 | [OpenAI Agent Builder / AgentKit](https://platform.openai.com/) | OpenAI | Visual agent/workflow authoring, tools, agent routing, testing, deployment and integration with OpenAI platform services | Visual AI agent design and evaluation experience. Separate UI/orchestration concepts from hosted OpenAI execution; provide local runtime alternatives. |
| 23 | [Google Agent Development Kit (ADK) and Gemini Enterprise Agent Platform](https://google.github.io/adk-docs/) | Google | Code-first agent development, tools, sessions, memory/state, callbacks, evaluation, deployment, multi-agent orchestration and enterprise governance | Google model/provider connector, developer framework adapters, agent lifecycle and evaluation patterns. Use local or user-owned runtime when possible; Google-hosted model/agent services are optional. |
| 24 | [Amazon Bedrock Agents](https://docs.aws.amazon.com/bedrock/latest/userguide/agents.html) | Amazon Web Services | Agent instructions, action groups, knowledge bases, orchestration, session state, guardrails, multi-agent collaboration and managed execution | Tool/action schemas, knowledge integration, managed-provider adapter and secure action validation. Do not make AWS hosting mandatory. |
| 25 | [Microsoft Copilot Studio](https://learn.microsoft.com/microsoft-copilot-studio/) | Microsoft | Agent builder, topics, instructions, knowledge sources, connectors, actions, flows, channels, authentication, generative orchestration and analytics | Conversational-to-workflow routing, enterprise connectors, deployment channels and topic/process patterns. |
| 26 | [Salesforce Agentforce](https://www.salesforce.com/agentforce/) | Salesforce | Agent Builder, topics, actions, CRM/Data Cloud grounding, trusted execution, testing, observability and enterprise controls | Grounded business agents, typed actions, CRM-style object permissions and agent auditing. |
| 27 | [Lindy](https://www.lindy.ai/) | Lindy, founded by Flo Crivello | Personal/business AI assistants, triggers, integrations, email/calendar/meeting automation and multi-step task handling | Simple assistant creation, approachable task setup and common productivity automations. |
| 28 | [Gumloop](https://www.gumloop.com/) | Gumloop team; co-founded by Max Brodeur-Urbas | AI-first visual workflows, data extraction, model steps, agents, app integrations, reusable flows and team automation | AI-first visual builder, node authoring from natural language and reusable team workflows. |
| 29 | [Relevance AI](https://relevanceai.com/) | Relevance AI team; co-founded by Daniel Vassilev and Mihail Eric | AI workforce, specialist agents, tools, multi-agent teams, knowledge, triggers, evaluation and enterprise governance | Agent workforce model, reusable skills/tools, business-role design and team-level execution. |
| 30 | [Botpress](https://botpress.com/) | Botpress; founded by Sylvain Perron and team | Visual agent studio, workflows, knowledge, integrations, webchat, platform API, testing, human escalation and support desk | Production conversational agent lifecycle, support escalation and channel integration patterns. |
| 31 | [Voiceflow](https://www.voiceflow.com/) | Voiceflow; founded by Braden Ream, Andrew Lawrence and Michael Hood | Conversational/voice agent design, playbooks, workflows, knowledge, API tools, functions, MCP, telephony, human handoff and analytics | Conversation design, phone/voice channel management, agent handoff and testing UX. |

### 2.4 Autonomous coding, browser and computer-use systems

| # | Product | Developer / creator | Core capabilities to study | Ritav application |
|---:|---|---|---|---|
| 32 | [OpenHands](https://openhands.dev/) | OpenHands project / All Hands AI community and company | Coding agent, repository exploration, terminal, editor, browser, Docker sandbox, agent server, SDK, CLI and custom runtime | Local coding agent, sandboxed computer work, repository tools, runtime isolation and remote agent execution. |
| 33 | [OpenClaw](https://openclaw.ai/) | OpenClaw project; started by Peter Steinberger | Personal assistant gateway, messaging channels, skills, local tools, device nodes, computer/browser access, remote gateway, pairing and approvals | Personal computer gateway, paired nodes, phone-to-desktop control and local browser/computer tool routing. Study its security model carefully; never grant unrestricted shell access by default. |
| 34 | [AutoGPT](https://agpt.co/) | Significant Gravitas; initiated by Toran Bruce Richards | Goal-driven agents, blocks, visual workflows, agent builder, integrations, platform deployment and automation | Goal/task decomposition and reusable agent blocks. Distinguish the modern AutoGPT Platform from early experimental autonomous loops. |
| 35 | [Devin](https://devin.ai/) | Cognition AI | Autonomous software engineering, codebase understanding, planning, terminal/browser/editor use, tests, pull requests and team collaboration | Coding-agent task lifecycle, checkpoints, test execution, review loops and developer collaboration. Core service is hosted; reproduce the workflow locally where feasible, not its hosted infrastructure. |
| 36 | [SWE-agent](https://github.com/SWE-agent/SWE-agent) | Princeton NLP researchers and contributors | GitHub issue resolution, structured agent-computer interface, repository navigation, patching and benchmark evaluation | Issue-to-patch workflow, controlled terminal actions, task benchmarks and measurable coding-agent quality. |
| 37 | [Browser Use](https://browser-use.com/) | Browser Use project/team | Browser-control agents, browser sessions, page interaction, local/remote browser, profiles and structured browser tasks | Browser skill/tool abstraction, session control and browser action recording. |
| 38 | [Skyvern](https://www.skyvern.com/) | Skyvern team/company | AI-driven browser workflows, screenshots, natural-language tasks, workflows, APIs, retries, browser sessions and self-hosted options | Resilient browser automation for websites without dedicated APIs; use human approval and strict website/domain policies. |
| 39 | [OpenAI computer-use capabilities](https://developers.openai.com/api/docs/guides/tools-computer-use) | OpenAI | Model-driven computer interaction through supported computer-use tools, screenshots and action/result loops; availability depends on API/model/tool support | Study computer-use interaction contracts, screenshot/action cycles and safeguards. Run the actual desktop-control bridge on the user's paired host; do not assume the hosted model call itself is local. |

**Additional Google building block:** Google ADK is included under #23 because it is the developer framework relevant to the platform. Do not confuse an SDK/framework with a hosted agent service: a framework can run in a user's own process, while model calls or managed deployment may still use an external provider.

### 2.5 Status and lifecycle warnings

- **Flowise:** The official Flowise team published a sunset notice. The notice states that new PR review ended 10 August 2026, repository archival was scheduled for 10 August 2026, and core-team support ended 31 August 2026. Treat it as a historical feature reference, not a newly adopted production dependency. Its repository states Apache License 2.0; nevertheless, review the exact code and dependency licenses before any use.
- **Microsoft AutoGen:** Microsoft Agent Framework is described by Microsoft as the direct successor/next generation of AutoGen and Semantic Kernel. AutoGen remains useful to study, but new Microsoft-aligned work should normally target Agent Framework unless a specific compatibility reason requires AutoGen.
- **OpenClaw:** It is a powerful local gateway/node model. Its remote access documentation explicitly uses authenticated gateway connections, device pairing and local/remote nodes. Study the security docs as carefully as its features.
- **All products:** Features, names, maturity labels, pricing, licensing and status can change. Re-check the official documentation and source license at implementation time; do not freeze this research table as an API contract.

---

## 3. Ritav capability inventory — complete target product

This is the target feature catalogue. Each item is a real engineering deliverable. The eventual release may be phased, but features must not be represented as implemented until their execution path is complete.

### 3.1 Identity, accounts and workspaces

**MUST implement:**

- Local-only profile mode with no account requirement for a single device.
- Optional encrypted account/sync mode for users who need multiple devices.
- Optional self-hosted organization/workspace mode.
- Personal workspace, project workspaces and team workspaces.
- User roles: Owner, Admin, Builder, Operator, Approver, Viewer and restricted Guest.
- Custom roles and fine-grained permissions for enterprise/team deployments.
- Workspace-level policies, device enrollment and session management.
- Team invitations, membership expiry, access revocation and audit trail.
- Local profile export/import and full account/data export.
- Account deletion and local data wipe controls.

**Local-first rule:** A single-device local profile must work offline. Account login must not be required to execute local models, local agents or local workflows.

### 3.2 Dashboard and command centre

- Overview of agents, teams, workflows, devices/runtimes and recent executions.
- Live running-task panel with pause/cancel controls.
- Failed-task and retry queue.
- Pending approvals and security alerts.
- Model availability, provider connectivity and local model readiness.
- Device online/offline/sleeping status.
- Runtime CPU, RAM, disk and optional GPU/NPU metrics where the OS permits.
- API usage/cost meters for providers that expose usage data.
- Search across workflows, agents, files/knowledge sources, executions and logs.
- Custom dashboard widgets and saved views.
- No analytics/telemetry sent to Ritav by default; optional diagnostics must be explicit and redactable.

### 3.3 Agent studio

A user must be able to create an agent manually or from a natural-language description.

**Agent configuration:**

- Name, description, icon, colour and category.
- System instructions and task instructions.
- Model/provider selection and fallback policy.
- Temperature and supported sampling controls.
- Context limits and token budgets.
- Tool allow-list and denied-tool list.
- Knowledge-base assignments.
- Memory policy and memory scopes.
- User/session/project identity isolation.
- Structured input/output schema.
- Output format and citations requirements.
- Max turns, max tool calls, max runtime and loop limits.
- Cost budget and rate limits.
- Approval policy and risk classification.
- Local/remote runtime assignment.
- Version, draft, published and rollback states.

**Agent operation:**

- Streaming responses and progress events.
- Tool/function calling with schema validation.
- Multi-step agent loop.
- Handoffs to specialist agents.
- Delegation to crews/teams.
- Structured outputs and typed results.
- Context compaction/summarization for long tasks.
- Session persistence and resumable runs.
- Agent cancellation and safe stop.
- Tool-call preview, approval, rejection and edit-before-run.
- Run traces showing model calls, inputs/outputs, tool calls, timings and errors.
- Agent evaluation against test cases.
- Agent version comparison and regression tests.

### 3.4 Multi-agent teams

- Create a team with a supervisor/leader or explicit workflow coordinator.
- Add agents with separate roles, models, instructions, tools and memory scopes.
- Modes: sequential, manager/delegation, router, broadcast/parallel, consensus/review and dependency-based task mode.
- Shared team task state with per-agent private context controls.
- Explicit handoff contracts and structured messages.
- Task queue, assignment, dependency tracking and timeouts.
- Conflict resolution and duplicate-work prevention.
- Supervisor can ask for clarification or human review.
- Independent agent budgets, max iterations and tool-call caps.
- Team run timeline with a trace for each agent and final synthesis.
- Retry only the failed specialist/task rather than rerunning everything.
- Remote agents may participate only through authenticated, scoped endpoints.
- Prevent infinite delegation loops and runaway agent costs.

### 3.5 Visual workflow builder

**Canvas and editing:**

- Infinite or very large canvas, pan, zoom, minimap and fit-to-screen.
- Touch-friendly canvas on tablets/mobile.
- Node palette/search and category filters.
- Drag-and-drop nodes and connection handles.
- Typed ports and validated connection compatibility.
- Multiple input/output ports where a node needs them.
- Automatic layout and manual alignment.
- Multi-select, group, collapse, duplicate, copy/paste and delete.
- Undo/redo with durable history.
- Keyboard shortcuts plus touch alternatives.
- Notes, sticky notes, annotations, colours and workflow sections.
- Node pinning for test data.
- Expression editor with syntax highlighting and autocomplete.
- JSON/data preview and schema inspection.
- Inline validation and missing-credential warnings.
- Workflow draft/publish/version/rollback.
- Reusable sub-workflows and reusable components.
- Import/export in a documented, versioned JSON format.
- Workflow diff and migration tools.
- Responsive mobile editor: node list, compact canvas, node inspector drawer and simplified connections.

**Required node families:**

1. Manual trigger.
2. Schedule/cron trigger.
3. Webhook trigger.
4. App-event trigger.
5. Polling trigger.
6. Chat/message trigger.
7. File/folder watch trigger.
8. Local OS event trigger (desktop only, permission-controlled).
9. HTTP request/API node.
10. OAuth connection node.
11. Database query node.
12. File read/write/move/copy node.
13. Text/JSON/CSV/XML parsing nodes.
14. Data map/transform node.
15. Filter node.
16. IF/condition node.
17. Switch/router node.
18. Merge/join node.
19. Loop/iterator node.
20. Aggregator node.
21. Delay/wait/timer node.
22. Human approval node.
23. Notification node.
24. Email/messaging nodes.
25. AI model node.
26. AI agent node.
27. Agent handoff/delegation node.
28. Memory read/write/search node.
29. Knowledge retrieval/RAG node.
30. Embedding node.
31. Vector store node.
32. Reranker node.
33. MCP client tool node.
34. MCP server/tool exposure node.
35. Browser automation node.
36. Desktop/computer-use node (desktop runtime only, explicit permission).
37. Shell/terminal node (desktop/server runtime only, sandboxed).
38. Code node (supported language/runtime, sandboxed).
39. Sub-workflow call node.
40. Parallel/fan-out node.
41. Join/barrier node.
42. Error handler node.
43. Retry/backoff node.
44. Checkpoint/resume node.
45. Output/response node.
46. Custom integration node.
47. Secret/config reference node.
48. Runtime/device dispatch node.
49. Team/agent dispatch node.
50. Event emit/subscribe node.

**Workflow data model:**

- Typed JSON-like data items with explicit schema/version.
- Binary/file references streamed from local file storage; do not base64-encode large files into every execution object.
- Preserve item lineage and provenance.
- Each node has version, inputs, outputs, execution policy, permission requirements and retry policy.
- Support deterministic steps separately from nondeterministic AI steps.
- Workflow should be serializable, validated and migratable.

### 3.6 Triggers, schedules and event system

- Manual, on-demand, schedule, cron, interval, one-time and calendar triggers.
- Webhooks with HMAC/signature validation, replay protection and rate limits.
- Event subscriptions and polling with cursor/checkpoint state.
- Local filesystem watcher where supported.
- Local application events and OS notifications where supported.
- Queue-based triggers and internal events.
- Trigger enable/disable, pause windows, timezone and daylight-saving handling.
- Missed schedule policy after a device/server restarts.
- Backfill and replay controls.
- Duplicate event detection and idempotency keys.
- Dead-letter handling for malformed/failed trigger events.

**Important limitation:** A webhook sent by an external service cannot reach a computer hidden behind NAT unless a reachable endpoint, tunnel, VPN, reverse connection or user-owned server is available. For local-only users, use polling where acceptable or show the exact setup required for webhooks.

### 3.7 Workflow execution engine

- Local execution engine and separate worker process.
- Execution state machine: queued, starting, running, waiting, paused, approval-pending, retrying, succeeded, failed, cancelled and expired.
- Per-node status, logs, input/output, duration and resource usage.
- Streaming live events to the UI.
- Pause/resume/cancel.
- Checkpointing and resumable long-running executions.
- Durable timers and wait states.
- Retry policies with exponential backoff, jitter and maximum attempts.
- Permanent vs transient error classification.
- Idempotent action support.
- Exactly-once effects cannot be assumed across arbitrary external APIs; implement at-least-once delivery with idempotency keys, deduplication and compensating actions where supported.
- Concurrency limits per workflow, user, workspace, runtime and connector.
- Fair scheduling and priority queues.
- Backpressure and bounded queue growth.
- Dead-letter queue and manual replay.
- Execution replay using stored input/test snapshots where safe.
- Saga/compensation patterns for multi-service workflows.
- Retention policy and redaction controls.
- Large execution outputs stored as referenced artifacts, not in the main execution row.
- Worker health checks, heartbeats and automatic recovery.

### 3.8 Long-running durable jobs

Use a durable execution model inspired by Temporal/Kestra:

- Persist workflow history/events before acknowledging critical transitions.
- Separate workflow decision/state logic from side-effecting activities.
- Activities have timeout, heartbeat, retry and idempotency configuration.
- Timers and external signals survive process restarts.
- Worker crash must not silently erase accepted work.
- On restart, recover the last committed checkpoint and continue safely.
- Human approvals become durable waits, not in-memory pauses.
- Keep workflow definitions versioned; old executions must continue with a compatible version or explicit migration.

### 3.9 Integrations and connector system

Provide three integration levels:

**Level A — Built-in connectors:** prioritize widely used services: Gmail, Google Calendar, Google Drive, Google Sheets, Microsoft 365, Outlook, Slack, Discord, Telegram, WhatsApp Business APIs, GitHub, GitLab, Notion, Trello, Jira, Linear, Supabase, PostgreSQL, MySQL, SQLite, MongoDB, Redis, S3-compatible storage, Stripe, Shopify, WordPress and common webhooks.

**Level B — Universal API connector:**

- HTTP/HTTPS methods, query parameters, headers, JSON/form/multipart bodies.
- REST and GraphQL.
- OAuth 2.0 / OIDC, API key, bearer token, basic auth, signed request and custom auth adapters.
- Pagination, rate limits, retries, timeouts and response mapping.
- OpenAPI import and generated connector actions.
- Webhook registration where service supports it.
- API schema discovery and test console.

**Level C — Custom connector SDK:**

- Typed trigger/action definitions.
- Input/output schemas.
- Auth schema and secret references.
- Event subscription/webhook lifecycle.
- Test fixtures and contract tests.
- Versioning, compatibility and deprecation policy.
- Signed packages and permission manifest.
- Local/private connectors for an organization's internal APIs.

Do not hard-code the number of available integrations in the UI. Load the installed connector catalog and expose version/status/permissions.

### 3.10 Data transformation and code execution

- Expressions, typed variable paths and safe expression evaluation.
- JSON, CSV, XML, YAML, text, Markdown, dates, timezones and unit conversions.
- Array/object mapping, filter, sort, group, aggregate, join and deduplication.
- Schema validation and type conversion.
- File streaming and chunked processing.
- Image metadata and optional local OCR/vision adapters.
- Audio transcription/speech processing through local engine or chosen API.
- JavaScript/TypeScript, Python and optional other language runners according to the installed runtime.
- Package/dependency management in isolated environments.
- Per-task CPU/RAM/time/network limits.
- No unrestricted host shell access from a normal workflow node.
- Desktop/server code execution must run in a sandbox: container, restricted OS user, namespace/seccomp/AppContainer/job object or other OS-appropriate isolation.
- Android must not pretend it has desktop container privileges; use Android app sandbox and explicit OS APIs.

### 3.11 AI model provider and local inference manager

**Providers:**

- OpenAI-compatible APIs.
- Anthropic.
- Google Gemini/Vertex endpoints.
- AWS Bedrock.
- Azure-hosted models.
- DeepSeek, Mistral, Groq and other providers where supported.
- Ollama-compatible local endpoints.
- LM Studio/OpenAI-compatible local endpoints.
- Custom OpenAI-compatible endpoint.
- Local inference engines listed below.

**Model controls:**

- Provider registry and connection test.
- API key stored in OS secure storage or encrypted vault.
- Model discovery and capabilities metadata.
- Context length, vision, audio, tool calling and structured output capability flags.
- Model alias and task routing.
- Per-agent model selection.
- Fallback model and provider failure policy.
- Token/cost tracking when provider reports usage.
- User-configurable budget, rate and concurrency caps.
- Prompt templates and versioning.
- Streaming and cancellation.
- Provider-specific request/response adapters.
- Data minimization before requests leave device.

**Local model adapters:**

- Ollama for local model serving on supported desktops/servers.
- llama.cpp for GGUF and CPU/GPU-accelerated local inference on supported platforms.
- MLX for Apple Silicon where supported.
- MLC LLM for supported Android/iOS/WebGPU targets and compatible model builds.
- ONNX Runtime GenAI where model/platform support is available.
- WebLLM for compatible browser/WebGPU environments.

Ritav must detect hardware, RAM/VRAM, runtime compatibility and model size before download/run. Offer quantized models and unload idle models. Model downloads must show storage requirements, source, checksum and license. A local model is not guaranteed to fit or run fast on every phone/computer.

### 3.12 Memory system

Separate different memory types and retention policies:

- Conversation/session memory.
- Short-term task context.
- User preferences/profile memory.
- Project memory.
- Agent-specific memory.
- Team/shared memory.
- Knowledge/document memory.
- Episodic memory (past task outcomes).
- Semantic memory (generalized facts).
- Procedural memory (approved reusable methods/skills).

Controls:

- User review/edit/delete/export.
- Source and timestamp for every memory item.
- Per-project/per-agent visibility.
- Memory expiry and retention windows.
- Sensitive data exclusion rules.
- Conflict detection and update history.
- Memory write approval for high-risk or uncertain facts.
- No hidden cross-user or cross-workspace memory leakage.

### 3.13 Knowledge hub and RAG

- Local folders and selected files.
- PDF, DOCX, TXT, Markdown, CSV, JSON, HTML and supported office formats.
- Web URL ingestion only when the user instructs it and the source is reachable.
- Optional Google Drive/SharePoint/Notion connectors.
- Image/audio/video ingestion only with compatible local or chosen API tools.
- Text extraction, OCR (optional), parsing, chunking and metadata.
- User-selectable chunking and overlap settings.
- Embedding model selection: local or provider API.
- Local vector index by default; user-owned vector DB optional.
- Vector, keyword and hybrid search.
- Reranking and metadata filters.
- Source citations, page/section references and direct file-open links.
- Duplicate detection and incremental re-indexing.
- Document version tracking and deletion propagation.
- Search testing and retrieval evaluation.
- Access control inherited from source file/project where supported.
- Prevent unauthorized documents from entering a shared/team index.

### 3.14 MCP, A2A and external tool interoperability

- MCP client to connect external MCP servers.
- MCP server to expose approved Ritav agents, workflows and tools.
- Per-server tool discovery and permissions.
- OAuth/token authentication where supported.
- Tool argument validation and timeout.
- User approval for risky MCP tools.
- Audit every external tool invocation.
- A2A-compatible agent discovery and authenticated task delegation where protocol support is stable.
- AG-UI or equivalent streaming UI protocol adapter may be considered.
- Protocol adapters must be modular; do not bind the entire internal system to a single protocol.

### 3.15 Browser automation

- Local browser profile under a user-selected OS account.
- Browser attach via supported Chrome/Chromium DevTools Protocol or extension connector.
- Navigate, click, type, select, scroll, upload/download, inspect DOM/accessibility tree and take screenshots when permission is granted.
- Use semantic element locators first, visual coordinates only as fallback.
- Wait for page state and detect navigation/errors.
- Support login sessions without extracting passwords or exporting cookies to Ritav cloud.
- Domain allow-list/deny-list and per-domain permissions.
- Separate browser profiles for personal and automation tasks.
- Download directory sandbox and file scanning options.
- Human confirmation before payment, purchase, message publication, account deletion or irreversible submission.
- Record actions and evidence for debugging.
- Retry only when action is safe and idempotent.
- Provide a browser-only mode without access to the entire desktop.

### 3.16 Computer-use and desktop automation

On supported desktop platforms, offer capability-gated tools:

- Screen capture/stream with explicit local consent.
- Window and application listing.
- Mouse and keyboard input.
- Clipboard read/write only when allowed.
- Launch/close approved applications.
- File/folder operations within approved directories.
- Terminal/task execution in a sandbox.
- Browser control.
- System information limited to necessary diagnostics.
- Screen lock and emergency stop.
- User-visible indicator when an agent is controlling the computer.
- Per-app and per-action allow-lists.
- Approval before destructive/financial/external communication actions.
- Session record of actions and results.

The mobile app can control a paired desktop through a secure connection. It cannot bypass Android/iOS permissions or magically control a computer when the host agent is offline.

### 3.17 Coding and software-development agents

- Connect local Git repositories with explicit folder grants.
- Read code, search symbols, inspect history and issues.
- Create isolated worktrees/branches.
- Plan changes and create a task list.
- Edit files, run formatters, tests, linters and builds in a sandbox.
- Show diffs before commit.
- Require approval before commit, push, publish or deploy by default.
- GitHub/GitLab issue and pull-request connectors.
- Code review and test-failure explanation.
- Multi-agent plan/implement/test/review workflow.
- Build log and artifact references.
- Secrets scanning and accidental credential detection.
- Workspace resource/time limits.
- Never let agent code run with admin/root privileges by default.

### 3.18 Voice and multimodal tools

- Speech-to-text and text-to-speech through local engine or selected APIs.
- Push-to-talk and optional wake-word only with explicit opt-in.
- Live voice conversation where latency, API capability and OS permit.
- Image understanding and image input.
- Audio file transcription and analysis.
- Video frame extraction/summarization where supported.
- Multimodal agents and tools with clearly identified provider requirements.
- Local media processing preferred where practical.

### 3.19 Human approval and safety centre

- Central approval inbox across all agents and workflows.
- Approve, reject, edit then approve, request changes and defer.
- Approval expiry and escalation rules.
- Multiple approvers and sequential approval chains.
- Risk classification: read-only, reversible write, external communication, financial, destructive, privileged computer action.
- Default-deny for high-risk actions until permission is granted.
- Agent cannot approve its own high-risk action.
- Approval record includes actor, target, payload summary, time, policy and result.
- Emergency stop for one agent, one workflow, one device or the whole workspace.

### 3.20 Templates and marketplace

- Official starter workflows and agent templates.
- Community/shared templates with publisher identity and version.
- Import preview before code or credentials are installed.
- Connector/plugin marketplace.
- Signed packages, checksums and permission manifest.
- Static scanning and dependency review.
- User ratings/reviews only after a real usage event.
- Private organization catalog.
- Revoke, update and uninstall capability.
- No hidden scripts or credential exfiltration in templates.

### 3.21 Monitoring, analytics and debugging

- Execution history/search/filter.
- Per-node timeline and input/output inspection.
- Redaction of secrets and sensitive payloads.
- Logs, metrics and distributed traces.
- Model call traces and tool-call arguments/results.
- Error groups and retry analytics.
- CPU/RAM/GPU and worker utilization where available.
- API usage, token counts and provider-reported costs.
- Workflow/agent success rate and latency percentiles.
- Evaluation datasets and regression tests.
- Exportable diagnostic bundle with explicit user review.
- User-owned OpenTelemetry endpoint optional.
- Local logs by default; no central telemetry unless opted in.

### 3.22 Developer platform

- Public, versioned local API.
- OpenAPI schema and generated SDKs where appropriate.
- CLI for local runtime administration.
- Workflow JSON schema and migration tools.
- Custom node/connector SDK.
- Agent SDK and tool schema.
- Plugin sandbox and signing.
- Webhook development/test tool.
- Local development environment.
- Environment variables and secret references.
- Git integration and workflow version control.
- Dev/staging/production environments.
- Test runner, mock fixtures and contract tests.

---

## 4. The most important requirement: user-owned computer as a secure server

This is a core Ritav capability, not a later decorative feature.

### 4.1 Product concept: Ritav Personal Host

Create a cross-platform background application/service called **Ritav Personal Host** (final brand/name may change). It turns a user's own Windows, macOS or Linux computer into a private Ritav execution node.

The user's mobile, tablet or another computer becomes a remote controller. The user's computer performs the actual local tasks: agent execution, workflow execution, local model inference, file processing, browser automation and approved computer operations.

**Example:** A user is travelling with an Android phone. Their home desktop remains on and connected to the internet. The user opens Ritav on the phone, selects “My Home Computer”, sends an instruction, approves the proposed action and watches the desktop execute it. The phone sends commands; the desktop performs the actual work.

### 4.2 Supported host types

1. Windows desktop/laptop host.
2. macOS desktop/laptop host.
3. Linux desktop/laptop host.
4. User-owned NAS or mini-PC where supported.
5. User-owned dedicated server/VPS.
6. User-owned on-premises server.
7. Optional organization-managed server cluster.
8. Android host mode only for capabilities that Android permits and while the OS allows the service to remain active; it must not be advertised as equivalent to a 24/7 desktop server.

### 4.3 Remote control features

From Ritav mobile/tablet/desktop client, the user can:

- View paired devices and their online/sleeping/offline status.
- Start/stop/pause/resume workflows on a selected computer.
- Select which runtime handles a task.
- Chat with an agent running on the computer.
- View the remote execution stream and logs.
- Approve/reject an action.
- Browse permitted folders and transfer selected files.
- Open selected remote project/repository.
- Run approved terminal tasks through the host sandbox.
- Control a supported browser session.
- View/control the desktop screen when explicitly enabled.
- Send keyboard/mouse events when desktop control permission is enabled.
- Start or stop local model servers.
- Inspect CPU/RAM/GPU/storage usage.
- Receive offline/reconnect/task-complete notifications.
- Revoke a device instantly.

### 4.4 Connection architecture

Use a secure device-to-device networking design rather than requiring users to expose arbitrary public ports.

**Preferred connection order:**

1. Direct local network connection when both devices are on the same LAN.
2. Direct private/mesh-VPN connection when the user has a private network such as a supported WireGuard/Tailscale-style setup.
3. Encrypted peer-to-peer connection using authenticated rendezvous and NAT traversal when technically possible.
4. Encrypted relay fallback if direct connectivity is blocked by NAT/firewalls.
5. User-owned reverse tunnel or self-hosted relay for users who prefer their own infrastructure.

A relay may carry encrypted packets/frames, but the relay must not be able to decrypt the user's workflow payload or file contents. A relay can still observe connection metadata such as timing, size and endpoint identifiers; disclose that limitation honestly. Where direct peer-to-peer connectivity is impossible, a relay is a transport path, not the execution host.

**Possible implementation building blocks:**

- WireGuard-based encrypted overlay for private device networking.
- WebRTC data channels for peer-to-peer data transfer and TURN relay fallback where suitable.
- Outbound authenticated WebSocket/QUIC connection from the host agent to a rendezvous service.
- SSH tunnel as an advanced/manual alternative.
- User-owned tunnel software or reverse proxy for self-hosted deployments.

Do not expose an unauthenticated control port to the public internet. Never require router port-forwarding as the only method.

### 4.5 Pairing and device trust

- Pair using QR code plus short-lived one-time code.
- Both devices display the same pairing identity/fingerprint.
- Host user confirms the pairing locally.
- Generate a unique device key pair; keep private keys in OS secure storage where possible.
- Register certificate/public-key identity, allowed scopes and device label.
- Use mutual authentication and encrypted transport.
- Use short-lived access tokens and refresh/rotation.
- Provide “revoke this device”, “revoke all devices” and key rotation.
- Newly paired devices receive no computer-control permissions by default.
- Require host-side confirmation for screen control, shell, unrestricted filesystem, microphone/camera and privileged operations.
- Record all pair/unpair, permission change, login and remote-control events.

### 4.6 Host runtime architecture

The host agent should run as a small service with separate components:

- **Host Supervisor:** starts/stops worker processes and monitors health.
- **Device Identity:** cryptographic keys, pairing and certificate rotation.
- **Connection Manager:** LAN/mesh/P2P/relay connections.
- **Local API:** loopback-only management endpoint; never open to untrusted networks by default.
- **Workflow Worker:** executes selected workflow jobs.
- **Agent Runtime:** runs agent loops and tools.
- **Model Adapter:** calls local inference engines or a user-selected model API.
- **Tool Broker:** validates each requested capability and permission.
- **Sandbox Manager:** creates restricted workspaces/containers/processes.
- **Filesystem Broker:** grants access only to explicitly selected folders.
- **Browser Host:** manages permitted browser profiles/sessions.
- **Screen/Input Host:** optional desktop UI automation with visible consent indicator.
- **Local Store:** SQLite or equivalent encrypted database for queues/state/metadata.
- **Local Object Store:** large files and artifacts, indexed by content hash.
- **Telemetry Collector:** local metrics/logs, external destination only if configured.

The mobile/desktop client should never receive a private host secret or broad shell credential. It requests a specific capability; the host validates the scope, policy and approval before executing it.

### 4.7 User-owned external server support

A user may also have their own server and must be able to connect it to Ritav.

Support:

- Add server by private IP, hostname, VPN address or custom endpoint.
- Connect by secure pairing token/certificate.
- Install host runtime through signed installers/packages or a documented Docker Compose deployment.
- Configure server capabilities, worker labels, storage locations and model endpoints.
- Add multiple servers to one workspace/team.
- Assign jobs to a named server or a capability-based worker pool.
- Configure backup, retention, resource limits and maintenance windows.
- Support on-premises/private-network deployments.
- Support a fully self-hosted control plane/rendezvous service.
- Export/restore configuration and encrypted data.

**Team mode:** A team owner can register several user-owned hosts and servers, create role-based permissions, route jobs by project/security boundary and let authorized team members access them from anywhere. Host owners retain control over their device-level capabilities.

### 4.8 Host availability and offline behavior

- If a user's computer is asleep/offline, its local jobs cannot execute until it wakes/reconnects.
- Queue new requests as pending and show “waiting for host to reconnect” rather than pretending the task is running.
- Offer optional wake-on-LAN where the network/hardware supports it; explain its setup limitations.
- A dedicated always-on user-owned server is recommended for 24/7 automations.
- Mobile battery optimization/background restrictions must be explained; mobile is primarily a controller, not an always-on server.
- On reconnect, reconcile queued events, prevent duplicate actions and resume only from a safe checkpoint.

### 4.9 Remote access security boundary

- Screen, keyboard, mouse, shell, camera, microphone and filesystem are separate capabilities.
- Every capability must be separately granted and revocable.
- Screen view must show a visible active remote-session indicator on the host.
- Remote control must have an emergency local stop/pause shortcut.
- Shell/terminal access must be sandboxed and allow-listed.
- The agent must not self-grant privileges or change its own permission policy.
- No hidden keylogging, stealth capture, password extraction or covert monitoring.
- In team mode, all access must be attributable to a named user/device and stored in an audit log.

---

## 5. Local-first data flow: what stays local and what may leave

### 5.1 Data categories

| Data/action | Default processing location | External transfer rule |
|---|---|---|
| Local workflow graph and settings | User device / chosen user-owned runtime | Sync only if user enables it |
| Local execution state and logs | Runtime that executed the task | Export/sync only by explicit policy |
| Local files and source code | Local host | Send only selected excerpts/files to a chosen cloud tool/model when needed and authorized |
| Local LLM inference | Local device/host | No model prompt leaves device unless model/tool itself requires external data |
| Cloud model inference | Chosen provider API | Only request payload sent to that provider; show provider and relevant data-sharing notice |
| External API action | Target external service | Request/necessary payload sent to that selected service |
| Device rendezvous metadata | User's chosen rendezvous service | Minimal device ID, public key, online state and connection metadata |
| P2P/relay transport | Direct encrypted path or encrypted relay | Relay should see ciphertext; relay metadata may remain observable |
| Team synchronization | User-owned team server or optional selected service | Sync only selected workspace data under policy |
| Diagnostics | Local by default | User manually opts in to redacted diagnostic upload |

### 5.2 Data minimization

Before calling any cloud model or external API:

- Identify which exact fields are required.
- Remove unrelated files, secrets and hidden metadata.
- Avoid sending full conversation history if a compact context will work.
- Support local redaction of email, phone, access token and other configured sensitive data.
- Show the target provider/API and action in an approval panel when risk/sensitivity requires it.
- Allow users to block selected domains/providers entirely.

### 5.3 Credentials and secrets

- Store local secrets with Windows Credential Manager/DPAPI, macOS Keychain, Linux Secret Service/libsecret or an encrypted vault fallback.
- Android secrets must use Android Keystore-backed encryption where available.
- Never store plaintext API keys in workflow JSON, local logs, exports or source code.
- Use secret references and resolve them only at execution time.
- Redact secrets in node previews and logs.
- Support local secret rotation and optional user-owned vault integration.
- Team secrets must have scoped access and audit history.

### 5.4 Local storage

- SQLite (with WAL and encrypted option) for single-user/local state.
- PostgreSQL for larger user-owned server/team deployments.
- Local filesystem/object store for large artifacts.
- Local vector database/index by default; selectable user-owned vector DB for scale.
- Content-addressed storage and deduplication for large files.
- Database migrations, backup/restore and integrity checks.
- User-visible storage usage and retention controls.

---

## 6. Mobile, tablet and desktop feature matrix

| Feature | Android phone | iPhone/iPad | Tablet | Windows/macOS/Linux desktop |
|---|---|---|---|---|
| AI chat/model selection | Full client; local models depending on hardware | Full client; local models depending on hardware | Full client | Full |
| Agent creation/configuration | Full, touch-friendly | Full, touch-friendly | Full | Full |
| Multi-agent management | Full | Full | Full | Full |
| Workflow monitoring | Full | Full | Full | Full |
| Visual workflow builder | Full guided/touch editor | Full guided/touch editor | Full editor | Full canvas/editor |
| Approvals/notifications | Full | Full | Full | Full |
| Local file operations | App-scoped/SAF permissions | App-scoped/document picker permissions | App-scoped/document picker permissions | Full only for granted folders |
| Browser automation | Android browser support varies; limited | Platform/browser restrictions | Platform/browser restrictions | Full supported desktop browser integration |
| Desktop mouse/keyboard/screen control | Controller for paired host | Controller for paired host | Controller for paired host | Local/remote with OS permission |
| Host/server runtime | Limited/OS-controlled | Limited/OS-controlled | Limited/OS-controlled | Full host runtime |
| Docker/container sandbox | Not assumed available | Not assumed available | Not assumed available | Supported where installed/available |
| Long-running always-on jobs | Not guaranteed | Not guaranteed | Not guaranteed | Supported while host is awake |
| Local model inference | Quantized/hardware-tested models | Compatible models/hardware | Compatible models/hardware | Full range based on RAM/GPU |
| Device pairing/remote host | Full | Full | Full | Full |
| Developer terminal/code agent | Limited, app sandbox | Limited | Limited | Full sandboxed developer runtime |

**Rule:** Do not display a mobile-only feature toggle that the operating system cannot support. Explain the limitation and offer the paired desktop/server route.

---

## 7. Security architecture and threat model

### 7.1 Core controls

- Localhost-only binding for sensitive local APIs by default.
- TLS for remote network connections.
- Mutual TLS or equivalent device identity for host-to-client/server links.
- End-to-end encryption for peer/relay transport where feasible.
- Device pairing and explicit approval.
- Role-based and capability-based access control.
- Project/workspace isolation.
- Per-agent tool allow-list.
- Tool input/output validation.
- Sandboxing for code and browser tasks.
- Network egress restrictions for untrusted code.
- Secret vault and log redaction.
- Prompt-injection defence for web pages/files/tool outputs.
- Human review for high-risk actions.
- Audit logs and revocation.
- Signed update packages and plugin provenance.
- Dependency/SBOM and vulnerability scanning.
- Backup encryption and recovery testing.

### 7.2 Prompt injection and tool safety

Treat documents, web pages, emails, API responses, MCP tool results, repository files and user-imported templates as untrusted data. They must not be allowed to override system instructions or permission policies.

- Separate trusted instructions from retrieved content.
- Mark external text as untrusted context.
- Validate tool arguments against schemas.
- Restrict tool access to task-specific allow-lists.
- Require user confirmation for irreversible/external actions.
- Validate returned data before it can become a subsequent tool instruction.
- Do not allow browser content to request new permissions on behalf of the user.

### 7.3 High-risk action policy

Default approval required for:

- Sending email/messages/posts.
- Making purchases or payments.
- Deleting or overwriting files.
- Sharing private files.
- Changing account/security settings.
- Running admin/root/system commands.
- Publishing releases/deployments.
- Modifying production databases.
- Installing plugins or executable extensions.
- Capturing microphone/camera or controlling another person's device.

Allow user-created policies to reduce approvals only for well-defined, reversible, low-risk tasks.

### 7.4 Privacy policy requirements

- Clearly separate local processing, user-selected APIs and optional cloud relay.
- State exactly what metadata a relay can observe.
- Give users a local data inventory and export/delete controls.
- No training use of local/private data by Ritav.
- External model/provider retention follows that provider's terms, not Ritav's promises.
- Team administrators cannot silently bypass host-owner permissions.

---

## 8. Performance and optimization specification

“App lag-free” must be translated into measurable engineering targets and profiling gates. Absolute zero lag cannot be promised across all devices, but the product must be designed and tested to avoid preventable jank and unbounded resource use.

### 8.1 UI performance

- Virtualize long lists, node palettes, logs, execution history and chat history.
- Render only visible canvas nodes/edges plus a small buffer.
- Use canvas/WebGL/WebGPU only when it is measurably better; keep keyboard/screen-reader accessibility through a semantic node list.
- Use workers for layout calculations, parsing, indexing and heavy transforms.
- Debounce autosave and batch small state updates.
- Keep local interactions responsive while background jobs execute.
- Stream logs/results instead of polling every millisecond.
- Lazy-load rarely used panels and integrations.
- Paginate/search server-side for remote runtimes.
- Avoid huge JSON objects in UI state.
- Use incremental graph updates, memoization and stable node identities.
- Provide reduced-motion and low-memory modes.

### 8.2 Execution performance

- Bounded concurrency per device and task class.
- Fair scheduling and backpressure.
- Separate CPU, GPU and I/O worker pools.
- Stream large files without reading them entirely into RAM.
- Use database indexes and query pagination.
- Batch connector calls when provider supports it.
- Cache safe/idempotent reads with clear expiry.
- Avoid duplicate LLM calls through deduplication and request caching only where correctness/privacy allow.
- Cancel downstream work when the user cancels a task.
- Unload idle local models and let user choose memory limits.
- Provide low-power/mobile mode and network-aware upload/download behavior.

### 8.3 Proposed initial performance budgets

These are engineering targets to validate on reference hardware, not guarantees for every device:

- Local navigation and ordinary UI action: target under 100 ms perceived response on supported mid-range desktop/mobile hardware.
- Canvas pan/zoom: target 55–60 FPS on reference desktop and 30–60 FPS on supported mobile devices; degrade gracefully for very large graphs.
- Initial dashboard: show useful skeleton/content quickly, then stream secondary data.
- Workflow save: debounce typing but persist a draft promptly; never lose an acknowledged save.
- Execution event UI: update from a single event stream rather than repeated full-page refresh.
- 1,000-node workflow: load/edit with virtualization and stress testing; define a supported maximum only after benchmark results.
- Memory limits: configurable, with clear resource warnings before running local models or large tasks.

### 8.4 Performance test suite

- Large workflow canvas benchmarks: 100, 500, 1,000+ nodes.
- Long execution logs: 10k+ events with virtualized rendering.
- Large document ingestion and indexing.
- Multiple parallel agents with resource quotas.
- Network disconnect/reconnect during execution.
- Mobile low-memory/background-resume tests.
- Host CPU/RAM saturation and recovery.
- Database growth and retention/compaction.
- Browser automation page timeout and recovery.

---

## 9. Recommended technical architecture

The final technology choices must be validated against the existing Ritav repository and codebase before implementation. This is a proposed architecture, not an assertion about the current stack.

### 9.1 Separation of concerns

**Client layer:**
- Ritav Web/Desktop UI.
- Android app.
- iOS/iPad app where feasible.
- Tablet-responsive UI.

**Control plane:**
- User/workspace identity.
- Device registry and pairing.
- Workflow/agent definitions and version metadata.
- Policy and approval management.
- Optional sync and rendezvous.
- Optional team administration.

**Execution/data plane:**
- Local Personal Host.
- User-owned server runtime.
- Optional selected cloud worker.
- Workflow engine.
- Agent runtime.
- Connector workers.
- Model adapters.
- Sandbox manager.

**Storage layer:**
- SQLite local store.
- PostgreSQL for user-owned team/server installations.
- Filesystem/object store.
- Vector store.
- Encrypted secret vault.

**Observability layer:**
- Local structured logs.
- OpenTelemetry traces/metrics optional.
- Execution event store.
- Audit log.

### 9.2 Control plane vs data plane

Ritav must keep the distinction explicit:

- Control plane decides *where* a job should go, validates policy and manages metadata.
- Data plane runs the actual task on the selected user's device/server.
- The control plane should not receive task contents unless required for the selected feature and explicitly authorized.
- The same UI can connect directly to the local runtime or to the user's own server.

### 9.3 Runtime dispatch

Every task should carry a dispatch envelope with:

- Task ID and idempotency key.
- Workspace/project ID.
- Requested capability labels.
- Preferred runtime ID/location.
- Data locality classification.
- Required secrets by reference, not inline.
- Permission scopes.
- Approval token/status.
- Deadline, resource limits and retry policy.
- Workflow/agent version.

The scheduler chooses a runtime only if it satisfies the required capabilities and data policy. If not, fail with a clear message or request the user's consent to use another runtime; never silently move a local-only task to a cloud worker.

### 9.4 Runtime capability labels

Examples:

- `local.files.read:project`
- `local.files.write:approved-folder`
- `desktop.screen.view`
- `desktop.input.control`
- `desktop.shell.sandboxed`
- `browser.chrome.profile:automation`
- `model.local.gpu`
- `model.local.cpu`
- `network.api:github.com`
- `db.postgres:project-db`
- `runtime.docker`
- `mobile.notifications`

Capabilities must be permission checked; these strings are examples of policy labels, not a substitute for authentication.

### 9.5 Workflow definition format

Create a versioned Ritav workflow schema. It should support:

- Metadata and schema version.
- Node ID/type/version.
- Node configuration and schema.
- Input/output port identifiers and types.
- Edges and conditions.
- Runtime preference and required capabilities.
- Secret references.
- Retry/timeout/concurrency policy.
- Error routes and compensation steps.
- Trigger definitions.
- Approval boundaries.
- Data locality classification.

Do not import arbitrary third-party workflow JSON and execute it without validation. Provide explicit import adapters and safe migration.

---

## 10. Implementation blueprint and sequence

Implementation should be modular. Do not attempt to code every feature in one massive change. Do not create dead UI for future phases. Each phase must be end-to-end functional before moving on.

### Phase 0 — Existing project audit and constraints

- Inspect the current Ritav repository, branches, frontend/backend architecture and deployment.
- Identify which features already exist and which are missing.
- Build a dependency/license inventory.
- Define supported OS/version targets.
- Decide what can run in browser versus native desktop/mobile runtime.
- Record the current app's performance bottlenecks before adding more code.
- Create architecture decision records (ADRs).

### Phase 1 — Local core and data model

- Local profile and local database.
- Local API/runtime process.
- Agent/workflow definitions and migrations.
- Secure local secret store.
- Basic logs and audit structure.
- Offline operation.
- Export/backup/restore.

**Exit criteria:** A single user can create and save a real agent/workflow and execute a deterministic local task without a Ritav cloud compute service.

### Phase 2 — Workflow builder and execution engine

- Canvas, nodes, typed ports and schema validation.
- Trigger engine.
- Data mapping and conditions.
- Execution state machine.
- Pause/resume/cancel.
- Logs, errors and retries.
- Durable checkpoints and local job queue.

**Exit criteria:** A workflow can trigger, execute multiple real nodes, survive app restart at a checkpoint, show truthful logs and recover safely from a simulated failure.

### Phase 3 — Integrations and webhooks

- Universal HTTP connector.
- OAuth and API-key secret storage.
- Connector SDK and first built-in connectors.
- Webhook receiver and signature validation.
- Polling and rate limits.
- Importable OpenAPI specs.

**Exit criteria:** At least a small useful connector set performs actual read/write actions with secure credential handling, error handling and tests.

### Phase 4 — AI model and agent runtime

- Model registry.
- External API adapters.
- Local Ollama/llama.cpp adapter where supported.
- Agent loop and tool calls.
- Streaming and structured outputs.
- Budgets, timeouts, cancellation and fallback.
- Human approval.

**Exit criteria:** A user can run the same agent against a chosen cloud model or a compatible local model, with provider and data flow visible.

### Phase 5 — Knowledge, memory and multi-agent

- Document ingestion/indexing.
- Local embeddings/vector search.
- RAG citations.
- Memory scopes and controls.
- Specialist agents and supervisor/crew patterns.
- Evaluations and trace view.

**Exit criteria:** Agents can answer from a local knowledge base with verifiable source references and cooperate through bounded, traceable task handoffs.

### Phase 6 — Ritav Personal Host and remote access

- Signed host installer/service.
- Device identity and QR pairing.
- LAN connection.
- VPN/mesh connection adapter.
- NAT traversal/rendezvous.
- Encrypted relay fallback.
- Remote task dispatch and logs.
- Host permissions and revocation.

**Exit criteria:** A phone can securely control a paired online computer from a different network, and the task executes on that computer. If it is offline, Ritav correctly reports waiting/offline and does not fake execution.

### Phase 7 — Computer-use, browser and coding agents

- Browser connector.
- DOM/accessibility-based browser actions.
- Desktop control adapter.
- Sandboxed code/terminal runtime.
- Git repository tools.
- Diff review, tests and approval gates.

**Exit criteria:** A controlled coding/browser task can run in a sandbox, show an audit trail and require approval for risky actions.

### Phase 8 — Team and user-owned server

- Self-hosted control plane.
- Multi-user workspaces and RBAC.
- Server registration and worker pools.
- Team approvals/audit.
- Secret scoping and per-project isolation.
- Backup, recovery and operations documentation.

**Exit criteria:** A team can operate multiple user-owned runtimes from different locations without one user's private data or device permissions leaking to another.

### Phase 9 — Marketplace, developer ecosystem and advanced capabilities

- Signed plugins/custom nodes.
- Template gallery.
- SDK/CLI/OpenAPI.
- Git/CI integration.
- Advanced analytics/evaluation.
- A2A and additional agent protocols.
- Voice/multimodal features.

**Exit criteria:** Third-party extensions can be installed, permission reviewed, updated, rolled back and removed safely.

---

## 11. Acceptance criteria: “working, not just for show”

A feature is complete only when all applicable checks pass.

### 11.1 Universal feature checklist

- [ ] UI control is connected to a real operation.
- [ ] Operation works in the supported runtime(s).
- [ ] Inputs validated on client and trusted runtime.
- [ ] Permission policy enforced server/runtime-side, not only in UI.
- [ ] Data locality policy enforced.
- [ ] Success state reflects verified completion.
- [ ] Failure state contains useful error and recovery path.
- [ ] Cancellation works and stops future side effects where possible.
- [ ] Offline/timeout/reconnect behavior tested.
- [ ] Persistent state survives restart where promised.
- [ ] Logs/trace do not expose secrets.
- [ ] Resource limits and rate limits work.
- [ ] Accessibility and mobile behavior tested.
- [ ] Unit, integration and end-to-end tests exist.
- [ ] Documentation explains OS/provider limitations.

### 11.2 Workflow acceptance tests

- [ ] Build a trigger → HTTP request → data transform → IF → notification workflow.
- [ ] Test both true and false branches.
- [ ] Test missing credentials.
- [ ] Test API timeout and rate limit.
- [ ] Test retry/idempotency/deduplication.
- [ ] Pause at human approval, approve and resume.
- [ ] Reject an action and verify the downstream node never executes.
- [ ] Kill worker mid-execution and recover from a checkpoint.
- [ ] Export/import workflow and verify equivalent behavior.
- [ ] Confirm no hidden cloud execution for a local-only workflow.

### 11.3 Agent acceptance tests

- [ ] Agent calls only permitted tools.
- [ ] Invalid tool arguments are rejected.
- [ ] Tool output is treated as untrusted input.
- [ ] Max turns/tool calls/token cost are enforced.
- [ ] User can cancel the run.
- [ ] Cloud provider is visible before sending data.
- [ ] Local model remains local.
- [ ] Handoff returns correct structured result.
- [ ] Long session is summarized without losing essential state.
- [ ] Sensitive/high-risk actions pause for approval.

### 11.4 Remote host acceptance tests

- [ ] Pair a phone and desktop using one-time pairing.
- [ ] Reject unauthorized pairing.
- [ ] Revoke paired phone and verify access stops.
- [ ] Execute a local file operation only inside an approved folder.
- [ ] Execute a sandboxed coding task on host.
- [ ] Stream progress to remote phone.
- [ ] Lose internet and reconnect without duplicate action.
- [ ] Test direct network and relay fallback.
- [ ] Verify relay cannot decrypt payload.
- [ ] Host sleep/offline state is accurately shown.
- [ ] Team member cannot access a host outside their workspace permissions.

---

## 12. Licensing, reuse and product-selection rules

- Do not copy proprietary UI, code, names, logos, templates or brand assets.
- Maintain a third-party software register with exact version, repository URL, license, copyright notices and modifications.
- Re-check licenses for each dependency and plugin release; a product website may have different license terms from its open-source engine or SDK.
- Distinguish open-source, source-available, free tier, hosted SaaS and paid enterprise features.
- n8n Community Edition uses the Sustainable Use License (SUL), not a conventional OSI-approved open-source license. Its official FAQ says customer-facing workflow creation/configuration through another UI/API/MCP/AI agent can require a commercial license. Do not embed n8n as the backend of a customer-facing workflow-builder SaaS without a written license review/permission.
- Flowise's code is Apache-2.0 according to its repository, but its team announced project EOL in August 2026. Archived code may be studied or forked subject to its license; do not assume ongoing upstream security maintenance.
- Dify's current project license is described by its own site as an Apache-2.0-derivative license; review the actual license file and additional terms carefully rather than calling it plain Apache-2.0 without qualification.
- Use compatible libraries and protocols where they reduce work, but retain an independent Ritav workflow schema, permission model and product identity.
- Do not depend on a hosted provider's private API unless it is documented, authorized and stable.

---

## 13. Product UX requirements

### 13.1 Main navigation (proposed)

- Home
- AI Chat
- Agents
- Agent Teams
- Automations / Workflows
- Knowledge
- Integrations
- Devices & Servers
- Approvals
- Executions / Activity
- Models
- Marketplace
- Developer Tools
- Settings / Security

### 13.2 “Run location” must be visible

Every agent/workflow run should display a location label:

- This device (local)
- My laptop (paired host)
- My home PC (paired host)
- My private server
- Team server
- Selected cloud provider/runtime

The user can open a data-flow summary: which content remains local, which external service receives a request and what relay metadata is involved.

### 13.3 Simple and advanced modes

- Beginner mode: natural language setup, templates, guided authentication, preview and clear approval steps.
- Advanced mode: graph editor, code, JSON schemas, retries, runtime routing, tool policies, trace debugging and developer APIs.
- Never remove advanced controls; place them behind expandable sections.

### 13.4 Accessibility and localization

- Gujarati, English and additional languages through translation files.
- No text embedded in images for primary UI labels.
- Keyboard navigation and screen-reader support.
- Scalable text and contrast settings.
- Reduced motion and low-power mode.
- Consistent error language and plain explanations.

---

## 14. Risks and realistic limitations

1. **Local execution requires the device to be available.** A sleeping/offline computer cannot run a new local task unless a supported wake mechanism or always-on server exists.
2. **Mobile operating systems restrict background services, filesystem access, shell execution and screen automation.** Mobile is primarily a controller and limited local runtime, not a full Windows/Linux host replacement.
3. **Local AI speed depends on hardware and model.** Large models may not fit a phone's RAM/VRAM and may be much slower than a cloud model.
4. **Some integrations require inbound webhooks.** Local users need a public endpoint, tunnel, polling or a user-owned server to receive such events.
5. **A relay may be required for difficult NAT/firewall networks.** End-to-end encryption protects content, but connection metadata may still be visible to the relay operator.
6. **Cloud models process data outside the device.** This is inherent to calling a hosted model API; disclose the provider and user-selected data boundary.
7. **External APIs can change, rate-limit or reject requests.** Connectors need versioning, tests, retries and clear error messages.
8. **Agentic systems can make mistakes.** Use tool scopes, validation, approval and evaluation; do not promise perfect autonomy.
9. **Browser automation can break when websites change.** Prefer official APIs, use semantic locators and offer human fallback.
10. **“Exactly once” cannot be guaranteed for every third-party side effect.** Use idempotency keys, deduplication and compensating actions.
11. **Running untrusted code is dangerous.** Isolate it and restrict network, filesystem and process access.
12. **Desktop remote control is sensitive.** Require visible consent, strong pairing, short-lived credentials, device revocation and audit.
13. **All 38 competitor platforms cannot be replicated by copying a feature checklist.** Prioritize a coherent architecture and complete end-to-end features.

---

## 15. Recommended source references

These official pages were used as the primary research starting points. Product documentation changes over time; verify the exact release/version before implementation.

### Automation and orchestration

- [n8n product](https://n8n.io/)
- [n8n documentation](https://docs.n8n.io/)
- [n8n license FAQ](https://support.n8n.io/article/can-i-use-your-license-for-my-use-case)
- [Zapier overview](https://help.zapier.com/hc/en-us/articles/37518970271245-What-is-Zapier)
- [Zapier press/about](https://zapier.com/press)
- [Make](https://www.make.com/)
- [Activepieces](https://www.activepieces.com/)
- [Activepieces MCP](https://www.activepieces.com/mcp/ai)
- [Pipedream](https://pipedream.com/)
- [Node-RED about](https://nodered.org/about/)
- [Node-RED documentation](https://nodered.org/docs/)
- [Power Automate documentation](https://learn.microsoft.com/en-us/power-automate)
- [Workato documentation](https://docs.workato.com/)
- [Workato AIRO](https://docs.workato.com/en/airo)
- [Windmill documentation](https://www.windmill.dev/docs/)
- [Kestra documentation](https://kestra.io/docs)
- [Kestra architecture](https://kestra.io/docs/architecture)
- [Kestra about/founders](https://kestra.io/about-us)
- [Temporal durable execution](https://docs.temporal.io/durable-execution)
- [Temporal about](https://temporal.io/about)

### AI builders and agent frameworks

- [Dify](https://www.dify.ai/)
- [Flowise documentation](https://docs.flowiseai.com/)
- [Flowise GitHub/license](https://github.com/FlowiseAI/Flowise)
- [Flowise sunset notice](https://flowiseai.com/sunset)
- [Langflow documentation](https://www.langflow.org/docs/)
- [CrewAI documentation](https://docs.crewai.com/)
- [LangGraph](https://www.langchain.com/langgraph)
- [LangChain about/history](https://www.langchain.com/about)
- [Microsoft AutoGen](https://microsoft.github.io/autogen/)
- [Microsoft Agent Framework overview](https://learn.microsoft.com/agent-framework/overview)
- [Microsoft Agent Framework release-candidate announcement](https://devblogs.microsoft.com/foundry/microsoft-agent-framework-reaches-release-candidate/)
- [OpenAI Agents SDK](https://developers.openai.com/api/docs/guides/agents/sdk)
- [OpenAI agent-building guide](https://developers.openai.com/tracks/building-agents)
- [LlamaIndex](https://www.llamaindex.ai/)
- [Agno documentation](https://docs.agno.com/)
- [Agno AgentOS runtime](https://docs.agno.com/features/runtime)
- [Agno Control Plane](https://docs.agno.com/features/control-plane)
- [Agno Studio](https://docs.agno.com/agent-os/studio/introduction)

### Managed enterprise agent products

- [OpenAI platform](https://platform.openai.com/)
- [Google ADK](https://google.github.io/adk-docs/)
- [Google Cloud](https://cloud.google.com/)
- [Amazon Bedrock Agents](https://docs.aws.amazon.com/bedrock/latest/userguide/agents.html)
- [Microsoft Copilot Studio](https://learn.microsoft.com/microsoft-copilot-studio/)
- [Salesforce Agentforce](https://www.salesforce.com/agentforce/)
- [Lindy](https://www.lindy.ai/)
- [Gumloop](https://www.gumloop.com/)
- [Relevance AI](https://relevanceai.com/)
- [Botpress documentation](https://botpress.com/docs/)
- [Voiceflow documentation](https://www.voiceflow.com/docs)

### Coding agents and computer-use tools

- [OpenHands](https://openhands.dev/)
- [OpenHands Docker sandbox documentation](https://github.com/OpenHands/docs/blob/main/openhands/usage/sandboxes/docker.mdx)
- [OpenClaw](https://openclaw.ai/)
- [OpenClaw remote access](https://docs.openclaw.ai/gateway/remote)
- [OpenClaw network and security model](https://docs.openclaw.ai/network)
- [OpenClaw remote nodes FAQ](https://docs.openclaw.ai/help/faq/remote-gateways-and-nodes)
- [AutoGPT](https://agpt.co/)
- [Devin / Cognition](https://cognition.com/)
- [SWE-agent GitHub](https://github.com/SWE-agent/SWE-agent)
- [Browser Use](https://browser-use.com/)
- [Skyvern](https://www.skyvern.com/)

### Local inference and secure connectivity

- [Ollama documentation](https://docs.ollama.com/)
- [llama.cpp GitHub](https://github.com/ggml-org/llama.cpp)
- [MLC LLM documentation](https://llm.mlc.ai/docs/)
- [ONNX Runtime GenAI](https://onnxruntime.ai/docs/genai/)
- [WebLLM](https://webllm.mlc.ai/)
- [WireGuard](https://www.wireguard.com/)
- [Tailscale encryption](https://tailscale.com/docs/concepts/tailscale-encryption)
- [Tailscale connection types](https://tailscale.com/docs/reference/connection-types)
- [Cloudflare Tunnel](https://developers.cloudflare.com/tunnel/)
- [WebRTC](https://webrtc.org/)

---

## 16. Final mandatory instruction for Ritav development

The following list is the complete research scope that must be covered when implementing Ritav:

**n8n, Zapier, Make (Integromat), Activepieces, Pipedream, Node-RED, Microsoft Power Automate, Workato, Windmill, Kestra, Temporal, Dify, Flowise, Langflow, CrewAI, LangGraph, Microsoft AutoGen, Microsoft Agent Framework, OpenAI Agents SDK, LlamaIndex, Agno, OpenAI Agent Builder/AgentKit, Google Agent Development Kit (ADK), Gemini Enterprise Agent Platform, Amazon Bedrock Agents, Microsoft Copilot Studio, Salesforce Agentforce, Lindy, Gumloop, Relevance AI, Botpress, Voiceflow, OpenHands, OpenClaw, AutoGPT, Devin, SWE-agent, Browser Use, Skyvern and OpenAI computer-use capabilities.**

**All relevant, feasible and legally reusable features, functions, workflows, agent capabilities, integrations, operating patterns, developer tools, monitoring, security controls, user experience patterns and real execution behaviours from these products must be studied and implemented in Ritav as working features—not merely displayed as buttons, cards, mock screens or non-functional demos.**

The implementation must be original, modular, secure, optimized and local-first. If a competitor performs a feature on its own hosted backend, Ritav must not automatically copy that hosting dependency. First determine whether the job can be executed locally on the user's current device, the user's paired computer or the user's own server. Keep it there by default. When the user deliberately chooses an external model/API or an external service, send only the data needed for that chosen operation. If a feature genuinely needs an internet-reachable relay, webhook endpoint, external provider or user-selected cloud service, explain that requirement and provide a user-owned/self-hosted option wherever technically practical.

The user must be able to make their own desktop/laptop act as a Ritav server/host, pair it with Ritav mobile, tablet and other desktop apps, and operate that computer from anywhere in the world while the host is online. The user must also be able to add their own VPS, NAS, dedicated server or on-premises server. A team must be able to connect several user-owned machines/servers, collaborate from different locations and apply role-based permissions without losing host-owner control.

Build the desktop/laptop experience completely. Implement as much as each mobile/tablet OS genuinely allows, with a specialized touch-friendly experience and clear platform limitations. Above all, optimize rendering, memory usage, background jobs, network traffic, database queries, model loading and execution scheduling so the application remains responsive. Do not claim a feature is complete until it passes real end-to-end tests, failure/recovery tests, security tests and performance tests.

**This document is a proposed specification and research blueprint. Before changing the actual Ritav repository, inspect its current structure and preserve existing functionality; identify existing features first, then implement only the missing or incomplete parts in isolated, testable changes.**
