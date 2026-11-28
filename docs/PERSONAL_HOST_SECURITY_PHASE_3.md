# Personal Host Direct Access — Phase 3

## Scope

This phase closes the client-only permission gap for the existing Rust desktop host and makes its direct LAN/VPN behavior honest. It does not claim to ship a global rendezvous service, TURN relay, TLS endpoint, desktop screen/input automation, filesystem broker, or an always-on OS service installer.

## Host-owner capability policy

The desktop host independently enforces the environment variable `RITAV_ALLOWED_CAPABILITIES`.

Supported values (comma-separated):

- `system-info` — return basic OS/host/CPU metadata.
- `open-app` — launch an explicitly requested desktop application via direct process launch (no shell).
- `open-url` — open an HTTP(S) URL in the system browser.
- `run-command` — only the existing single-command read-only diagnostic allowlist. This does not enable an interactive shell, arguments, scripts, pipelines, or command chaining.

When the variable is absent, the default is **`system-info` only**. Unknown capability names are discarded. The host's list is returned by authenticated `GET /api/health`; Ritav intersects this list with the controller's local scopes. Both sides must allow an action. Host grants must be changed on the host computer and the host process restarted.

Example (PowerShell):

```powershell
$env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url"
$env:RITAV_BIND_ADDRESS = "127.0.0.1"
.\RitavAgiAgent.exe
```

Example (Linux/macOS):

```sh
RITAV_ALLOWED_CAPABILITIES=system-info,open-app,open-url \
RITAV_BIND_ADDRESS=127.0.0.1 ./ritav-agi-agent
```

For a private VPN address, the operator must explicitly set `RITAV_BIND_ADDRESS` to that private/mesh IP and `RITAV_ALLOW_INSECURE_LAN=true`. The listener is still plain HTTP; use a trusted VPN and never expose it through public port forwarding.

## Audit trail

Every authenticated control request that reaches a known action endpoint is recorded locally as JSON Lines. Records contain timestamp, controller identifier (when supplied), route, capability, outcome, and SHA-256 of the target text. Raw target text, pairing tokens, prompts, file contents and credentials are not written to the audit record.

Default location:

- Windows: `%LOCALAPPDATA%\Ritav\PersonalHost\audit.jsonl`
- macOS: `~/Library/Application Support/Ritav/PersonalHost/audit.jsonl`
- Linux: `$XDG_STATE_HOME/ritav/personal-host/audit.jsonl`, or `~/.local/state/ritav/personal-host/audit.jsonl`

Set `RITAV_DATA_DIR` or `RITAV_AUDIT_LOG_PATH` to choose a different user-owned location. The log rotates at approximately 2 MiB.

## Direct transports and relay status

- Auto failover is LAN direct → private VPN/mesh direct.
- E2EE relay remains an explicit transport choice only. The repository does not include a relay/rendezvous server or TURN service; a configured external relay must implement the expected `/api/relay/dispatch` protocol.
- The relay envelope is encrypted client-side, but that alone does not create a working relay path.
- A failed/offline direct connection is reported as waiting/offline, not as a successful remote execution.

## Verification

Rust unit tests cover host capability parsing, route-to-capability mapping, the telemetry-only default, HMAC verification, nonce replay rejection and safe-command restrictions. The Python security gate checks that host-side policy, audit logging and direct-only auto failover remain present. Android unit tests cover the intersection of controller and host grants and direct-only auto failover.

Actual physical-device/network testing is intentionally deferred to the user's combined end-of-project device test pass.
