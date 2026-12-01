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
