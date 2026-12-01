# Computer / App / Web — Phase 5

Status: **In progress**. Work is committed incrementally to `main`; do not mark this phase complete until all required platform adapters, permission checks, regression tests and CI gates are verified.

## Official roadmap scope

- OS-visible app discovery and connection.
- Browser and website targets as separate graph/connectors.
- Origin-scoped website capabilities and consent.
- Computer use through supported native accessibility, desktop or browser adapters.
- Observe -> Identify -> Plan -> Policy -> Permission -> Act -> Re-observe -> Verify.
- Honest platform limitations; no authentication, DRM, anti-cheat or OS security bypass.

## Existing implementation inspected

- Android app discovery uses `PackageManager.queryIntentActivities(ACTION_MAIN/CATEGORY_LAUNCHER)` and does not request `QUERY_ALL_PACKAGES`.
- App launch uses Android launch intents. Text sharing uses an explicit package-scoped `ACTION_SEND` intent.
- Browser read-only inspection performs HTTPS GET and extracts a bounded semantic summary from returned HTML.
- Browser mutations require an explicit approval flag and dispatch to a paired Personal Host; without a host, the result is reported as waiting/offline.
- Website connectors already model per-origin capability lists, five consent choices, revoke/restore, and assignment to agents.

## Phase 5 implementation slices

### 5.1 Browser navigation and redirect safety

Implemented:
- OkHttp automatic redirects are disabled for the browser inspector.
- Each HTTP redirect is resolved relative to the current URL and re-validated before the next request.
- Redirect destinations must remain credential-free HTTPS, stay within the connected website-origin allow-list, and pass the shared SSRF/private-address/metadata guard.
- A dedicated OkHttp DNS resolver validates every resolved address and passes only the validated address list to the connection, preventing a second unvalidated DNS lookup (DNS-rebinding protection).
- Redirect loops and chains beyond five hops are blocked.
- HTML responses are capped at 180,000 bytes, including chunked responses.
- Tests cover same-origin and explicitly allow-listed cross-origin HTTPS redirects, downgrade/private/metadata/credential/script-scheme rejection, and DNS answers containing loopback, private, CGNAT, link-local, multicast, ULA or documentation ranges.
- Explicitly selected desktop hosts no longer silently fall back to another paired host when the selected ID is missing.
- The 8-step UI card is labelled and implemented as a policy-flow simulation; it never reports a demo as live computer-use verification.

Commit: `3c96f1a` (followed by compile type corrections and regression tests).

### 5.2 Explicit Website agent grants and diagnostic honesty

Implemented:
- Website origin creation requires a connected Browser parent in the active project.
- The dialog defaults to the minimum `READ + NAVIGATE` grants needed for supported page inspection and displays the full 12-capability list.
- Agent assignment is optional and explicit. New origins are owner-operated by default; no agent is silently granted access. Only agents in the active project may be selected.
- Agent use continues to require the selected agent to be explicitly assigned and independently hold every capability required by the requested action.
- Connector diagnostics report URL/SSRF policy acceptance only. They explicitly do not claim a live TLS handshake or network-reachability test.

Regression coverage verifies the required capability set for inspection, DOM extraction, click, fill and submit actions, plus rejection of non-HTTPS and credential-bearing origin inputs.

### 5.3 Browser action identity selection and truthful UI

Implemented:
- The Browser DOM panel now lets the user choose Owner / Manual or one of the agents explicitly assigned to the selected Website connector.
- The chosen agent ID is passed into the ViewModel and checked against connector assignment, project ownership, connector capability grants, and the agent's own capability grants before an action can proceed.
- Switching Website connectors clears the previous agent selection so an identity cannot silently carry across origins.
- UI labels no longer claim a verified accessibility connector. Android inspection remains limited to fetched HTML; the new desktop CDP adapter is available behind owner grants and exact origin allow-lists, pending CI and disposable-browser verification.

### 5.4 Desktop Chrome/Chromium browser-control adapter

