# Data Retention and Deletion

## Data classes

- project data;
- task history;
- audit events;
- memory;
- procedural skills;
- model metadata;
- connector configuration;
- secrets;
- temporary source material.

## Default principle

Keep only what is needed for functionality, provenance, recovery and user-requested history.

## User delete

User may delete:
- message history where supported;
- project;
- memory item;
- agent;
- group;
- connector configuration.

## Secret deletion

Secrets are removed from secure storage when their connection is deleted or revoked, subject to recovery policy.

## Raw learning sources

Temporary source material can be compacted/abstracted/archived/deleted once validation/provenance needs are satisfied.

## Project deletion

Deletion must address active tasks, outputs, connectors, memory and bridges rather than only hiding the project in UI.

## Export

Exports exclude secrets by default.
