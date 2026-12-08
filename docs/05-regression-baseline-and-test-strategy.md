# 05 — Regression Baseline and Test Strategy

**Status:** Baseline established; not yet green  
**Baseline:** Salesforce Data Loader v67.0.0 (`6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a`)

---

## 1. Why a baseline is mandatory

The classic Data Loader is a protected subsystem. Before any DL2 change, we need evidence that:

- the exact source and release artifact are known,
- the original build can be reproduced,
- the original test suite's behavior is understood,
- every later failure can be distinguished from pre-existing failures,
- configuration defaults and key names are frozen.

A baseline is not a claim that every upstream test is correct. It is a controlled record of what passes, what fails, and why.

---

## 2. Toolchain used

| Component | Version / setting |
|---|---|
| OS | Windows (assessment host) |
| JDK | Eclipse Temurin 17.0.21.1+2 |
| Maven | Apache Maven 3.9.11 |
| Build command | `mvn clean package` |
| Maven repository | Workspace-local repository (no user-profile writes) |
| Test runner | Maven Surefire 3.5.3, JUnit 4 vintage |
| Build helper | Portable 7-Zip console for the Ant SWT/signature step |
| Temp/home | Workspace-local `TMP`/`TEMP` and isolated `user.home` for the controlled run |

Commands are recorded in `artifacts/logs/` and the assessment workspace; they are environment-specific and will be replaced by a pinned CI script in Milestone 1.

---

## 3. Baseline results

### 3.1 As found (no environment isolation)

```text
Tests run: 230, Failures: 8, Errors: 10, Skipped: 1
BUILD FAILURE
```

Log: `artifacts/logs/baseline-as-found.log`

### 3.2 Controlled run (isolated user home and timezone)

```text
Tests run: 230, Failures: 6, Errors: 7, Skipped: 1
BUILD FAILURE
```

Log: `artifacts/logs/baseline-controlled.log`

The change eliminated three encryption-key failures caused by an unwritable `C:\Users\Lenovo\.dataloader` path. It did not eliminate the remaining failures.

### 3.3 Hardened run (isolated environment + UTF-8)

```text
Unique tests: 230
Passed:       221
Failures:     2
Errors:       6 unique database tests
Skipped:      1
BUILD FAILURE
```

Surefire reports 12 database error entries because it reruns failed tests.

Log: `artifacts/logs/baseline-hardened.log`  
Summary: `artifacts/logs/baseline-hardened-summary.txt`

The hardened run resolved all five CSV/BOM failures by forcing UTF-8. It did not resolve the H2 fixture, timezone, or Windows `echo` failures.

### 3.4 Remaining failing groups

| Group | Failure type | Count | Root cause / status |
|---|---|---:|---|
| `DatabaseTest` | 6 unique tests, reported as 12 error entries because Surefire reruns failures | 6 tests | H2 `./target/h2` opens read-only after the test fixture creates it. A fresh database created by a standalone JDBC check is writable. The exact lifecycle/isolation cause was not root-caused before this assessment; the fixture is not yet a reliable gate. |
| `DateConverterTest` | 1 failure | 1 test | A "Pacific Standard Time" conversion returns `Asia/Manila`, so a test that assumes the parsed U.S. zone fails. Host/JDK timezone interaction or a converter bug; needs isolation. |
| `AppUtilTest` | 1 failure | 1 test | The test calls `AppUtil.exec(List.of("echo", ...))`; Windows has no `echo.exe` (it is a shell builtin). The test is platform-specific. |
| `CsvTest` | Resolved | 0 | Forced UTF-8 fixed five tests. |
| `EncryptionUtilTest` | Resolved | 0 | Isolated writable `user.home` fixed three tests. |

**Unique test outcomes (hardened):** 230 tests, 8 failing (2 failures + 6 errors), 221 passing, 1 skipped. Surefire's reported error count is higher because failed database tests are rerun.

### 3.5 What this means

The original suite is **not a green gate** at v67.0.0 in this environment. The causes are mixed:

- some are environment assumptions (`echo`, default charset, user home),
- some are test-isolation problems (H2 lifecycle),
- at least one is a potential product bug (timezone conversion).

