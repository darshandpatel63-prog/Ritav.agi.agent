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
- UI labels no longer claim a verified browser/accessibility connector. They state that inspection is limited to fetched HTML and JavaScript-rendered pages are not fully supported; desktop browser execution remains unavailable.

## Remaining work (not yet implemented/verified)

1. Implement a real desktop browser-control endpoint/adapter. The Rust Personal Host currently supports system-info, app launch, URL open and bounded command routes; it does not implement browser DOM click/fill/submit endpoints, so a paired host does not yet provide live browser automation.
2. Decide and implement a user-consented Android screen-observation/action adapter only where platform and app-store policy permit it. Current Android app inventory and launch/share intents do **not** mean full screen control exists.
3. Improve browser DOM semantics and test dynamic/unsupported pages honestly; current HTML extraction is a lightweight parser, not a full browser engine or JavaScript runtime.
4. Add platform-specific tests for app discovery/launch, capability revocation, permission expiry, live observation/action verification (once adapters exist), UI-shift abort/re-observation and connector recovery.

## Current platform truth

- Android: launcher discovery and explicit launch/share intents exist. No Android `AccessibilityService` is currently declared, so generic screen tapping/typing/scrolling is not yet implemented on-device.
- Browser: static public HTTPS page inspection exists with origin-scoped grants, bounded redirects and validated DNS answers. JavaScript-rendered single-page applications are not fully supported by the lightweight HTML parser.
- Desktop: the Rust Personal Host currently supports system info, opening apps/URLs and bounded command routes under owner grants. A browser-control endpoint for live DOM actions is not implemented; do not treat pairing or a requested browser action as successful automation.
- The 8-step card is a policy-flow simulation, not a live verifier. Physical-device and live external-app tests remain part of the user's final combined device-testing pass.

## Verification policy

A slice is complete only after targeted tests, the repository's Python/Rust/Android CI checks, and truthful documentation are updated. Device-only behavior must remain marked unverified until tested on a real device.
