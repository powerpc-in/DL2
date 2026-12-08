# 08 — DL2 Architecture Decision Register

**Status:** Approved direction recorded for Milestone 1  
**Decision owner:** Product owner  
**Technical owner:** DL2 Solution Architect / Technical Architect  
**Date opened:** 2026-12-08  
**Supersedes:** The provisional recommendation table in earlier drafts of `00-assessment-overview.md`

---

## 1. Purpose

This register records the architecture decisions that govern DL2. It is the authoritative short-form decision record. Detailed rationale remains in the assessment documents referenced by each decision.

A decision is changed only by a new dated entry that explicitly supersedes the old one. Implementation must not silently diverge from an approved decision.

---

## 2. Decision summary

| ID | Decision | Approved direction | Status |
|---|---|---|---|
| D1 | Architecture | Sidecar Maven reactor with protected upstream baseline | Approved |
| D2 | Upstream modifications | None in Milestones 0–2; later exceptions require separate written approval | Approved |
| D3 | Java | Bundle private Temurin JRE 17; managed external JRE as fallback | Approved |
| D4 | Windows Server | Explicit validation gate for Windows Server and multi-user RDP | Approved |
| D5 | JDBC drivers | Approved permissively licensed drivers; legal review for MySQL redistribution; MariaDB Connector/J preferred candidate pending compatibility tests | Approved |
| D6 | Configuration | Per-user/per-session isolation plus controlled shared workspace | Approved |
| D7 | Regression | Harden and document the existing test baseline before enforcing gates | Approved |
| D8 | Checkpoint database | H2 for v1, behind a replaceable storage interface | Approved |

---

## 3. Decision details

### D1 — Sidecar Maven reactor with protected upstream baseline

**Decision.** DL2 is implemented as a sidecar Maven reactor that depends on the Salesforce Data Loader v67.0.0 artifact. The upstream source is preserved as an immutable vendor baseline.

**Consequences.**

- No package relocation or upstream-wide refactor.
- `dataloader/` remains a fork boundary; `upstream/` records the exact source snapshot.
- New modules use `dl2-*` names and `com.dl2.*` packages.
- The classic JAR remains independently runnable.
- A release is assembled from the upstream artifact plus DL2 modules, drivers, runtime, and installer resources.

**References:** `docs/01-source-version-and-architecture.md`, `docs/06-proposed-architecture-and-milestones.md`.

### D2 — No upstream modifications in Milestones 0–2

**Decision.** No class, resource, configuration default, or behavior in `com.salesforce.dataloader` is modified during Milestones 0, 1, or 2. Any later exception requires a separate written proposal, approval, minimal diff, regression test, and classic smoke evidence.

**Consequences.**

- The protected subsystem boundary in doc 01 is enforceable.
- Sidecar adapters must solve integration problems without editing upstream.
- The expected upstream change count is zero.
- If an exception is approved later, it is isolated in its own commit and release note.

**References:** `docs/01-source-version-and-architecture.md`, section 4.1.

### D3 — Private Temurin JRE 17 with managed external JRE fallback

**Decision.** Bundle a private Eclipse Temurin JRE 17 under the DL2 installation. A managed external JRE 17+ is supported as a fallback.

**Consequences.**

- Deterministic runtime for all users.
- Larger installer payload and a JRE update process.
- The launcher must choose the private runtime first and validate its version/architecture.
- The fallback must be explicit and diagnosable; silently using a wrong Java version is not acceptable.
- JRE licensing and notices must be included in `NOTICE` and the distribution.

**References:** `docs/04-windows-deployment-and-session-isolation.md`, `docs/07-installation-and-operations-guide-outline.md`.

### D4 — Windows Server and multi-user RDP validation gate

**Decision.** Windows Server is a validation target, not a support claim. Production support is not declared until the gate passes.

**Mandatory test cases:**

1. Multiple Windows accounts on one VM.
2. Multiple simultaneous RDP sessions.
3. Multiple sessions under the same Windows account where Windows configuration permits.

**Gate criteria:**

- classic and Studio launch under each tested account/session,
- per-user and per-session directories are isolated,
- no writes to the installation directory,
- no configuration/status/log/temp collisions,
- standard users can run; administrators are not required for normal use,
- SWT rendering works over RDP,
- upgrade/uninstall behavior is acceptable.

If the gate fails, the failure is documented with evidence and a product-owner risk decision. No unsupported claim is made in customer-facing material.

**References:** `docs/04-windows-deployment-and-session-isolation.md`, sections 8 and 10.

