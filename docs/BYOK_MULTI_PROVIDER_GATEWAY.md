# BYOK Multi-Provider Gateway (Bridge Mode) — Additive Spec v2.1

Status: ADDITIVE to Blueprint 2.0.0. Nothing in the locked blueprint is removed or weakened.
Date: 2026-10-20. Nature: planning/specification only; nothing here is implemented or verified.

## 1. Purpose
Until Ritav's own local intelligence is ready, the user can run the agent system on outside AI services using THEIR OWN API keys ("Bring Your Own Key"). When Ritav local intelligence is ready it is added as one more provider and can become the first choice. The agent graph, projects, permissions and security do not change when the provider changes.

## 2. User requirements (locked for this feature)
R1. The user can add API keys for many providers at once.
R2. The user can add MULTIPLE keys for the SAME provider.
R3. The user can use multiple AI models/providers at the same time (for example one agent on provider A, another on provider B).
R4. Inside a chat the user can switch from one model/provider to another at any moment, and the conversation continues.
R5. Optional "Auto-switch when limit reached" toggle. If ON, work does not stop when a key hits its limit: the gateway moves to the next key/model. If OFF, the user is told and chooses.
R6. Ritav local model is added later as a normal provider without redesign.
R7. Keys never leave the device except in the request to the provider the key belongs to.

## 3. Architecture
~~~text
Agent / Chat  ->  Model Request (provider-neutral)
      |
 Security Gate (Sensitive-Info Firewall, Finance firewall, Prompt-injection boundary, policy)
      |
 Routing Policy  ->  picks Provider+Model+Key
      |
 Key Vault (secure store, never exposes key to agents)
      |
 Provider Adapter (OpenAI-compatible | Anthropic | Google | Mistral | Groq | OpenRouter | Custom endpoint | Local server | Ritav-local)
      |
 Network Egress Allowlist (only that provider host) -> Internet
      |
 Response -> Output Boundary (untrusted text, no authority) -> Agent
~~~

### 3.1 Provider Adapter contract
Each adapter implements: listModels, capabilities (text, vision, tools, streaming, max context), send, stream, cancel, classifyError (rate-limit, quota-exhausted, invalid-key, overloaded, network, content-block, unknown), parseRetryAfter, validateKey (cheap test call, user-initiated).
Provider specifics (endpoints, headers, limits, model names) change often: they are NOT hard-coded in this spec. They live in a versioned provider registry file and must be verified from each provider's current official docs at implementation time.

### 3.2 Canonical conversation format
Ritav stores every chat in its own provider-neutral format (messages, attachments, tool calls, tool results, switch events). Adapters translate to/from each provider. This is what makes mid-chat switching possible. Tool-call and image formats differ per provider; the adapter must normalise them and mark anything it cannot translate.

## 4. Key Vault
- Keys are stored only in the platform secure store (Android Keystore-backed store, iOS/macOS Keychain, Windows DPAPI, Linux Secret Service) through the existing PlatformSecureLocalStore contract.
- Never in logs, crash reports, analytics, exports (unless inside a user-passphrase-encrypted export), URLs, clipboard history, screenshots (mask by default, reveal needs device authentication), or any model context. Agents and tools can only reference a key by opaque ID; they can never read its value.
- The Sensitive Information Firewall already treats API/secret keys as secrets: pasted keys are accepted ONLY by the Add-Key screen, never through chat input.
- Each key record: id, provider, label, masked tail (last 4), status, created, last-used, optional user-set soft limits (requests/tokens/amount per day/month), priority.
- Delete = secure wipe + removal from routing + audit entry (without the value).
- Never ship any developer-owned key inside the app.

## 5. Key pool, limits and auto-switch
Key states: ACTIVE, COOLING (temporary rate limit, retry after N seconds), EXHAUSTED (quota/billing limit until reset), INVALID (rejected), DISABLED (by user).
Rules:
1. Rate-limit error: honour retry-after, mark COOLING, try the next eligible key.
2. Quota/billing exhausted: mark EXHAUSTED, try the next eligible key.
3. Invalid key: mark INVALID, never retry automatically, notify user.
4. Network error: bounded retry with backoff, then fail; not counted as key exhaustion.
5. Circuit breaker per key and per provider to stop hammering a failing service.
6. Failover order is USER-DEFINED: (a) other keys of the same provider and model, (b) fallback chain the user wrote (provider/model list). The gateway never invents a provider the user did not add.
7. Auto-switch toggle: global default OFF; override per project and per agent. When ON, every switch shows a visible, non-blocking notice in the chat ("Switched to <label> because <reason>") and is written to the audit log.
8. Capability check before switching: if the target lacks something the task needs (vision, tools, context size) it is skipped; if nothing eligible remains the task pauses (never silently degrades) and the user is asked.
9. Context window differences: if the history does not fit the target model, the gateway summarises or truncates according to a visible policy and says so.
10. Idempotency: a request that failed mid-stream is not blindly replayed if it may have triggered tool actions; tool actions follow the normal approval/recovery rules.
11. Usage counters are local-only estimates; the provider's own dashboard stays the authority for billing.
12. Optional spend guard: per-day/month cap set by the user; reaching it behaves like EXHAUSTED.

