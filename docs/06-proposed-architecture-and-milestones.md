# 06 — Proposed Architecture, Project Structure and Milestones

**Status:** Proposal for approval  
**Constraint:** No production source changes until this package is approved.

---

## 1. Architecture principles

1. **Protect the classic product.** No redesign, no behavior change, no configuration default change without backward compatibility.
2. **Sidecar, not rewrite.** New capability lives outside `com.salesforce.dataloader`.
3. **Reuse at stable seams.** Salesforce clients, mapping primitives, DAO interfaces, SWT/JFace, and the existing JDBC philosophy.
4. **One session, one writable runtime root.** Configuration, status, logs, temp, and checkpoints never collide.
5. **Boring, inspectable Java.** Java 17, Maven, SWT/JFace, JDBC, no hidden runtime magic.
6. **Testability first.** Domain logic has no UI, no live Salesforce dependency, and no global singleton dependency.
7. **Deterministic migrations.** Explicit ordering, idempotency, checkpoints, retries, and audit.
8. **Least privilege.** Read-only query paths, parameterized SQL, no arbitrary code in transformations, secrets outside project files.

---

## 2. Repository and module structure

### 2.1 Repository layout

```text
DL2/
  dataloader/                       # DL2-controlled fork of forcedotcom/dataloader
    src/...
    pom.xml                         # upstream-compatible build
  platform/                         # new sidecar Maven reactor
    pom.xml
    dl2-common/
    dl2-jdbc/
    dl2-salesforce/
    dl2-migration/
    dl2-session/
    dl2-studio/
    dl2-launcher/
    dl2-installer/
    dl2-integration-tests/
  distribution/
    windows/
      installer-sources/
      driver-manifest.json
      licenses/
    docs/
  baseline/
    v67.0.0/
  tools/
    build/
    verification/
```

### 2.2 Why sidecar modules

The upstream project is a single Maven module. Moving its packages into a new multi-module layout would be a large, risky refactor. Instead:

- Build and install the upstream fork as `com.force:dataloader:67.0.0`.
- The `platform` reactor depends on that artifact and its declared dependencies.
- New modules are thin JARs on the same classpath.
- The classic JAR remains independently runnable.
- New modules are independently testable.
- The release can be reproduced as: build fork → install artifact → build platform → assemble distribution.

### 2.3 Module responsibilities

| Module | Responsibilities | Must not |
|---|---|---|
| `dl2-common` | Session paths, Windows identity, locking, atomic file writes, redaction, JSON, clock, error model, audit primitives | Contain Salesforce or UI code |
| `dl2-session` | Per-user profile creation, ACL checks, session lifecycle, config seeding/merge, cleanup | Change classic config defaults |
| `dl2-jdbc` | Connector SPI, dialects, pools, schema browser service, query guard, streaming reader, batch writer, type mapping | Depend on SWT |
| `dl2-salesforce` | Salesforce session bootstrap, gateway over existing clients, metadata, Bulk job adapter, API-limit reporting | Reuse classic action/wizard code |
| `dl2-migration` | Project model, mapping, transformations, DAG, execution engine, checkpoints, retries, recovery, audit events | Depend on SWT or `LoaderWindow` |
| `dl2-studio` | SWT/JFace workspace, dialogs, views, progress, editor, browser, monitor | Modify classic UI classes |
| `dl2-launcher` | Signed Windows launcher, environment isolation, process lifecycle, config merge trigger | Write to install root |
| `dl2-installer` | WiX/MSI, ACLs, all-users shortcuts, JRE/driver packaging, upgrade/uninstall | Install per-user as the primary mode |
| `dl2-integration-tests` | Cross-module, Testcontainers, Salesforce sandbox, Windows acceptance | Be required for normal unit compilation |

### 2.4 Dependency direction

```text
dl2-common
   ▲        ▲          ▲
   │        │          │
session   jdbc     salesforce
   ▲        ▲          ▲
   └────────┴────┬─────┘
                 │
           dl2-migration
                 ▲
                 │
           dl2-studio
                 ▲
                 │
           dl2-launcher
```