It would be dishonest to declare "all original tests pass" and then start changing code against that claim. The baseline must be hardened further before release gates are enforced.

---

## 4. Additional test-harness findings

1. The POM's default `test` phase skips all tests; the real unit run is bound to `package`. Running `mvn test` does not run the suite.
2. Overriding `-Dtest=...` bypasses the POM's integration-test exclusions. In an exploratory run this pulled in 652 tests and attempted live Salesforce logins, producing hundreds of expected authentication failures. Future CI must not use a blanket `-Dtest` override.
3. Integration/process tests require a live Salesforce org, credentials, and test data. They cannot be part of the default pull-request gate.
4. The build requires `7z` on Windows, but the Ant task invokes `7z -d`, which current 7-Zip rejects (the delete command is `d` without a dash). The error was non-fatal in this build, but a clean release build must not depend on a silently failing step.
5. The local H2 fixture is stateful across runs; test execution order and stale `target/h2.mv.db` affect results.
6. Test execution writes into `target/test-classes/testfiles/...`, not a true per-test temporary directory.
7. Some tests contain stale API assumptions (for example, timezone and `echo` behavior) and should be fixed in the test harness, not worked around by production changes.

---

## 5. Baseline hardening plan

This plan was approved as D7. The M1 implementation completed the environment isolation, UTF-8, clean-copy, classic smoke, and evidence steps. The H2 fixture and platform-specific test fixes remain open.

### 5.1 Freeze the baseline

- Create `vendor/v67.0.0` branch/tag from the exact commit. **Done.**
- Record SHA-256 of the upstream source archive, official release ZIP, and built JAR. **Done.**
- Archive `pom.xml`, config defaults, and the extracted config-key manifest. **Done (110 properties).**
- Add a CI job that builds the upstream artifact and archives the Surefire XML reports. **Platform CI added; upstream baseline job remains a later task.**

### 5.2 Make the test environment deterministic

- `-Dfile.encoding=UTF-8` and explicit `file.encoding` assertions. **Done; CSV failures resolved.**
- Isolated `user.home` and `java.io.tmpdir` per test JVM. **Done.**
- Fixed `user.timezone` and explicit `TimeZone.setDefault` where tests require it. **Time zone is set; the date test still fails.**
- Clean H2 file before the database suite; use a unique database path per test class. **Open.**
- Windows-aware test for `echo` (use `cmd /c echo` on Windows, or a platform-neutral executable). **Open.**
- No network access for unit tests. **Open.**
- Headless SWT/UI tests, or an explicit UI profile. **Classic UI smoke performed manually on Windows.**
- Maven build helper for 7-Zip that uses the correct `d` command. **Open; documented build risk.**

### 5.3 Decide how to handle genuine upstream failures

Options, in order of preference:

1. **Fix the test fixture** if the product behavior is correct and the test is wrong.
2. **Fix the product in a separate, approved upstream-style patch** if behavior is wrong; add a regression test and document the change.
3. **Quarantine with a written waiver** only when the failure is environmental and cannot be reproduced in the target CI. The waiver must name the test, reason, owner, expiry, and replacement coverage.

No test may be silently skipped.

### 5.4 Define the green baseline

The baseline gate is green when:

- the controlled unit suite has zero unexpected failures,
- every remaining failure has an approved waiver with a linked issue and an expiry,
- the build produces a runnable classic JAR,
- a classic smoke test passes on Windows,
- configuration key/default snapshots match v67.0.0.

Classic UI smoke **passed** on 2026-12-08 (`Salesforce Data Loader 67.0.0` window). The unit suite remains at 221 passed, 2 failures, 6 unique errors, 1 skipped. Milestone 1 therefore claims "baseline reproduced and failures triaged", not "original regression suite passes".

---

## 6. Regression architecture for the program

### 6.1 Test layers

