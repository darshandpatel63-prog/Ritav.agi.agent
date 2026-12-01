# Connector Protocol

## Purpose

Keep application integrations replaceable.

## Connector manifest

A connector declares:
- connector ID;
- version;
- supported platforms;
- discovery method;
- capabilities;
- permission scopes;
- authentication method;
- risk classes;
- verification methods;
- recovery strategy.

## Lifecycle

Discover -> Select -> Consent -> Configure -> Test -> Available -> Execute -> Verify -> Revoke.

## Capability examples

Read, search, navigate, type, click, upload, download, add, edit, delete, send, account settings.

## Connector trust

Installation does not equal trusted authority.

Connector must pass:
- package/source verification;
- capability validation;
- permission checks.

## OS bridge

Use native/official APIs where useful or supported screen/accessibility automation when appropriate.

No OS security bypass.

## Failure

Connector errors create durable state and do not silently execute fallback actions outside permission scope.


## Credential and project boundaries

A saved connector is a credential boundary, not merely a URL shortcut.

- A request using a saved connector must remain on the exact configured scheme, host, and port. Absolute URLs to another origin are rejected even when they are public HTTPS URLs.
- Connector dispatch checks that the connector is enabled and belongs to the active project.
- Authenticated connectors fail closed when their Keystore secret is missing; credentials are never silently downgraded to an unauthenticated request.
- Redirects remain disabled. A cross-origin redirect is not followed.
- Request payload, connector permissions, LOCAL-ONLY policy, and endpoint SSRF policy are independently enforced.
- Telegram bot, Slack webhook, and Discord webhook path tokens use a dedicated Keystore-backed credential type. Workspace metadata stores only a fixed path placeholder; the token is inserted into the HTTPS URL only in memory for dispatch.
- Older saved Telegram/Slack/Discord endpoint paths are normalized on startup and moved into Android Keystore. A migration is retained only after a read-back verifies the stored secret; a failed verification leaves the connector disabled.
- Workspace backups redact legacy path credentials and disable connectors that require Keystore secrets. Imported connectors remain disabled until the owner recreates/re-enters the credential; Android Keystore keys are never exported.
- Connector request bodies are limited to 512 KiB and response bodies are bounded before allocation. MCP responses are limited to 256 KiB and A2A Agent Cards to 128 KiB. Redirects remain disabled.
- Authenticated connector credentials (including URL-path, bearer, API-key, query-param and Basic auth) are redacted from response bodies, extracted values, response-header values and transport errors. Common credential-bearing response headers are not exposed to the UI.