`dl2-migration` defines ports (interfaces) for connections, Salesforce, clock, audit, and state. UI and infrastructure implement or call those ports.

---

## 3. Runtime components

```text
┌────────────────────────────────────────────────────────────────────┐
│ DL2 Launcher                                                   │
│  identity → session dirs → lock → config seed → JVM → merge/cleanup │
└───────────────┬───────────────────────────────┬────────────────────┘
                │ classic                       │ studio
┌───────────────▼──────────────┐   ┌────────────▼────────────────────┐
│ Classic Data Loader          │   │ Migration Studio (SWT/JFace)    │
│  original DataLoaderRunner   │   │  Connections / Browser / SQL    │
│  original Controller/UI      │   │  Projects / Mapping / Runs      │
└───────────────┬──────────────┘   └────────────┬────────────────────┘
                │                               │
                │                    ┌──────────▼────────────────────┐
                │                    │ Migration Application Service │
                │                    │  Project/Plan/Execute/Resume  │
                │                    └──────┬───────────────┬────────┘
                │                           │               │
                │                  ┌────────▼──────┐  ┌─────▼─────────┐
                │                  │ JDBC Layer    │  │ Salesforce    │
                │                  │ dialects/pool │  │ Gateway       │
                │                  │ schema/query  │  │ Bulk/Partner  │
                │                  └───────┬───────┘  └─────┬─────────┘
                │                          │                │
                │                  ┌───────▼───────┐  ┌─────▼─────────┐
                └─────────────────▶│ RDBMS         │  │ Salesforce    │
                                   │ SQL Server    │  │ org/sandbox   │
                                   │ Snowflake     │  └───────────────┘
                                   │ MySQL         │
                                   │ PostgreSQL    │
                                   └───────────────┘
```

State:

```text
Migration Studio
  └── Project (user file)
        └── Tasks + dependencies + mappings
              └── Run (immutable plan snapshot)
                    ├── Run state / checkpoint (per-run H2)
                    ├── Audit log (append-only JSONL, redacted)
                    └── Execution events / metrics
```

---

## 4. Domain model

### 4.1 Project

```text
Project
  id, name, description, createdAt, updatedAt
  connections: [ConnectionProfileRef]
  tasks: [MigrationTask]
  dependencies: [Dependency]
  settings: batch sizes, retry policy, timezone policy
```

### 4.2 Connections

```text
ConnectionProfile
  id, name, dialectId
  host, port, database, schema
  properties (allow-listed)
  secretRef
  sslMode, connectTimeout, queryTimeout
  pool settings
  readOnly (query editor)
```

Secrets are referenced, never embedded in the project file.

### 4.3 Task

```text
MigrationTask
  id, name, type (DB_TO_SF | SF_TO_DB)
  sourceConnectionId
  sourceQuery or sourceObject/SOQL
  sourceKeyColumns
  targetConnectionId or targetObject
  operation (insert | update | upsert | delete | hard_delete | extract)
  externalIdField
  mapping: [FieldMapping]
  batchSize
  retryPolicy
  dependencyIds
  onError (fail | skip | continue)
```

### 4.4 Field mapping

```text
FieldMapping
  sourceColumn
  targetField
  transforms: [TransformSpec]
  defaultValue
  nullPolicy (preserve | empty | skip)
  truncatePolicy (fail | warn | truncate)
  required
```

### 4.5 Run and task state

```text
RunState:
  PENDING → READY → RUNNING → SUCCEEDED
                    ├→ RETRY_WAIT → RUNNING
                    ├→ FAILED
                    ├→ CANCELLED
                    └→ INTERRUPTED → (resume) RUNNING
  dependent task not started → BLOCKED
  skipped by policy → SKIPPED
```

Invariants:

- A task cannot start until all dependencies are `SUCCEEDED` (or explicitly allowed by policy).
- v1 enforces `maxParallelism = 1`; sequential execution is a product requirement, not an implementation accident.
- A run is immutable after start; editing the project creates a new revision/run.
- A run has one owner session at a time, enforced by a lock.