### D5 — Approved permissively licensed JDBC drivers

**Decision.** Ship only drivers approved for redistribution. Vendor drivers are installed in the read-only application tree, checksum-verified, and recorded in a driver manifest.

**Specific direction:**

- SQL Server: Microsoft JDBC driver (MIT), pinned stable version.
- Snowflake: Snowflake JDBC driver (Apache-2.0), pinned version, connector-specific dependencies.
- PostgreSQL: PostgreSQL JDBC driver (BSD-2-Clause).
- MySQL: legal review is required for Oracle MySQL Connector/J (GPLv2 with FOSS exception). MariaDB Connector/J (LGPL 2.1) is the preferred redistribution candidate, pending compatibility tests. A bring-your-own-driver model is the fallback.
- No driver is loaded from an untrusted user path.
- No credentials are embedded in generated driver or datasource files.

**Consequences.**

- Driver licensing is a release gate, not an afterthought.
- Driver CVEs and version updates have an owner and a process.
- Connector tests must cover the chosen MySQL driver candidate.

**References:** `docs/03-database-connector-feasibility.md`.

### D6 — Per-user/per-session isolation plus controlled sharing

**Decision.** Private resources are the default. Controlled sharing is supported through a local Windows shared workspace with security-group and NTFS ACL enforcement. No cloud or database server is introduced solely to share data on one Windows machine.

**Private resources:**

- user-owned migration projects,
- user-owned connection definitions,
- user-specific credentials,
- user-specific logs and execution history by default.

**Shared resources:**

- authorized shared migration projects,
- authorized shared connection definitions,
- shared mappings and reusable templates,
- controlled execution visibility.

**Shared workspace:**

```text
C:\ProgramData\DL2\DataLoader\Shared\
```

**Consequences.**

- Every execution still uses a per-user/per-session writable config, status, temp, and log area.
- Shared content is read-only to ordinary users; write access is granted to an authorized security group.
- Credentials are never stored in a shared project or shared connection definition. Shared connections store a credential *reference* that resolves to each user's protected secret.
- Project locking, versioning, edit conflicts, and audit behavior are specified in `docs/09-mixed-sharing-architecture.md`.
- If the security group or ACL cannot be enforced, sharing fails closed; it does not fall back to world-writable storage.

**References:** `docs/04-windows-deployment-and-session-isolation.md`, `docs/09-mixed-sharing-architecture.md`.

### D7 — Harden and document the test baseline before enforcing gates

**Decision.** The v67.0.0 baseline is reproduced and triaged before it is used as a release gate. Failures are fixed in the harness, fixed as separately approved product defects, or waived with an owner, reason, replacement coverage, and expiry.

**Consequences.**

- No false "all tests pass" claim.
- The baseline harness controls encoding, timezone, user home, temp, H2 state, and network access.
- Integration tests requiring a live Salesforce org are separated from the PR gate.
- Each milestone attaches test evidence and waivers.
- The classic regression suite remains a hard gate once green.

**References:** `docs/05-regression-baseline-and-test-strategy.md`.

### D8 — H2 for v1 checkpoints behind a replaceable interface

**Decision.** Use embedded H2 for v1 run checkpoints. The storage is accessed through a DL2 interface so it can be replaced without changing the execution engine.

**Consequences.**

- No external database is required for checkpointing.
- H2 data is per-run and protected by a run lock.
- Schema migrations are versioned.
- Audit remains append-only JSONL and is independent of H2.
- The interface must not leak H2-specific types into domain or UI code.
- Production checkpointing/recovery remains a later milestone; M1 only records the decision and scaffolding boundary.

**References:** `docs/06-proposed-architecture-and-milestones.md`, sections 5.4 and 5.8.

---

## 4. Change control

1. Any change to D1–D8 requires a written proposal in this register.
2. The proposal states the reason, impact, alternatives, migration, and test plan.
3. The product owner approves or rejects it.
4. The old decision is marked superseded; it is not deleted.
5. Implementation and documentation are updated together.

---

## 5. Open decisions for later milestones

These are not approved yet and must not be treated as settled:

- Exact production launcher implementation (native C++/C# vs signed stub).
- Installer technology and signing certificate.
- Snowflake authentication mode(s) for the first release.
- SQL Server integrated-auth support scope.
- Shared-workspace group naming and enterprise provisioning model.
- Retention periods for logs, audit, and checkpoints.
- Whether shared execution visibility is read-only or includes queue control.
