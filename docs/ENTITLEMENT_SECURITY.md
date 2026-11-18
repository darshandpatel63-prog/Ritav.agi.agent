# Entitlement and Premium Security

## Product entitlements

If future premium is separated, support:
- Ritav Premium;
- Agent Premium.

If a combined ecosystem entitlement is selected later, the authorization layer can represent it as a combined capability set.

## No cross-product privilege leakage

Example:
Agent Premium active + Ritav Premium inactive.

Agent Premium does not unlock Ritav-only premium operations.

Ritav Premium active + Agent Premium inactive.

Ritav Premium does not unlock Agent-only premium operations.

## Enforcement

Entitlements must be checked by a trusted authorization layer, not only by hiding UI buttons.

## Offline

When offline use requires entitlement verification, use signed, time/scoped or otherwise verifiable local authorization records as appropriate.

## Revocation

When online verification is available, revocation/update of entitlement should propagate.

Offline policy must have an explicit expiration/renewal strategy rather than an unbounded fake authorization.

## No privilege through agent routing

An agent cannot use another product's agent/channel to bypass entitlement checks.

## Audit

Record entitlement decisions needed for security and troubleshooting without exposing sensitive tokens.