---

## 5. Execution engine

### 5.1 Planning

1. Validate the project schema and connections.
2. Build the dependency DAG.
3. Reject cycles, unknown dependencies, duplicate task IDs, and missing keys.
4. Compute deterministic topological order (dependency order, then configured priority, then task name).
5. Validate that every task has a stable source key/order strategy.
6. Snapshot the plan into the run record.
7. Acquire the per-run lock.

### 5.2 Task execution

```text
for each task in topological order:
  if dependency failed and onError != continue: mark BLOCKED; continue
  open source cursor from checkpoint
  repeat:
    read next batch (bounded memory)
    apply field mappings and transforms
    validate target schema / required fields
    write batch to target (Bulk API or JDBC)
    wait for completion
    commit destination transaction (DB target)
    persist checkpoint (source high-water mark, batch index, counts)
    append audit event
    update metrics/progress
  close cursor
  mark SUCCEEDED
```

### 5.3 Source pagination

- Prefer keyset pagination over `OFFSET`.
- Required: stable, unique source key columns provided by the user or discovered from primary keys.
- The engine generates a predicate such as:

```sql
WHERE (key1, key2) > (?, ?)
ORDER BY key1, key2
```

- For a user-supplied arbitrary query, wrap it as a subquery when the dialect supports it, or require the query to project the key columns and sort stably.
- Reject tasks that cannot establish deterministic ordering. This prevents skipped/duplicated rows.
- Null keys are rejected for key columns.

### 5.4 Checkpoints

Per-run H2 database:

```text
profile/state/runs/<run-id>/checkpoint.mv.db
```

Schema (logical):

```text
run(id, project_revision, plan_hash, started_at, status, owner_session, last_heartbeat)
task_run(id, run_id, task_id, status, started_at, finished_at, last_error)
checkpoint(run_id, task_id, batch_index, source_key_json, source_offset,
           rows_read, rows_written, rows_failed, salesforce_job_id,
           destination_tx_id, updated_at)
batch(run_id, task_id, batch_index, status, started_at, finished_at,
      rows_read, rows_written, rows_failed, error_class, error_digest)
```

Rules:

- Checkpoint is written only after the destination commit (or Salesforce job success) is durable.
- H2 transactions protect the checkpoint write.
- A checkpoint write failure fails the task; do not continue with unrecorded progress.
- `plan_hash` prevents resuming a run against a changed project definition.
- `owner_session` plus a lock prevents two sessions resuming the same run.
- Retention/compaction is configurable; do not delete audit data automatically without policy.

### 5.5 Retry and error handling

| Error class | Retry? | Behavior |
|---|---|---|
| Authentication/authorization | No | Fail task; prompt re-auth. |
| Invalid query/schema/data conversion | No | Fail task; show row/field context. |
| Constraint violation | No by default | Fail row/batch; configurable row isolation. |
| Connection reset / timeout | Yes | Exponential backoff with jitter. |
| HTTP 429/5xx | Yes | Respect `Retry-After`; cap attempts. |
| Salesforce partial batch failure | Case-by-case | Success rows checkpointed; failed/unprocessed records downloaded and retried. |
| Bulk job lost/unknown | Yes | Reconcile by job ID; never blindly resubmit. |
| Checkpoint write failure | No automatic blind retry | Fail run; require operator action to avoid duplicate side effects. |

Defaults:

```text
maxAttempts = 5
initialDelay = 2s
multiplier = 2
maxDelay = 5m
jitter = ±20%
```

Attempts, delays, and the final error are recorded in audit and UI.

### 5.6 Recovery

On startup of a run:

1. Acquire the run lock.
2. If owner session is dead or heartbeat is stale, mark the run `INTERRUPTED`.
3. Reconcile Salesforce jobs referenced by checkpoints:
   - completed → record result;
   - failed → apply policy;
   - in progress → resume polling;
   - unknown → query by job ID; never create a duplicate job until reconciliation resolves.
