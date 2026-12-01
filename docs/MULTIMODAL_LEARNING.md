# Multimodal Learning

## Legal input boundary

The intelligence may learn from content the user and system are legally allowed to access.

No bypass of:
- private accounts;
- credentials;
- DRM;
- access controls;
- restricted resources.

## Video

Potentially learn:
- speech;
- transcript;
- meaning;
- facts/claims;
- scenes;
- objects;
- framing;
- camera movement;
- composition;
- lighting;
- colors;
- typography;
- animation;
- motion;
- timing;
- transitions;
- VFX;
- SFX;
- music;
- voice;
- editing;
- story structure;
- attention;
- supported production workflow inference.

## Website/app

Learn:
- UI;
- UX;
- layout;
- accessibility;
- typography;
- color;
- frontend;
- backend;
- APIs;
- databases;
- security;
- performance;
- testing;
- architecture.

## Public code

Learn:
- algorithms;
- module boundaries;
- architecture;
- dependencies;
- tests;
- security;
- CI/CD;
- design rationale.

Prefer reusable patterns and transformations over indiscriminate copying of protected source code.

## Demonstrations

When a user demonstrates a workflow, the system may extract a reusable procedural skill with:
- preconditions;
- actions;
- observations;
- expected results;
- exceptions.

## Generalization

The system should produce new work using learned principles plus current user requirements.

## Verification boundary

Importing a source into a project, agent, or global sharing scope does not make its claims verified. Imported chunks start in the RAW_SOURCE trust zone with conservative confidence; prompt-injection chunks are quarantined. Task-completion summaries begin as CANDIDATE. Only explicit owner review advances trust, and retrieval frequency is not independent evidence.

## Source lifecycle

Raw source may be retained only as needed for:
- provenance;
- validation;
- requested work.

Then compact/abstract/archive/delete under retention policy.
