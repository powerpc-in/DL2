# DL2 upstream fork boundary

This directory is the boundary for the DL2-controlled fork of Salesforce Data Loader.

## Current state

- The exact v67.0.0 source is preserved at `../upstream/dataloader-67.0.0/`.
- `vendor/v67.0.0` is the immutable baseline branch.
- No upstream source files have been modified in Milestones 0–1.
- The sidecar platform builds independently under `../platform/`.

## Why the source is not duplicated here

Duplicating 490 upstream files in both `upstream/` and `dataloader/` would make provenance and review harder. The pristine source lives in `upstream/`; any approved fork patch will be applied in a dedicated branch and recorded here with its rationale and commit.

## Fork rules

1. Never modify Salesforce's upstream repository.
2. Never rename `com.salesforce.dataloader` packages, vendor notices, or original source files.
3. No upstream modification in Milestones 0–2.
4. A later exception requires a written proposal, approval, minimal diff, regression test, and classic smoke evidence.
5. DL2 code stays in `com.dl2.*` and `dl2-*` modules.

See `../docs/01-source-version-and-architecture.md` and `../docs/08-architecture-decision-register.md`.