4. For DB targets, verify the last committed checkpoint; replay from the last committed key.
5. Continue only if `plan_hash` matches.
6. Expose "Resume", "Restart task", "Restart run", and "Mark failed" actions with explicit confirmation.

### 5.7 Idempotency

- Prefer Salesforce **upsert** with an external ID for DB→Salesforce.
- For Salesforce→DB, require a destination primary/unique key and use upsert/merge or a staging table.
- Plain insert is supported but is **at-least-once** on replay unless the target enforces a unique key. The UI must state this.
- Delete operations are naturally idempotent for a given ID; record the IDs attempted.
- Checkpoint-before-side-effect is never allowed; only checkpoint-after-durable-success.

### 5.8 Audit

Append-only JSONL per run:

```json
{"seq":42,"prev":"<sha256>","ts":"...","runId":"...","session":"...",
 "task":"AccountUpsert","event":"BATCH_COMMITTED","batch":17,
 "rowsRead":500,"rowsWritten":500,"rowsFailed":0,"jobId":"750..."}
```

Rules:

- Include actor SID, session ID, task, batch, operation, counts, duration, job IDs, error class/code.
- Never include passwords, tokens, full row payloads, or PII by default.
- Hash-chain each record to the previous digest.
- Rotate and retain per policy.
- Provide a verification command that checks the chain.
- Support bundle exports are redacted.

---

## 6. Field mapping and transformations

### 6.1 Mapping pipeline

```text
source value
  → null policy
  → type coercion
  → ordered transform chain
  → default value (if null)
  → truncation/validation
  → target field
```

### 6.2 Transformation engine

- Declarative, restricted expression language.
- No `eval`, no JavaScript, no arbitrary Java reflection, no class loading from projects.
- Built-ins: trim, upper/lower, concat, substring, replace, regex replace, date parse/format, decimal scale, round, null coalesce, conditional, lookup from a configured value map, UUID validation.
- Deterministic: same input + config = same output.
- Timezone policy is explicit per mapping/task; never silently use the host default.
- Null semantics are explicit and tested.
- Each transform has an independent unit test.
- Existing `dyna` converters are reused where their semantics match; the new engine owns the orchestration.

### 6.3 Mapping validation

- Source columns exist.
- Target fields exist and are writable.
- Required target fields are mapped or have defaults.
- External ID field is valid for upsert.
- Type compatibility is checked with a preview.
- Truncation policy is set for bounded fields.
- Lookup resolution has a defined key and failure policy.

---

## 7. Migration Studio UI

SWT/JFace, separate shell, no changes to classic `LoaderWindow`.

### 7.1 Views

1. **Connections** — list, add/edit, test, duplicate, delete; driver status; SSL; pool settings.
2. **Schema Browser** — tree of catalogs/schemas/views/tables/columns; refresh; search; preview.
3. **SQL Editor** — syntax-highlighted editor, execute/limit/cancel/explain, result grid, export.
4. **Projects** — project tree, task editor, dependency editor.
5. **Mapping** — source/target tables, drag/drop mapping, transform builder, validation, preview.
6. **Run Console** — DAG/task status, progress, throughput, errors, retries, job IDs, cancel.
7. **Audit** — searchable events, hash verification, export.
8. **Settings** — session info, logs, retention, advanced JDBC options.

### 7.2 UI behavior

- Long operations run off the UI thread and report through a progress service.
- Cancel is cooperative; JDBC statements and Bulk jobs are cancelled explicitly.
- Destructive actions require confirmation.
- No credentials in UI logs, exception dialogs, or clipboard by default.
- UI state is per-user, not in the shared install.
- The classic UI remains independently launchable and unchanged.

### 7.3 Desktop-only scope

No web UI is required. SWT/JFace reuses the existing desktop dependency and user experience.

---

## 8. Salesforce integration design

### 8.1 Session bootstrap

Use the existing `Controller`/`LoginClient`/`PartnerClient`/`BulkV2Client` stack where possible:

