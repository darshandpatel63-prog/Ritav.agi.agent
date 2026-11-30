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

Implemented in code; CI and disposable host-browser verification are pending:
- The Rust Personal Host has a dedicated `browser-control` capability and `/api/control/browser-action` route. It is not part of the default host allow-list.
- Browser Control is only reported by the host when the owner has both explicitly granted `browser-control` and configured a valid non-empty `RITAV_BROWSER_ALLOWED_ORIGINS` list of bare HTTPS origins.
- The Android controller independently requires the paired host to grant `BROWSER_CONTROL`; the website connector and optional assigned agent are independently checked before dispatch.
- The host connects only to the loopback Chrome/Chromium DevTools port (`RITAV_CHROME_DEBUGGING_PORT`, default 9222). The user must already have the exact requested HTTPS URL open in a dedicated, non-default browser profile; the adapter does not navigate to arbitrary pages or attach to a supplied remote endpoint.
- Only `CLICK_SELECTOR`, `FILL_INPUT`, and `SUBMIT_FORM` are supported, each requiring the app's explicit approval and a host-side approval marker. Selectors are capped at 512 characters and values at 2,048 characters.
- CDP actions execute in a separate isolated page world. Clicks are limited to visible same-origin links and button controls. Fill is limited to ordinary text-like inputs and textareas. Password, OTP, payment, token/secret, hidden, and file controls are blocked. Submissions containing sensitive controls or targeting another origin are blocked.
- The adapter does not expose arbitrary user-supplied JavaScript, cookies, browser storage, password manager data, or page source. Filled values are redacted from local action previews and remote dispatch logs. The result reports dispatch, not successful completion of the website's workflow.
- Installer guidance documents a separate Chrome profile and explicit origin/capability variables. Never attach an everyday browser profile or sign into sensitive accounts.
- Chrome 136+ requires a non-default `--user-data-dir` for remote debugging. References: [Chrome remote debugging changes](https://developer.chrome.com/blog/remote-debugging-port) and [DevTools remote debugging](https://developer.chrome.com/docs/devtools/remote-debugging/local-server/).

### 5.5 Android Accessibility API policy boundary

Not implemented by design:
- Ritav is a general-purpose agent application, not a disability-support accessibility tool. Google Play's current Accessibility API policy prohibits general apps from using the API for autonomous agent actions that initiate, plan, and execute actions or decisions.
- Do not set `isAccessibilityTool=true`. Do not add a generic screen-reading/tapping/typing AccessibilityService for AI-generated actions.
- Android remains on OS-scoped launcher discovery, explicit launch/share intents, and user-visible actions. A narrowly scoped deterministic, human-authored macro workflow would require separate product and policy review before implementation.
- Reference: [Google Play AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491).

## Remaining work (not yet implemented/verified)

1. Run CI against the desktop CDP adapter and Kotlin dispatch changes; resolve all compile/test failures.
2. Add host integration tests with a disposable Chrome/Chromium profile and test page, covering click/fill/submit, wrong tab, cross-origin links/forms, sensitive fields, invalid DevTools WebSocket endpoint, missing host grants, and missing origin allow-list.
3. Validate the desktop host adapter on Windows, macOS, and Linux using disposable browser profiles; no real-user profile is allowed.
4. Improve phone-side HTML DOM semantics and test dynamic/unsupported pages honestly; the Android fetch/parse path remains a lightweight extractor, not a full browser engine or JavaScript runtime.
5. Add Android app discovery/launch tests, capability revocation, permission expiry, UI-shift abort/re-observation, and connector recovery.

## Current platform truth

- Android: launcher discovery and explicit launch/share intents exist. No generic Android `AccessibilityService` is declared; AI-driven screen tapping/typing/scrolling is intentionally not implemented because of current Play policy restrictions.
- Browser on Android: static public HTTPS page inspection exists with origin-scoped grants, bounded redirects, validated DNS answers, and an HTML size cap. JavaScript-rendered single-page applications are not fully supported by the phone-side lightweight HTML parser.
- Desktop: the Rust Personal Host has a dedicated Chrome/Chromium CDP adapter for approved click/fill/submit actions in a local dedicated profile, behind separate host and controller grants plus exact HTTPS origin allow-lists. Its CI and disposable-host tests are pending; do not treat it as verified until they pass.
- The 8-step card is a policy-flow simulation, not a live verifier. Physical-device and live external-app tests remain part of the user's final combined device-testing pass.

## Verification policy

A slice is complete only after targeted tests, the repository's Python/Rust/Android CI checks, and truthful documentation are updated. Device-only behavior must remain marked unverified until tested on a real device.
