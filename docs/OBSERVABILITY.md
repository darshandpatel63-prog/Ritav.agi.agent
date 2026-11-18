# Observability and Live Monitoring

## Global view

The user can inspect:
- all active agents;
- projects;
- groups;
- tasks;
- conversations;
- connectors;
- approvals;
- outputs;
- resource/thermal status.

## Agent activity

For each agent:
- current state;
- current task;
- current project;
- connected agents;
- active apps/sites;
- waiting reason;
- output destination.

## Conversation visibility

When agents communicate, the user can inspect:
- sender;
- recipient;
- task ID;
- message type;
- project;
- timestamp;
- delivery state.

## User-facing progress

Show real state, not hidden-work theater.

Internal Jai Shree Ganesh startup is never shown.

## Logs

Separate:
- user-facing activity;
- security audit;
- internal diagnostics.

Sensitive values are redacted.

## Large history

Do not render entire event history at once. Virtualize/paginate large logs.