- Reuse configuration/credential loading.
- Reuse OAuth and login flows.
- Reuse metadata/describe.
- Reuse Bulk API 2.0 job primitives.
- Do not route migration through `LoaderWindow` or classic actions.

The adapter should expose a narrow interface:

```java
interface SalesforceGateway {
    SalesforceSession login(ConnectionContext ctx);
    FieldCatalog describe(String object);
    BulkJob submit(BulkRequest request);
    BulkJobStatus status(String jobId);
    BulkResult result(String jobId);
    void cancel(String jobId);
    ApiLimits limits();
}
```

### 8.2 API selection

| Task | Default | Fallback |
|---|---|---|
| DB→Salesforce insert/update/upsert | Bulk API 2.0 | Partner for tiny jobs or unsupported objects |
| DB→Salesforce delete | Bulk API 2.0 | Partner for small deletes |
| DB→Salesforce hard delete | Bulk API 1.0/2.0 where supported | Explicit warning |
| Salesforce→DB extract | Bulk API 2.0 query | Partner SOQL for small/complex queries |
| Metadata | Partner describe / existing metadata client | — |

### 8.3 Partial success

- Bulk jobs can succeed with failed records.
- The engine records counts, downloads failure/unprocessed results, and applies the task's error policy.
- Failed rows are quarantined with source keys and error codes.
- Re-running a failed batch must not duplicate successful rows; upsert/idempotent keys are required or the UI must warn.

---

## 9. Milestone plan

No milestone authorizes work beyond its stated exit criteria without a new approval.

### Milestone 0 — Source assessment and baseline

**Outputs**

- This assessment package.
- Verified source/release lineage.
- Inventory and architecture map.
- Baseline test evidence and failure triage.
- Proposed architecture and plan.

**Exit criteria**

- DL2 approves this package and decisions D1–D8.
- Supplied-package discrepancy resolved or explicitly waived.
- No production source changed.

### Milestone 1 — Extension architecture and machine-wide deployment prototype

**Outputs**

- DL2 fork, `vendor/v67.0.0` baseline, `main` branch.
- Sidecar Maven reactor skeleton with one passing smoke test per module.
- Session-aware launcher prototype that isolates config/status/temp/logs.
- Machine-wide MSI prototype with read-only app ACL and all-users shortcuts.
- Test-harness hardening and a reproducible baseline report.
- Classic smoke test on Windows.

**Exit criteria**

- Classic launches through the launcher; UI and operations unchanged.
- No writes to the install root in the no-write test.
- Two users and two same-user sessions produce separate directories and logs.
- Baseline is green or has approved, time-boxed waivers.
- Installer prototype installs/uninstalls on a clean VM.
- Windows Server validation plan executed or risk formally accepted.

### Milestone 2 — Database connectors and connection management

**Outputs**

- Connector SPI, four dialects, driver manifest, profile/secret model.
- DBCP2 pool management.
- Schema browser service and UI.
- Read-only SQL editor with timeout, row limit, cancel, and explain.
- Testcontainers suites for PostgreSQL, MySQL/MariaDB, SQL Server; Snowflake live profile.
- Driver licensing decision recorded.

**Exit criteria**

- Connection test and schema browse work for all four databases.
- Query guard rejects DML/DDL/multi-statement in read-only mode.
- Timeout and cancel tests pass.
- No credentials in logs.
- Connector contract tests pass in CI.

### Milestone 3 — Direct database-to-Salesforce migration

**Outputs**

- Project/task model and run snapshot.
- Field mapping UI and validation.
- Streaming DB reader with keyset pagination.
- Salesforce Bulk gateway.
- Basic checkpointing, retry, and resume for single-task runs.
- Audit events and run console.

**Exit criteria**

- End-to-end DB→Salesforce insert/update/upsert on a test schema.
- Failure injection: process kill, connection drop, Bulk transient error; resume is correct and idempotent.
- Partial Bulk failures are quarantined and reported.
- No duplicate successful rows on replay when upsert is used.
- Classic regression gate passes.

### Milestone 4 — Salesforce-to-database export

