# AI Models, Agents & Tools — Phase 4

Status: implementation, regression tests, and CI verification passed on `main`.

## Scope delivered

### Model execution
- Retains the provider-neutral BYOK gateway and role-specific key/model assignment.
- Retains multiple provider keys, model discovery, live key/model verification, local model servers, daily token/cost budgets, data minimization and local-only project enforcement.
- Retains true Android on-device GGUF inference. Model files remain user-imported, app-private and are never silently sent to a cloud provider.
- Built-in tools are now described in the agent system prompt. The model can request a bounded tool call using Ritav's explicit structured marker; Ritav executes the curated local tool and sends the result back for a synthesis turn when the budget permits.
- Local GGUF inference can use the same curated tools and synthesize their results without leaving the device.
- Tool markers are parsed with balanced JSON braces, must be standalone lines, and are ignored inside fenced Markdown code blocks. The built-in catalog remains limited to calculator, JSON extraction, project-scoped shared-memory search and device clock.

### Multi-agent execution
- Supervisor delegation now launches independent specialist tasks concurrently after the supervisor plan is produced.
- Parallel Crew now executes specialists concurrently rather than sequentially, then performs a lead synthesis.
- Parallel results are collected in deterministic trace order; token totals and handoff records are aggregated after all specialists complete.
- Agent runtime exceptions are converted into traceable failed handoffs. Coroutine cancellation still propagates and is not swallowed.
- Every team trace now records operational execution success/failure counts, percentage and an explanatory rubric summary. This is execution telemetry, not a claim that the answer is factually correct.

### MCP and A2A interoperation
- MCP registration now performs a Streamable HTTP JSON-RPC initialize + tools/list handshake rather than a generic GET probe.
- MCP endpoint policy is classified only from the shared endpoint validator. Transport/runtime exceptions are reported as `OFFLINE`; error-message text is never used to infer a security-policy block.
- Ritav can list tools from a verified MCP endpoint and call a selected tool with JSON arguments.
- Each MCP tool execution requires a direct user action on **Approve & Run MCP Tool**. Tool name must be advertised by the endpoint. Remote code is never downloaded or dynamically executed.
- A2A Agent Card probing resolves its advertised `url` or first `supportedInterfaces[].url`, validates that RPC destination, and stores it separately from the card URL.
- Ritav can submit an A2A `tasks/send` request only after the user taps **Approve & Send A2A Task**.
- Both protocols use the shared endpoint SSRF/TLS policy. Public hosts require HTTPS; only explicit loopback/private or `.local` targets may use HTTP. Redirects are disabled for protocol requests.
- Protocol invocation attempts are recorded in the local workspace audit history without storing API credentials.

## Explicit compatibility limits
- MCP support in this phase is Streamable HTTP JSON-RPC. It does not implement stdio process launching or a separate legacy SSE-only transport.
- MCP authentication profiles (OAuth/custom authorization headers) are not yet configurable. Endpoints requiring such credentials will not connect until a dedicated credential/consent design is implemented.
- A2A invocation uses the JSON-RPC `tasks/send` method and the endpoint URL advertised by the Agent Card. A peer that only supports a different A2A transport/version may remain unsupported.
- Provider-native function-calling payloads are not yet normalized across vendors; model-to-built-in-tool requests use Ritav's explicit text marker protocol. Remote MCP/A2A tools are user-invoked from the Ecosystem panel, not silently auto-called by model output.
- Tool output and remote peer responses are untrusted data. They do not grant permissions or override project instructions.
- Execution success percentage measures non-empty, non-blocked handoff outputs only. It does not score factuality, reasoning quality or task usefulness.

## Verification targets
- Android JVM unit tests: parallel specialist overlap for Supervisor Delegation and Parallel Crew, deterministic trace order, bounded calls, nested JSON tool parsing, code-fence marker rejection, approval-required MCP/A2A calls, public-endpoint HTTPS enforcement, and honest `OFFLINE` reporting for unreachable local MCP endpoints.
- Rust host security tests and Python security audit remain part of the repository's existing CI.
- Android debug unit tests and debug assembly are run through the repository's GitHub Actions workflow.
- Physical device and real external peer tests remain deferred until the user's final combined device-testing pass.

## Latest CI verification

- Result: **success** — GitHub Actions run [46145651647](https://github.com/darshandpatel63-prog/Ritav.agi.agent/actions/runs/46145651647).
- Verified commit: `c303738213a4d7b999b7b625412d468442ea282d`.
- Passed stages: pinned llama.cpp/native prerequisites, Python Zero-Trust audit, Rust security tests, `cargo test`, Android JVM unit tests, and `:app:assembleDebug`.
- Runtime diagnostics confirmed the metadata endpoint is `BLOCKED_POLICY` and an unreachable loopback MCP endpoint is `OFFLINE`.
- Regression coverage includes actual parallel specialist overlap with deterministic trace order, the real `org.json` JVM implementation, bounded structured tool calls, approval-gated MCP/A2A, TLS/SSRF enforcement, local model/tool budget behavior, and data minimization.
- Physical device inference and real external MCP/A2A peer verification remain deferred to the user's final combined device-testing pass.
