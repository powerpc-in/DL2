# DL2 Data Migration Platform — Assessment Package

**Status:** Draft for architecture approval  
**Assessment date:** 2026-12-07  
**Prepared for:** DL2  
**Source baseline:** Salesforce Data Loader v67.0.0  
**Production source changes made:** None

---

## 1. Purpose

This package is the first deliverable required before implementation. It answers:

1. What exactly is the supplied Salesforce Data Loader release, and which source commit produced it?
2. How is the original application architected, and which capabilities can be reused safely?
3. Which database connectors are technically feasible, and what are their constraints?
4. How can the product be installed once per machine and run safely for many Windows users and sessions?
5. How will the classic Data Loader be protected from regression?
6. What project structure and milestone sequence should be approved?

No Salesforce source code has been modified. The only work products are assessment documents, evidence, and a clean build/test copy under `work/`.

---

## 2. Headline findings

| # | Finding | Consequence |
|---|---|---|
| F1 | The supplied `dataloader_v67.0.0.zip` was not present in the workspace. The official GitHub release asset was obtained instead. Its SHA-256 is `ca9e67558772d76e794e95c9c9db3ec5286faa31dcf83b6faf3312818da66587`, matching GitHub's published digest. | The assessment uses the authentic v67.0.0 release binary. The missing supplied copy should be reconciled before final acceptance. |
| F2 | Tag `v67.0.0` resolves to commit `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a`. The source POM and packaged `version.properties` both declare `67.0.0` and Java minimum 17. | The source baseline is unambiguous and reproducible. |
| F3 | The default runtime configuration directory is derived from the JAR location: `<jar-dir>/configs`. Status output defaults to `<config-dir>/../status`, and the log defaults to `${java.io.tmpdir}/sdl.log`. | A shared installation under `C:\Program Files` would require writes to a read-only directory and would allow cross-user configuration/log collisions. The launcher must redirect all writable state. |
| F4 | The official installer is a per-user, interactive installer. It defaults to `%USERPROFILE%\dataloader\v67.0.0`, creates user-profile shortcuts, and is not a machine-wide installer. | A dedicated DL2 per-machine installer is required. The Salesforce installer cannot be assumed to provide the requested deployment model. |
| F5 | Existing database access is a generic JDBC DAO driven by Spring XML (`database-conf.xml`). It is not tied to a particular database vendor. | SQL Server, Snowflake, MySQL, and PostgreSQL can be supported through the same JDBC foundation; a new connector layer is feasible without rewriting the DAO. |
| F6 | No JDBC vendor drivers are bundled in the v67.0.0 JAR. | Drivers must be installed and classpath-managed as a deployment concern, with licensing review. |
| F7 | The upstream unit suite is not green at v67.0.0 in this environment: 230 tests, 8 failures, 10 errors, 1 skipped as found; 6 failures and 7 errors after isolating user home and timezone. | "Pass the original regression suite" cannot be asserted today. The test harness needs a controlled baseline before milestone gates are enforceable. See doc 05. |
| F8 | The release notes list Windows 10 and Windows 11 x64 as supported; Windows Server is not listed. | Windows Server support is a product risk that must be validated and formally accepted, not assumed. |
| F9 | The existing DAO supports a fixed configured SQL statement, one connection per operation, fetch-size reads, and per-batch commits. It has no query cancel/timeout, checkpoint, resumable cursor, schema browser, or multi-dialect metadata layer. | Reuse the DAO for compatibility/simple jobs; add a streaming JDBC layer for migration, checkpoints, cancellation, and high-volume work. |
| F10 | A sidecar multi-module Maven build is feasible without modifying the upstream module. | The classic JAR and the DL2 modules can be built, tested, and released independently. |

---

## 3. Recommendation in one page

### 3.1 Product shape

Keep the classic application as an independent launch target:

- **DL2 Data Loader (Classic)** launches the original `com.salesforce.dataloader.process.DataLoaderRunner` and UI. No redesign.
- **DL2 Migration Studio** launches a new SWT/JFace workspace in `com.dl2.migration.*`.

Both use the same installed application files. The launcher supplies a per-user, per-session configuration directory through the supported `salesforce.config.dir` mechanism.

### 3.2 Source governance