**Outputs**

- Bulk query/Partner extract path.
- Streaming source result parser.
- JDBC batch writer with upsert/merge per dialect.
- Checkpointed export with resume.
- Mapping and transform support for export direction.

**Exit criteria**

- End-to-end Salesforce→PostgreSQL/MySQL/SQL Server/Snowflake (at least one live DB per dialect family).
- Large extract does not materialize the full result set in memory.
- Crash/replay does not duplicate destination rows when the target key is configured.
- Audit shows job IDs and batch boundaries.

### Milestone 5 — Dependency-aware sequential migration

**Outputs**

- Project DAG editor and validation.
- Deterministic topological ordering.
- Sequential executor with parent/child state semantics.
- Multi-task run recovery.
- Run plans and revision snapshots.

**Exit criteria**

- Cycle/unknown dependency rejection.
- Child never starts before parent success.
- Parent failure blocks children per policy.
- Kill/restart resumes the correct task and checkpoint.
- Deterministic order proven by repeated tests.

### Milestone 6 — Advanced migration functionality

**Outputs**

- Transformation library and preview.
- Advanced retry classification/backoff and Bulk job reconciliation.
- Monitoring dashboard, throughput, API limits, support bundle.
- Tamper-evident audit and retention.
- Concurrency/locking hardening.
- Performance and soak tests.

**Exit criteria**

- Fault-injection matrix passes.
- 1M+ row benchmark within agreed memory/latency targets.
- Audit hash chain verifies and contains no secrets.
- Operator can diagnose and recover without engineering intervention.
- Security review complete.

### Milestone 7 — Installer, documentation and production validation

**Outputs**

- Production MSI/bootstrapper, signed binaries, SBOM, checksums.
- Administrator installation guide.
- End-user launch guide.
- Java prerequisites and driver installation guide.
- Windows Server multi-user setup guide.
- Salesforce authentication guide.
- Upgrade and rollback guide.
- Uninstallation guide.
- Troubleshooting guide.
- Release validation report.

**Exit criteria**

- Clean-VM install, upgrade, rollback, uninstall.
- Two-user/two-session acceptance matrix passes.
- No-write-to-install-root proof.
- Classic regression suite green.
- Security and license review complete.
- Documentation reviewed by an administrator and an end user.
- Production go/no-go signed.

---

## 10. Governance

### 10.1 Branch model

```text
vendor/v67.0.0        immutable upstream baseline
main          integration
feature/*     feature branches
release/*     release stabilization
```

- No direct commits to `vendor/v67.0.0`.
- No upstream changes are pushed to Salesforce's repository.
- DL2 changes are committed only in the DL2-controlled fork.
- Each milestone is delivered with tests and documentation.

### 10.2 Change control for upstream classes

A proposed change must include:

1. The exact limitation it solves.
2. Why a sidecar solution is unsafe or materially worse.
3. The smallest possible diff.
4. Before/after behavior and compatibility analysis.
5. New regression test.
6. Classic smoke evidence.
7. Approval from the architecture owner.

### 10.3 Definition of done

- Code reviewed.
- Unit and integration tests added.
- Original regression suite passes (or approved waiver).
- No secrets or user data in logs/artifacts.
- Documentation updated.
- Deployment impact assessed.
- Rollback path identified.

---

## 11. Expected upstream changes

The target is **zero** changes to upstream classes.

Known pressure points:

| Pressure | Preferred sidecar solution | Fallback if impossible |
|---|---|---|
| Programmatic `DatabaseWriter` injection | Generate a per-job `database-conf.xml` and use the public constructor | Make the injectable constructor public in an isolated patch |
| Bulk job primitives | Use public `BulkV2Connection` methods | Add a narrow adapter method in an isolated patch |
| Salesforce session bootstrap | Use `Controller.getInstance` + existing clients | Add a headless factory in an isolated patch |
| Config access | Inject a narrow adapter over `AppConfig` | Add read-only accessors if required |

None of these fallbacks is currently required. They are listed so that any future change is deliberate and reviewable.
