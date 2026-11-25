# Personal Host Security — Phase 1

## Scope completed

This phase hardens the existing Rust desktop bridge and the Android request clients. It does not claim to implement the missing global relay, TLS termination, desktop screen/input automation, or a full OS sandbox.

## Runtime defaults

- The host binds to `127.0.0.1` unless `RITAV_BIND_ADDRESS` is explicitly configured.
- Any non-loopback bind is rejected unless `RITAV_ALLOW_INSECURE_LAN=true` is also set. A specific non-loopback IP must be a private LAN, Tailscale/CGNAT, link-local, or IPv6 ULA address; public unicast addresses are rejected. `0.0.0.0` remains an explicit wildcard-bind choice and must be firewalled.
- `RITAV_PORT` selects the listener port; the default remains `7742`.
- Pairing tokens are generated from the operating-system CSPRNG (32 random bytes). A supplied `RITAV_PAIRING_TOKEN` must be exactly 64 hexadecimal characters.
- The token is printed only in the local launch terminal. It is not placed in the dashboard HTML or browser JavaScript.
- The dashboard is read-only and does not issue control requests.

## Control-request authentication

Every POST control request must include:

- `X-Ritav-Token`: the paired 32-byte secret;
- `X-Ritav-Timestamp`: Unix time in milliseconds, within a two-minute acceptance window;
- `X-Ritav-Nonce`: a fresh UUID-like random nonce;
- `X-Ritav-Signature`: lowercase/uppercase hex HMAC-SHA256 over `POST|<path>|<timestamp>|<nonce>|<exact-body>`.

The host verifies the HMAC with constant-time MAC verification and rejects a repeated nonce. Android's `PersonalHostEngine` and `DeviceControlBridge` generate this signature. Health probes retain token authentication for compatibility with the lightweight iOS companion; when the Android signed health headers are present, the host also verifies them.

## Command and process execution

- App launch and browser opening use direct process arguments. No shell interpreter is invoked to compose those commands.
- Arbitrary shell execution is disabled.
- `run-command` accepts only a single command from a small, read-only diagnostic allowlist (`whoami`, `hostname`, `uname`; Windows also accepts `systeminfo`). No arguments, pipelines, scripts, command chaining, or shell expressions are accepted.

## HTTP and resource protections

- HTTP request lines and headers are bounded; request bodies are limited to 8 KiB.
- Duplicate headers and `Transfer-Encoding` are rejected; chunked transfer is not supported.
- Read/write timeouts are set and concurrent connections are capped at 32.
- Responses include anti-sniffing, frame, referrer, cache and CSP headers.
- Wildcard CORS is removed; the dashboard has no cross-origin control API.

## Network warning

The current desktop bridge is plain HTTP. Non-loopback access is an explicit operator choice. Prefer binding to the computer's specific Tailscale/VPN IP; if using `0.0.0.0`, restrict it to a trusted private network and firewall the port. **Never port-forward this service to the public internet.** A secure global relay/TLS transport remains a later phase.

## Verification in this phase

- The existing Python security gate now checks the Personal Host's core security invariants.
- Rust unit tests include token comparison, HMAC validation and nonce replay rejection.
- Rust and Android build execution must still be confirmed in a Rust/Android-capable CI environment; this editing environment does not have `cargo`, `rustc` or `gradle` installed.
