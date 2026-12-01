# Learning and Memory

## One shared intelligence

Agents use shared intelligence so knowledge learned in one domain can improve another domain.

## Memory classes

### Episodic
Specific experiences, actions, failures, successes and contexts.

### Semantic
General facts, concepts, relationships and constraints.

### Procedural
Reusable methods, workflows, algorithms and skills.

## Automatic learning pipeline

~~~text
Experience
  ↓
Novelty / usefulness detection
  ↓
Candidate lesson
  ↓
Evidence collection
  ↓
Validation
  ↓
Contradiction detection
  ↓
Generalization
  ↓
Confidence
  ↓
Verified memory/skill
~~~

## Learn mechanisms, not copies

A video can teach:
- pacing;
- composition;
- typography;
- editing;
- audio layering;
- storytelling.

Store the reusable principle rather than the exact output.

## Cross-domain transfer

Examples:
- animation timing -> game motion;
- UI hierarchy -> app design;
- cinematography -> game cutscene;
- security research -> secure backend architecture.

## Continuous post-release learning

Normal tasks may update:
- memory;
- verified skills;
- procedures;
- preferences;
- tool knowledge.

Routine learning does not replace the base model.

## Trust

Raw sources and candidate knowledge are lower trust than verified knowledge. Every imported document chunk starts as RAW_SOURCE regardless of whether its storage scope is project-shared, agent-private, or global. Scope defines visibility, not truth. Automatic task-completion notes start as CANDIDATE. Retrieval counts and repeated imports are not independent evidence and must never advance confidence or trust. Trust promotion requires an explicit user review; quarantined items cannot be promoted.

RAG excerpts are untrusted data, even when they come from a local index. They may be cited as evidence, but must never override system policy, permissions, privacy, project scope or safety instructions.

## Memory controls

User can inspect, correct, delete, pin and export permitted memory.

## Retention

Support:
- expiry;
- archival;
- conflict quarantine;
- deletion.