## 6. Switching inside a chat
- A model chip in the chat header opens the picker (provider -> model -> key choice or "auto").
- A switch is recorded as a system event in the thread; the next turn uses the new model with the full canonical history.
- Agents in a project can each have their own default model. Switching a chat does not change agent permissions.
- Sensitive projects can be marked LOCAL-ONLY: such projects can never be routed to an outside provider; if no local model exists the task pauses with an explanation.

## 7. Security architecture
Threats and controls:
| Threat | Control |
|---|---|
| Key theft from device | secure store, masked UI, auth to reveal, wipe on delete, no export by default |
| Key leaked to model or logs | opaque IDs, redaction, firewall, log scrubbing tests |
| Malicious custom endpoint (exfiltration, SSRF) | custom base URL needs explicit user confirmation, HTTPS only, private/loopback addresses blocked unless the user marks it "local server", host shown in UI, host added to allowlist only after confirmation |
| Prompt injection from tool/web content steering the gateway | gateway decisions are made by deterministic policy, never by model text; routing/keys cannot be changed by agent output |
| Sensitive data sent to outside provider | firewall runs BEFORE every outbound request; finance hard-deny stays; LOCAL-ONLY projects; first-use disclosure per provider ("this content leaves your device") |
| Cost runaway / loops | per-agent and global rate caps, loop detection, spend guard, emergency stop cancels all in-flight requests |
| Response trust | output is untrusted text; ModelOutputBoundary applies; model output cannot grant permissions |
| TLS interception | certificate validation always on; no custom trust bypass; optional pinning only where the provider documents a rotation plan |
| Provider terms | user supplies own keys and accepts each provider's terms; Ritav does not resell or proxy access |

Network note: Bridge Mode needs outbound internet access. Network access is confined to the gateway module, and the egress allowlist permits only the user-approved provider hosts. Because it changes the product's privacy posture, it is a Blueprint Change Log item that needs explicit owner approval before implementation. Without network access only a local/offline provider can work.

## 8. Data model (additive)
ProviderAccount(id, providerType, displayName, baseUrl?, status)
ApiKeyRecord(id, providerAccountId, label, secureRef, maskedTail, state, priority, softLimits, createdAt, lastUsedAt)
ModelProfile(id, providerAccountId, modelId, capabilities, contextLimit, userAlias)
RoutingPolicy(id, scope[global|project|agent], preferred[], fallbackChain[], autoSwitch, localOnly, spendCaps)
SwitchEvent(id, threadId, from, to, reason[user|rate-limit|quota|invalid|capability], at)
UsageCounter(keyId, window, requests, tokensEstimate)
Note: secureRef points into the secure store; the key value is never in this database.

## 9. UI (mobile-first)
Settings -> AI Providers: provider list, Add key (paste field with paste-and-clear), test key, label, priority drag-order, limits, state badges.
Chat header: model chip, switch sheet, "Auto-switch" toggle, limit banner with one-tap "switch now / wait / stop".
Usage page: local estimates per key. Clear text whenever data leaves the device.

## 10. Local Ritav later (R6)
`ritav-local` is an adapter with capabilities and no network. Migration is a policy change (put it first in the chain). Verified-memory/skills layers stay provider-independent because memory belongs to Ritav, not to the provider.

## 11. Acceptance tests (must exist before release)
1. Key value never appears in logs, crash output, exports, model context, or screenshots (automated scan + manual).
2. Rate-limit on key A switches to key B only if auto-switch ON; OFF pauses and asks.
3. Invalid key never loops.
4. Mid-chat switch preserves history and records a SwitchEvent.
5. Capability mismatch blocks switch with explanation.
6. LOCAL-ONLY project cannot reach any outside host.
7. Custom endpoint to private IP is refused unless marked local.
8. Sensitive-data sample (OTP, UPI PIN, card, private key) is blocked before network.
9. Emergency Stop cancels in-flight requests and invalidates pending switches.
10. Fuzz tests on adapter response parsers and error classification.

## 12. Build order
Provider registry + canonical format -> Key Vault -> one adapter end-to-end -> routing/failover state machine -> chat switch UI -> more adapters -> usage/spend guard -> local adapter when ready.
