# Architecture

## 1. Product architecture

~~~text
                    ┌─────────────────────────────┐
                    │       User / Identity       │
                    └──────────────┬──────────────┘
                                   │
        ┌──────────────────────────┴──────────────────────────┐
        │                                                     │
   Ritav.ai                                      Ritav.Agi-agent.ai
        │                                                     │
        └────────────────── Shared Ecosystem Protocol ───────┘
                                   │
                 ┌─────────────────┴─────────────────┐
                 │ Shared Local Intelligence/Registry│
                 └─────────────────┬─────────────────┘
                                   │
        ┌──────────────────────────┴──────────────────────────┐
        │                                                     │
   Workspace State                                      Model Runtime
        │                                                     │
 Graph / Projects / Groups                         Reasoning / Memory
 Tasks / Permissions / Outputs                     Retrieval / Learning
        │                                                     │
        └──────────────────────────┬──────────────────────────┘
                                   │
                          Orchestration Layer
              Planner / Router / Scheduler / Recovery
                                   │
                         Capability Router
                                   │
       File / Shell / Browser / GUI / App / IDE / Game / Engine
                                   │
                         OS + Trust Boundary
                Permissions / Secrets / Sandbox / Audit
~~~

## 2. Core principle

An agent is a logical execution identity over shared intelligence. Creating 100 agents does not mean copying the model 100 times.

## 3. Workspace state

Authoritative state:
- projects;
- agents;
- groups;
- graph nodes/edges;
- tasks;
- permissions;
- connectors;
- outputs;
- model registry;
- schedules;
- checkpoints.

UI is a projection of state.

## 4. Orchestration

### Planner
Converts goals into executable plans.

### Agent Factory
Creates user/CEO-authorized agent structures.

### Router
Routes typed tasks/messages and rejects mismatches.

### Scheduler
Controls physical concurrency from logical agents.

### Dependency Engine
Tracks prerequisites and partial completion.

### Recovery
Restores checkpoints and re-observes external state.

## 5. Intelligence

Shared intelligence contains:
- model runtime;
- context/reasoning;
- retrieval;
- episodic memory;
- semantic knowledge;
- procedural skills;
- learning evaluator.

## 6. Capability layer

Connector adapters normalize access to:
- local files;
- shell/terminal;
- browser;
- websites;
- installed apps;
- IDEs;
- media tools;
- game engines;
- games;
- external APIs.

## 7. Trust boundary

~~~text
Agent plan
  ↓
Capability request
  ↓
Policy
  ↓
Effective permission
  ↓
OS/connector
  ↓
Action
  ↓
Observation
  ↓
Verification
  ↓
Audit
~~~

## 8. Ecosystem interoperability

Ritav.ai and Ritav.Agi-agent.ai remain separate products but can use the same intelligence/agent capabilities through a defined ecosystem protocol.

When both are installed, they should detect the same verified local model/runtime registry where the OS permits.

Ritav.ai can expose the full Agent UI/capabilities when Agent is installed/available; it should not maintain a second incompatible Agent implementation.

If only Ritav.ai is installed, its Install AGI surface can list all released models.

## 9. Offline

Graph, projects, agent configuration, local files, installed local models, memory, task queues, scheduling and resource monitoring work offline whenever the required platform capability is local.

## 10. Concurrency

100 logical agents can exist while 4 run heavy workloads simultaneously. The scheduler adapts to device state.

## 11. Persistence

Important state must survive:
- app restart;
- temporary process crash;
- device sleep;
- permission wait;
- background suspension where persistence is possible.

## 12. Extension protocol

Connector:
Discover -> Consent -> Configure -> Verify -> Available -> Operate -> Revoke.

New connectors should not require rewriting agent semantics.