Implemented in code; deterministic Rust security, bounded transport-parser, and loopback mock-CDP dispatch tests have been added, while CI and real disposable host-browser verification remain pending:
- The Rust Personal Host has a dedicated `browser-control` capability and `/api/control/browser-action` route. It is not part of the default host allow-list.
- Browser Control is only reported by the host when the owner has both explicitly granted `browser-control` and configured a valid non-empty `RITAV_BROWSER_ALLOWED_ORIGINS` list of bare HTTPS origins.
- The Android controller independently requires the paired host to grant `BROWSER_CONTROL`; the website connector and optional assigned agent are independently checked before dispatch.
- The host connects only to the loopback Chrome/Chromium DevTools port (`RITAV_CHROME_DEBUGGING_PORT`, default 9222). The user must already have the exact requested HTTPS URL open in a dedicated, non-default browser profile; the adapter does not navigate to arbitrary pages or attach to a supplied remote endpoint.
- Only `CLICK_SELECTOR`, `FILL_INPUT`, and `SUBMIT_FORM` are supported, each requiring the app's explicit approval and a host-side approval marker. Selectors are capped at 512 characters and values at 2,048 characters.
- CDP actions execute in a separate isolated page world. Clicks are limited to visible same-origin links and button controls. Fill is limited to ordinary text-like inputs and textareas. Password, OTP, payment, token/secret, hidden, and file controls are blocked. Submissions containing sensitive controls or targeting another origin are blocked.
- The adapter does not expose arbitrary user-supplied JavaScript, cookies, browser storage, password manager data, or page source. Filled values are redacted from local action previews and remote dispatch logs. Native and ARIA read-only fields are not fillable. The local DevTools target-list parser rejects chunked/incomplete/malformed responses, caps response headers at 16 KiB and target JSON at 512 KiB. The result reports dispatch, not successful completion of the website's workflow.
- Installer guidance documents a separate Chrome profile and explicit origin/capability variables. Never attach an everyday browser profile or sign into sensitive accounts.
- Chrome 136+ requires a non-default `--user-data-dir` for remote debugging. References: [Chrome remote debugging changes](https://developer.chrome.com/blog/remote-debugging-port) and [DevTools remote debugging](https://developer.chrome.com/docs/devtools/remote-debugging/local-server/).

### 5.4.1 Android bounded static HTML semantic extraction

Implemented with JVM regression coverage:
- HTML input is capped at 180,000 characters in the extractor, and the requested result count is clamped to 0–60.
- A bounded tag-stack pass removes comments and script/style/noscript/template content before extraction. Hidden, ARIA-hidden and CSS-hidden subtrees suppress all nested descendants, including nested same-name containers. An unclosed hidden ancestor or incomplete HTML comment fails closed and suppresses the rest of the bounded document.
- Password, hidden, file, OTP/token/secret, payment-card, PIN, bank-account and related sensitive input metadata are excluded rather than shown as actionable fields. Sensitivity checks include associated labels, placeholders, titles and ARIA metadata.
- Textarea and select controls are summarized from labels and non-sensitive metadata only. Textarea contents, selected values and option labels are never extracted; an unclosed textarea/select suppresses the remaining source to avoid misreading user data as page markup.
- Buttons may use ARIA labels or titles when they have no visible text. Inputs can use associated labels, names, ARIA labels, placeholders and titles.
- Common named and numeric HTML entities are decoded once, preserving literal escaped entities without a second decode pass. Only HTTP(S) and relative links are summarized; query strings, fragments, and credential-bearing URLs are omitted, and JavaScript/data/VBScript/file schemes are rejected after entity decoding.
- This remains a bounded static HTML heuristic. It does not execute JavaScript, build a standards-complete DOM, resolve CSS classes/stylesheets, recover all malformed visible markup, or inspect dynamic single-page applications.

Regression tests cover visible controls and labels, textarea/select metadata without user values or option text, unclosed form-control fail-closed behavior, deeply nested hidden subtrees, malformed unclosed hidden ancestors/comments, sensitive inputs (including associated labels), unsafe links (including entity-encoded active schemes), URL query/fragment/credential redaction, entities, truncation, and output-count clamping. The Python CI security audit now guards the tag-stack, visibility-filter, and link-redaction boundaries.

### 5.5 User-consented Android Accessibility adapter

Implemented in code; Android CI and physical-device checks are pending:
- A dedicated `RitavAccessibilityService` is declared with `BIND_ACCESSIBILITY_SERVICE`, an explicit service intent filter, and a bounded XML event configuration. The initial XML package scope is Ritav itself; the service expands it only after app consent and explicit app selection. It does not set `isAccessibilityTool=true`.
- Enabling the feature requires two separate affirmative steps: the user accepts Ritav's in-app disclosure, then manually enables the service in Android Accessibility Settings. Ritav cannot enable it on the user's behalf.
- The owner must select one or more installed launcher apps. The service's runtime `packageNames` filter contains only those selected apps plus Ritav itself (so the app can receive queued commands). With no selected apps or app-level consent disabled, the service is scoped to Ritav itself and refuses external-app actions. Android Settings, Permission Controller, System UI, Setup Wizard, Device Policy, and package-installer packages are blocked.
- Launcher discovery results are normalized by a pure JVM policy: the app's own package, malformed/protected system packages and empty package IDs are excluded; duplicate launcher activities collapse to one package; blank labels fall back to the package ID; output is sorted and capped at 60. PackageManager remains the only candidate source, so this normalization cannot broaden OS package visibility.
- Queued commands are cleared whenever app-level consent is revoked or the selected Allowed Apps set changes. A pending approval is also cleared when its target package is no longer allowed. JVM policy tests cover unchanged scope, changed scope, removed target package and consent revocation.
- Window events are used only to keep the current allowed package/status. Screen content is read only when the user explicitly asks to inspect the current screen; no screenshots, gestures, audio, clipboard, notifications, or background screen recording are used.
- Supported explicit chat commands: `inspect current screen`, `tap <visible label>`, `type "text" into "field"`, `scroll up/down`, and `confirm screen action` (with basic Gujarati/Roman-Gujarati inspect, tap, and scroll phrases). Commands are queued in Ritav; the user switches to an allowed foreground app and presses Android's Accessibility button/shortcut to execute them. This prevents an action requested in Ritav from mistakenly operating Ritav's own chat screen.
- The command adapter is reached only from the owner's direct chat submission path; it is not registered as an agent/model tool and never consumes an assistant reply or model-generated plan. Only one explicit command is accepted. Multi-action target phrases such as "tap Save, then tap Send" are rejected, while an exact compound label for one control (for example, "Save and continue") remains valid. Optional low-risk auto-approval applies only to that single user-authored command and defaults off; high-impact actions always require a second confirmation.
- Actions use visible AccessibilityNodeInfo elements and native node actions only; there are no blind coordinates or arbitrary JavaScript. Labels must match exactly (or a full resource-ID suffix); substring/ambiguous matches are rejected. Pending approvals expire after 90 seconds and are tied to the foreground package plus target view ID/class; a changed app or target aborts execution. The service re-checks that the same allow-listed app remains foreground immediately before dispatch.
- Safe-action auto mode is a separate opt-in and defaults off. When it is off, the first shortcut press requests approval and a second press executes; users may instead queue `confirm screen action` in Ritav, return to the same target app, and press the shortcut. High-impact controls (send/submit/delete/pay/purchase/transfer/grant/install/etc.) always require a second confirmation within 90 seconds, even when safe-action auto mode is enabled.
- Password, OTP, PIN, payment/bank-account, token/secret, hidden, file, attachment, and upload controls are not read, typed into, or clicked. Editable field contents are not included in screen summaries. Android Settings, permission controllers, system UI, setup wizard, and package installer packages are excluded from the selectable package scope.
- Screen commands and pending confirmations carry the requesting project ID and expire after 90 seconds. After the user presses the Accessibility shortcut on an allowed foreground app, screen summaries remain in process memory and are attached once to a prompt in that same project only, provided it is still `LOCAL-ONLY` and the snapshot is under 90 seconds old. They are never shared across projects or written as raw screen text into Room/chat/audit logs. The raw chat command, target labels, and typed values are replaced with a generic summary in durable chat history and agent prompt context; screen commands are not added to the local RAG learning store. The ViewModel permits both queueing and consuming screen context only in a `LOCAL-ONLY` project so screen contents and typed commands are not sent to BYOK or remote AI providers. If the app process dies, consent is revoked, the project changes privacy mode, or the snapshot expires, the transient observation is discarded.
- App-level Revoke atomically disables safe-action mode, clears the package allow-list and limits Ritav's service filter to Ritav itself; the user can also turn the service off in Android Settings at any time.
- This build is suitable for private/sideload testing only until distribution-policy review. Google Play's AccessibilityService policy says non-disability apps must not use the API for agents that autonomously initiate, plan, and execute actions; user consent is necessary for access but does not override that separate Play distribution rule. References: [Android AccessibilityService guide](https://developer.android.com/guide/topics/ui/accessibility/views/service), [Google Play AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491).

## Remaining work (not yet implemented/verified)

1. Pass CI for the combined Rust/Android Accessibility change set and fix any compile or test failures.
2. Add Android instrumentation/device tests for service enable/disable, exact package scoping, opt-in revoke, foreground-app change abort, unique element matching, safe auto-action gating, high-impact second confirmation, and sensitive-field rejection.
3. Add real disposable Chrome/Chromium host integration tests for click/fill/submit, wrong tab, cross-origin links/forms, sensitive and read-only fields, invalid DevTools WebSocket endpoint, missing host grants, and missing origin allow-list. Rust unit tests now cover owner approval, exact origins, private/reserved/IP-literal hosts, payload bounds, sensitive-data firewall rejection, exact page-target matching, WebSocket endpoint validation, bounded local DevTools HTTP parsing, a mock CDP handshake/action sequence, and aborts when the active tab changes or is still loading; these do not replace live-browser integration tests.
4. Validate the desktop host adapter on Windows, macOS, and Linux using disposable browser profiles; no real-user profile is allowed.
5. Improve phone-side HTML handling for malformed/nested visibility markup and test dynamic/unsupported pages honestly; the Android fetch/parse path remains a lightweight static extractor, not a standards-complete DOM, full browser engine or JavaScript runtime.
6. Add Android instrumentation tests for PackageManager visibility and actual launch intents, plus device-level capability revocation, permission expiry, UI-shift abort/re-observation, Accessibility-button behavior and connector recovery. JVM tests now cover launcher-result normalization and queued/pending action invalidation when consent or app scope changes.

## Current platform truth

- Android: user-consented AccessibilityService code now queues explicit inspect/tap/type/scroll commands from Ritav chat, then runs them only after the user presses Android's Accessibility button in an allowed foreground app. Observations return as one-use in-memory context to the next LOCAL-ONLY agent prompt. The OS service is enabled manually by the user; app-level consent, package allow-list, service enabled state, shortcut availability, sensitive-node blocks, exact target matching, foreground re-check, and two-step high-impact approval are independent gates. Android CI and physical-device tests are pending.
- Android distribution: private/sideload testing is the intended path for this general-purpose agent implementation. Google Play policy remains a separate restriction for autonomous AI agents; user consent does not make an otherwise prohibited Play use eligible.
- Browser on Android: static public HTTPS page inspection exists with origin-scoped grants, bounded redirects, validated DNS answers, and an HTML size cap. The lightweight extractor now skips common hidden/sensitive regions and decodes basic HTML entities, but malformed nested markup and JavaScript-rendered single-page applications are not fully supported.
- Desktop: the Rust Personal Host has a dedicated Chrome/Chromium CDP adapter for approved click/fill/submit actions in a local dedicated profile, behind separate host and controller grants plus exact HTTPS origin allow-lists. CI and disposable-host tests are pending; do not treat it as verified until they pass.
- The 8-step card is a policy-flow simulation, not a live verifier. Accessibility hardware-button behavior, vendor-specific service enablement, and real-app node compatibility remain unverified until the user's final combined device-testing pass.

## Verification policy

A slice is complete only after targeted tests, the repository's Python/Rust/Android CI checks, and truthful documentation are updated. Device-only behavior must remain marked unverified until tested on a real device.