- Maintain a DL2-controlled fork of `forcedotcom/dataloader`.
- Freeze a `vendor/v67.0.0` baseline branch/tag.
- Make `main` the integration branch.
- Keep upstream packages untouched by default.
- Any patch to an upstream class requires a written justification, an isolated commit, a regression test, and approval. The expected set is small (for example, visibility of a constructor only if reuse proves impossible otherwise).

### 3.3 Build shape

Build the new product as a **sidecar Maven reactor** that depends on the installed upstream artifact `com.force:dataloader:67.0.0`:

```text
dataloader/                  DL2 fork of upstream, minimal changes
platform/                    new Maven reactor
  dl2-common             session, paths, config, secrets, audit primitives
  dl2-jdbc               connector SPI, dialects, schema browser, query service
  dl2-salesforce         adapters over existing Salesforce clients
  dl2-migration          domain, mapping, DAG, executor, checkpoints, recovery
  dl2-studio             separate SWT/JFace Migration Studio entry point
  dl2-launcher           Windows session-aware launcher
  dl2-installer          WiX/MSI packaging and machine-wide setup
  dl2-integration-tests  cross-module and Windows acceptance tests
```

This avoids moving upstream packages and keeps the classic JAR independently testable.

### 3.4 Deployment shape

- Application: `C:\Program Files\DL2\DataLoader\` — read-only to users.
- Per-user configuration, credentials, logs, and durable state: `%LOCALAPPDATA%\DL2\DataLoader\`.
- Per-session runtime state: `%LOCALAPPDATA%\DL2\DataLoader\sessions\<session-id>-<pid>-<guid>\`.
- All-users Start Menu shortcut under `%ProgramData%\Microsoft\Windows\Start Menu\Programs\`.
- No runtime writes to the installation directory.

### 3.5 Migration engine

- Connector SPI with dialects for SQL Server, Snowflake, MySQL, and PostgreSQL.
- Streaming reads and writes with explicit query timeout/cancel.
- Reuse Salesforce authentication, metadata, and Bulk API clients where safe.
- New execution engine with DAG ordering, sequential task execution, checkpoints, retries, recovery, audit, and monitoring.
- Reuse the existing `DatabaseReader`/`DatabaseWriter` for compatibility and simple configured operations; do not force them to carry checkpointing and bulk-migration semantics they were not designed for.

---

## 4. Deliverable map

| Required first deliverable | Document |
|---|---|
| Architecture assessment | [01 — Source, version and architecture](01-source-version-and-architecture.md) |
| Existing functionality inventory | [02 — Existing functionality and limitations](02-existing-functionality-and-limitations.md) |
| Database connector feasibility report | [03 — Database connector feasibility](03-database-connector-feasibility.md) |
| Windows machine-wide installation design | [04 — Windows deployment and session isolation](04-windows-deployment-and-session-isolation.md) |
| Multi-session isolation design | [04 — Windows deployment and session isolation](04-windows-deployment-and-session-isolation.md) |
| Regression test strategy | [05 — Regression baseline and test strategy](05-regression-baseline-and-test-strategy.md) |
| Proposed project structure | [06 — Proposed architecture, structure and milestones](06-proposed-architecture-and-milestones.md) |
| Milestone implementation plan | [06 — Proposed architecture, structure and milestones](06-proposed-architecture-and-milestones.md) |
| Installation guide outline and prerequisites | [07 — Installation and operations guide outline](07-installation-and-operations-guide-outline.md) |

Evidence files:

- `artifacts/inventory/source-files.csv` — every file in the v67.0.0 source archive.
- `artifacts/inventory/java-classes.csv` — all Java classes, packages, line counts, test flag.
- `artifacts/inventory/config-keys.csv` — extracted configuration key constants.
- `artifacts/inventory/config-property-metadata.csv` — the 110 properties generated by the application's config metadata.
- `artifacts/evidence/SHA256SUMS-and-baseline.txt` — source/release checksums and baseline counts.
- `artifacts/logs/baseline-as-found.log` — first untouched test run.
- `artifacts/logs/baseline-controlled.log` — run with isolated user home and timezone.

---

## 5. Architecture decisions (approved direction)

These decisions are recorded in the dedicated register at [08 — Architecture decision register](08-architecture-decision-register.md).

| ID | Decision | Approved direction |
|---|---|---|
| D1 | Architecture | Sidecar Maven reactor with protected upstream baseline |
| D2 | Upstream modifications | None in Milestones 0–2; later exceptions require separate written approval |
| D3 | Java | Bundle private Temurin JRE 17; managed external JRE as fallback |
| D4 | Windows Server | Explicit validation gate for Windows Server and multi-user RDP |
| D5 | JDBC drivers | Approved permissively licensed drivers; legal review for MySQL redistribution; MariaDB Connector/J preferred candidate pending compatibility tests |
| D6 | Configuration | Per-user/per-session isolation plus controlled shared workspace |
| D7 | Regression | Harden and document the existing test baseline before enforcing gates |
| D8 | Checkpoint database | H2 for v1, behind a replaceable storage interface |

### D4 mandatory validation

The validation gate must test all three cases:

1. Multiple Windows accounts on one VM.
2. Multiple simultaneous RDP sessions.
3. Multiple sessions under the same Windows account where the Windows configuration permits it.

Windows Server production support must not be claimed until the gate passes. If it fails, the limitation must be documented and accepted by the product owner.

### D6 mandatory sharing and isolation

Private resources remain the default:

- user-owned migration projects,
- user-owned connection definitions,
- user-specific credentials,
- user-specific logs and execution history.

Controlled shared resources are supported through:

- authorized shared migration projects,
- authorized shared connection definitions,
- shared mappings and reusable templates,
- controlled execution visibility.

The initial shared workspace target is:

```text
C:\ProgramData\DL2\DataLoader\Shared\
```

Access is controlled with Windows security groups and NTFS ACLs. Credentials are never embedded in shared project files or shared connection definitions; each user's credentials remain separately protected. Sharing must not introduce a cloud server, database server, or network dependency merely to share data on one Windows machine. Project locking, versioning, edit-conflict handling, and audit behavior are specified in [09 — Mixed-sharing architecture](09-mixed-sharing-architecture.md).

---

## 6. What is explicitly not being proposed

- Rewriting the classic UI or its wizards.
- Replacing `DataLoaderRunner`, `Controller`, `AppConfig`, or existing operations.
- Sharing a writable `configs` directory between users.
- Installing into the user profile as the primary machine-wide deployment.
- Executing arbitrary user SQL with write privileges in the query editor.
- Claiming Windows Server compatibility from the Salesforce release notes; it must be tested.

---

## 7. Assessment limitations

1. The supplied ZIP was absent, so the official GitHub release asset and tag archive were used. Hashes match the release. This should be reconciled with the package DL2 intended to supply.
2. No live Salesforce org credentials were available. Integration/process tests that require an org were not executed as acceptance tests; they remain part of the test strategy.
3. No Windows Server or multi-user RDP host was available. The isolation design is based on source inspection and Windows session/security semantics and must be validated on the target VM.
4. The H2 read-only failure observed in the upstream database test fixture was not fully root-caused; it is recorded as a baseline blocker, not as a production defect.
5. Driver feasibility is a technical and licensing assessment, not legal advice. Commercial distribution of MySQL Connector/J requires counsel review.

### 7.1 Naming provenance

The assessment was originally authored under the working product name "PowerPC". It has been renamed to DL2 throughout newly authored material, including:

- product and repository names,
- Java package names (`com.dl2.*`),
- Maven module names (`dl2-*`),
- Windows installation and per-user paths,
- launcher environment properties (`dl2.*`).

The original Salesforce namespace `com.salesforce.dataloader`, upstream source files, vendor notices, class names, and dependencies are unchanged. The baseline logs in `artifacts/logs/` retain historical workspace paths from the assessment host; they are preserved verbatim as evidence and are not product naming.

---

## 8. Approval

The product owner authorized the repository setup and **Milestone 1 foundation** on 2026-12-08. This authorization covers:

- fork and branch structure,
- sidecar Maven reactor skeleton,
- passing smoke tests per new module,
- session-aware launcher prototype,
- per-user/per-session isolation,
- machine-wide MSI prototype,
- read-only installation ACLs,
- all-users Start Menu shortcuts,
- test-harness hardening,
- classic Windows smoke test,
- multi-session validation planning and available evidence,
- mixed-sharing architecture specification.

It does not authorize migration feature implementation. JDBC connectors, schema browser, SQL editor, migration mapping UI, migration execution, DAG engine, and production checkpoint/recovery features remain out of scope until a later approval.

See [06 — Proposed architecture, structure and milestones](06-proposed-architecture-and-milestones.md) for milestone exit criteria.
