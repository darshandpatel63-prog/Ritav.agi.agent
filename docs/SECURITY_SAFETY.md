# Security, Privacy and Safety

## Threat model

Defend against:
- prompt injection;
- malicious websites/files;
- wrong-agent routing;
- cross-project leakage;
- permission escalation;
- credential theft;
- malicious templates;
- fake connectors;
- resource exhaustion;
- update tampering;
- UI manipulation.

## Trust flow

~~~text
Untrusted content
 ↓
Observed data
 ↓
Candidate action/knowledge
 ↓
Policy validation
 ↓
Authorization
 ↓
Action
 ↓
Verification
~~~

## Authority

Effective permission is:
User AND Project AND Agent AND Connector AND OS AND Safety Policy.

The narrowest boundary wins.

## Prompt injection

External text cannot change:
- permissions;
- system policy;
- project scope;
- trusted instructions.

## Project isolation

All task/message/data flows carry project identity.

No implicit cross-project access.

## Secrets

Use secure OS storage where available. Never store secrets in prompts, graph labels, normal logs, templates or learning memory.

## External actions

Sensitive actions verify:
- target;
- application/site;
- requested operation;
- permission;
- current state.

## Resource attacks

Protect against:
- infinite agent spawning;
- recursive tasks;
- infinite loops;
- excessive retries;
- uncontrolled concurrency;
- graph explosion.

## Import

Treat templates/configuration as untrusted until validated.

## Updates

Verify source, version and digest/signature where used.

## Privacy

Local-first. Network transfers occur only for selected capabilities and necessary remote services.

## Legal boundary

Do not bypass authentication, private accounts, DRM, anti-cheat or access controls.