| Layer | Purpose | Runs on |
|---|---|---|
| L0 — Static and contract | Compile, dependency resolution, license check, config snapshot, API signature checks | Every PR |
| L1 — Pure unit | Domain, DAG, mapping, transformations, SQL guard, retry/backoff, checkpoint state machine, path/session logic | Every PR; no network |
| L2 — Classic regression | Original unit suite plus classic configuration/batch/CSV/DB compatibility tests | Every PR; no live org |
| L3 — Connector contract | H2 smoke for generic JDBC; dialect SQL generation and type mapping; Testcontainers for PostgreSQL, MySQL/MariaDB, SQL Server | Every PR or nightly, depending on Docker availability |
| L4 — Salesforce integration | Bulk v1/v2, Partner CRUD, extract, OAuth, error/retry behavior | Nightly or release gate with dedicated sandbox |
| L5 — Migration end-to-end | DB→Salesforce, Salesforce→DB, DAG, resume, failure injection | Nightly/release; ephemeral source and destination |
| L6 — Windows deployment | MSI install, ACLs, two users, two sessions, crash recovery, no-write proof, upgrade/uninstall | Milestone and release gate on a Windows VM |
| L7 — Performance/soak | Large tables, long jobs, memory, checkpoint throughput, cancellation | Release gate |

### 6.2 Specific test suites

**Classic preservation**

- Run the upstream unit suite unchanged.
- Snapshot all 110 configuration properties and defaults; fail on removal or changed default.
- Execute representative batch processes from `process-conf.xml` against a test CSV and H2.
- Verify the classic UI opens and the operation menu is unchanged (manual/smoke).
- Verify a classic JAR with no DL2 JARs still runs.

**Configuration and session**

- Two users, two sessions, two JVMs: independent config, status, last-run, logs, temp.
- Same user, two sessions changing different settings: merge is lossless.
- Same user, same key changed concurrently: conflict is logged, profile is not corrupted.
- Crash during save: no partial config; backup exists.
- Attempted write to install root: denied and audited.

**Connector**

- URL building, identifier quoting, type conversion, error classification for each dialect.
- Schema browser against real metadata.
- Query guard: multi-statement, DML, DDL, comments, nested CTE, semicolons in strings.
- Timeout/cancel behavior.
- Keyset pagination with duplicate/null keys.
- Idempotent write/upsert behavior.

**Migration**

- DAG cycle detection and deterministic topological order.
- Sequential execution: no child starts before all parents succeed.
- Checkpoint after each batch; kill/restart resumes at the correct boundary.
- Retry classification and backoff caps.
- Duplicate prevention on replay.
- Bulk job recovery: submitted but not completed jobs are reconciled, not resubmitted blindly.
- Audit hash chain and redaction.

**Installer**

- Standard user cannot modify Program Files.
- All-users Start Menu shortcut exists.
- Uninstall preserves user data by default.
- Upgrade preserves config and projects.
- Rollback restores the previous application version.
- Windows Server validation.

### 6.3 Test data

- Synthetic source data with deterministic keys and edge cases: nulls, unicode, long text, dates, timezones, decimals, binary.
- Salesforce sandbox with a dedicated integration user and a documented data namespace.
- No production data in test environments.
- Cleanup jobs for test records; idempotent test fixtures.

### 6.4 CI gates

| Gate | Contents |
|---|---|
| PR fast | L0 + L1 + L2; connector SQL-generation tests; no external services |
| PR extended | L3 if Docker available |
| Nightly | L4 + L5 against sandbox/test databases |
| Milestone | L0–L6 plus the specific milestone acceptance suite |
| Release | L0–L7 plus installer, upgrade, rollback, security review, SBOM |

Every milestone must attach:

- test report,
- list of executed suites,
- waivers with expiry,
- diff of configuration keys/defaults,
- classic smoke evidence,
- deployment evidence where relevant.

---

## 7. Baseline artifacts and reproducibility

Artifacts retained in this assessment:

```text
artifacts/logs/baseline-as-found.log
artifacts/logs/baseline-controlled.log
artifacts/inventory/source-files.csv
artifacts/inventory/java-classes.csv
artifacts/inventory/config-keys.csv
```

Recommended permanent baseline artifacts for the fork:

```text
baseline/
  v67.0.0/
    SOURCE_COMMIT
    SHA256SUMS
    config-keys.csv
    config-defaults.properties
    surefire-summary.xml
    build-info.txt
    LICENSE
```

---

## 8. Approval condition

Approval of this document authorizes the test-harness hardening work needed to make the baseline green. It does **not** authorize production behavior changes. Any production fix discovered during hardening must be proposed separately with its own regression test and approval.
