# Workflow Governance

## Principle

Automation is deterministic and workflow-driven.

## Automatic CI

Repository events may automatically trigger:
- formatting/lint;
- type checks;
- unit tests;
- integration tests;
- schema checks;
- security scans;
- dependency checks;
- build validation;
- documentation consistency checks.

## Training

A controlled validated data revision can trigger the training workflow.

Stages:
- data validation;
- preprocessing;
- training;
- evaluation;
- safety/security;
- artifact integrity;
- metadata generation.

If acceleration is required, workflow may invoke an approved accelerator-capable runner/provider. The owner's phone is not required to train a large model.

## Release

Official production release is created only through the release workflow after gates pass.

Preferred controlled trigger is an approved version/tag event or equivalent protected release condition.

## No random/manual release

Manual file upload is not an official release.

Arbitrary production workflow execution should not be required for normal operation.

## Workflow security

Use:
- least-privilege permissions;
- protected environments;
- pinned/versioned actions where practical;
- protected secrets;
- concurrency controls;
- artifact digest;
- provenance;
- rollback information.

## Failure

A workflow success status is valid only when expected artifacts and test evidence exist.
