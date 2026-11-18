# Implementation Contract

## Never

- delete a locked requirement without approval;
- silently change a project boundary;
- use prompt text as authority;
- blindly replay old GUI coordinates;
- expose secrets;
- silently inherit external permissions during cloning;
- duplicate multi-GB models unnecessarily;
- fabricate testing/progress;
- publish a production artifact outside the release workflow;
- expose Jai Shree Ganesh.

## Always

- preserve stable IDs;
- use typed ports/edges;
- validate effective permission;
- preserve durable checkpoints;
- re-observe GUI state;
- maintain provenance;
- isolate projects by default;
- validate imports;
- enforce resource budgets;
- update tests and traceability.

## New feature gate

Check:
1. blueprint;
2. schema;
3. permissions;
4. routing;
5. isolation;
6. offline behavior;
7. device limits;
8. thermal behavior;
9. recovery;
10. tests;
11. UX;
12. security;
13. workflow/release effect.

## Coding

Inspect before editing. Preserve unrelated behavior. Use targeted tests plus regression tests.

## Reporting

Report Planned / In Progress / Implemented / Tested / Verified / Blocked / Failed / Recovered honestly.
