# Ritav Ecosystem Integration

## Products

Ritav.ai and Ritav.Agi-agent.ai are separate products from one ecosystem.

They have separate application surfaces and release lifecycles but can share:
- identity protocol;
- capability protocol;
- local model registry;
- model/runtime discovery;
- agent workspace data protocol where explicitly supported.

## Full Agent surface

Ritav.Agi-agent.ai is the complete standalone Agent product.

When Agent capability is available to Ritav.ai, Ritav.ai may expose the full Agent UI/capabilities rather than a reduced substitute.

## Both apps installed

When both are installed:
1. detect ecosystem-compatible Agent/runtime;
2. detect shared model registry;
3. reuse verified installed models;
4. avoid duplicate downloads;
5. open/use Agent capability through the approved local ecosystem protocol.

## Only Ritav.ai installed

Ritav.ai shows Install AGI.

Install AGI lists:
- all released models;
- name;
- version;
- latest badge;
- size;
- platform;
- architecture;
- compatibility;
- installed state.

## Only Agent installed

Ritav.Agi-agent.ai works standalone.

## Later installation

If the second app is installed later:
- discover existing verified models;
- discover runtime;
- reuse local components;
- do not require duplicate multi-GB downloads.

## Permanent ecosystem relationship

The official products remain part of the same ecosystem even though users can operate Agent standalone.

The architecture must not depend on a fragile UI-only link.

## Boundary

A shared model/runtime does not imply shared project data or shared permissions.

Project isolation remains mandatory.
