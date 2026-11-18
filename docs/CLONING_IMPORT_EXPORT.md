# Cloning, Copying, Import and Export

## Supported copy

- one agent;
- selected agents;
- selected graph;
- whole project;
- reusable template.

## Copy to same project

Copies selected agents and optionally internal selected-to-selected edges.

## Copy to new project

Flow:
1. select agents/graph;
2. Copy to New Project;
3. enter project name;
4. choose instructions;
5. choose memory;
6. choose internal edge preservation;
7. create new project.

The copied project gets new stable IDs.

## External connections

Do not become active automatically.

They may be copied as:
- omitted;
- disabled definitions;
- pending reauthorization.

## Whole project

Copies:
- agents;
- groups;
- internal graph;
- instructions;
- output definitions;
- selected reusable memory.

Never copies secrets/tokens as ordinary data.

## Import validation

Validate:
- schema;
- version;
- IDs;
- permissions;
- connector requirements;
- resource policies;
- project boundaries.

Imported data is untrusted until validated.

## Rollback

Create a snapshot before bulk destructive graph changes.
