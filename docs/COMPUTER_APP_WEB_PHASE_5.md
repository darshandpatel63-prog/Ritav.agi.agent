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
- Redirect destinations must remain credential-free HTTPS and pass the shared SSRF/private-address/metadata guard.
- Redirect loops and chains beyond five hops are blocked.
- HTML responses are capped at 180,000 bytes, including chunked responses.
- Tests cover safe relative/cross-origin HTTPS redirects and rejection of downgrade, loopback/private, metadata, credential-bearing, script-scheme and malformed targets.

Commit: `3c96f1a` (followed by compile type corrections and regression tests).

## Remaining work (not yet implemented/verified)

1. Bind browser actions to an exact connected website origin and its granted capability set; ensure the assigned agent/project cannot exceed those grants.
2. Implement a user-consented Android accessibility adapter for screen observation and approved UI actions. The current Android app inventory and launch/share intents do **not** mean full screen control exists.
3. Implement/verify desktop native UI automation through the paired host with fresh observation before actions and after UI changes.
4. Improve browser DOM semantics and test dynamic/unsupported pages honestly; current HTML extraction is a lightweight parser, not a full browser engine or JavaScript runtime.
5. Add platform-specific tests for app discovery/launch, capability revocation, permission expiry, UI-shift abort/re-observation and connector recovery.

## Current platform truth

- Android: launcher discovery and explicit launch/share intents exist. No Android `AccessibilityService` is currently declared, so generic screen tapping/typing/scrolling is not yet implemented on-device.
- Browser: static HTTPS page inspection exists. JavaScript-rendered single-page applications are not fully supported by the lightweight HTML parser.
- Desktop: browser/terminal actions depend on the paired Personal Host and its owner-granted capabilities; a paired host alone does not imply permission.
- Physical-device and live external-app tests remain part of the user's final combined device-testing pass.

## Verification policy

A slice is complete only after targeted tests, the repository's Python/Rust/Android CI checks, and truthful documentation are updated. Device-only behavior must remain marked unverified until tested on a real device.
