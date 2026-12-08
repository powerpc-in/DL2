# v67.0.0 Test Failure Triage

**Status:** Baseline reproduced; not green  
**Owner:** DL2 engineering (test harness) with architecture review for product-behavior items  
**Expiry:** All open items must be resolved or re-approved by the end of Milestone 2.

---

## 1. Summary

| Run | Tests | Failures | Errors | Skipped | Build |
|---|---:|---:|---:|---:|---|
| As found | 230 | 8 | 10 | 1 | Failure |
| Controlled (isolated home/timezone) | 230 | 6 | 7 | 1 | Failure |
| Hardened (isolated home/timezone + UTF-8) | 230 | 2 | 6 unique (12 reported) | 1 | Failure |

The controlled run improved the result by fixing three encryption-key errors caused by an unwritable `C:\Users\Lenovo\.dataloader` path. The hardened run forced UTF-8 and resolved all five CSV/BOM failures. It did not make the suite green.

No test result is claimed as passing unless it was executed. No test is silently excluded.

---

## 2. Failure groups

### B-01 — CSV BOM and encoding tests

| Field | Value |
|---|---|
| Class | `com.salesforce.dataloader.dao.csv.CsvTest` |
| Observed | 4 failures, 1 error in the controlled run; **0 failures/errors in the hardened run** |
| Tests affected | `testCSVWriteBasic`, `testCSVWriteBasicWithColonDelimiter`, `testCSVWriteBasicWithDashDelimiter`, `testCSVWriteBasicWithTabDelimiter`, `testCSVReadUTF8BOMBasic` |
| Cause | The JVM default charset on the assessment host was not UTF-8. CSV output/input expectations depend on the configured encoding and the BOM path. |
| Classification | Test-environment / harness assumption |
| Resolution | Force `-Dfile.encoding=UTF-8` in the test JVM. Re-ran the hardened suite: all five tests pass. |
| Owner | DL2 engineering |
| Replacement coverage | CSV read/write and BOM tests pass under the hardened harness. |
| Status | **Resolved by hardening** |

### B-02 — H2 database fixture read-only

| Field | Value |
|---|---|
| Class | `com.salesforce.dataloader.dao.database.DatabaseTest` |
| Observed | 6 unique tests, reported as 12 error entries because Surefire reruns failed tests |
| Tests affected | `testDatabaseInsertQuery`, `testDatabaseUpdateQuery`, `testDatabaseDateMappingDate`, `testDatabaseDateMappingCalendar`, `testDatabaseDateMappingString`, `testDatabaseDateMappingNull` |
| Cause | The H2 database at `./target/h2` opens read-only after the fixture creates it. A fresh database created by a standalone JDBC check in the same workspace is writable. The exact lifecycle/isolation interaction is not yet root-caused. |
| Classification | Test isolation / state |
| Resolution | Use a unique database path per test class, delete the database before the suite, and run each class in a clean JVM. Investigate H2 file-lock state and Spring `BasicDataSource` lifecycle. Do not modify production DAO behavior to make the test pass. |
| Owner | DL2 engineering |
| Replacement coverage | Database DAO read/write/date-mapping tests must pass against a fresh H2 database. |
| Status | Open — fixture hardening required |

### B-03 — Timezone conversion

| Field | Value |
|---|---|
| Class | `com.salesforce.dataloader.dyna.DateConverterTest` |
| Observed | 1 failure |
| Test affected | `testUserSpecifiedTimeZoneIsUsed` |
| Cause | A conversion for "Pacific Standard Time" yields `Asia/Manila` in the test, not `America/Los_Angeles`. This may be a product conversion defect or a test/environment interaction. |
| Classification | Potential product defect (not accepted as such without isolation on a clean runner) |
| Resolution | Reproduce with a fixed default timezone and a controlled locale; add a minimal test case; if product behavior is wrong, propose a separately approved upstream patch with regression coverage. |
| Owner | DL2 architecture review |
| Replacement coverage | A deterministic timezone conversion test must pass or the behavior must be documented as a known limitation. |
| Status | Open — root cause required |

### B-04 — Platform-specific `echo` executable

| Field | Value |
|---|---|
| Class | `com.salesforce.dataloader.util.AppUtilTest` |
| Observed | 1 failure |
| Test affected | `testExec` |
| Cause | The test executes `echo` as an external program. On Windows, `echo` is a shell builtin; there is no `echo.exe`. |
| Classification | Test defect / platform assumption |
| Resolution | Use a platform-neutral command in the test harness or execute through `cmd /c echo` on Windows. This should be fixed in the test harness, not by changing `AppUtil`. |
| Owner | DL2 engineering |
| Replacement coverage | `AppUtil.exec` must be covered by a platform-aware test. |
| Status | Open — harness fix required |

### B-05 — Encryption key path (resolved in controlled run)

| Field | Value |
|---|---|
| Class | `com.salesforce.dataloader.EncryptionUtil.EncryptionUtilTest` |
| Observed | 3 errors as found; 0 errors in the controlled/hardened runs |
| Cause | The assessment host's `%USERPROFILE%` root was not writable for `.dataloader`; an isolated `user.home` fixed it. |
| Classification | Environment |
| Resolution | Harness sets an isolated writable `user.home` and creates `.dataloader` before tests. |
| Owner | DL2 engineering |
| Replacement coverage | Encryption tests pass in the controlled/hardened harness. |
| Status | **Resolved by hardening** |

---

## 3. Harness hardening requirements

The baseline harness must:

1. Run from a clean copy, never from `upstream/`.
2. Set `user.home` to a writable, isolated directory.
3. Set `java.io.tmpdir`, `TMP`, and `TEMP` to a per-run directory.
4. Force UTF-8 (`-Dfile.encoding=UTF-8`) and verify it.
5. Use a fixed default timezone where tests require it.
6. Use a unique H2 database path per test class and clean it first.
7. Avoid network access for unit tests.
8. Separate integration tests that require a Salesforce org.
9. Capture the full Maven log and Surefire XML.
10. Compare the observed failures with `known-failures.json` and fail on *unexpected* failures.
11. Never use a blanket `-Dtest=...` override that bypasses the POM's integration-test exclusions.
12. Record the exact command, JDK, Maven, OS, and timestamp.

---

## 4. Waiver policy

A failing test may be temporarily accepted only if:

- it is listed in `known-failures.json`,
- the reason is environmental or the product behavior is under review,
- replacement coverage exists,
- an owner and expiry are recorded,
- the product owner or delegated architecture owner approves,
- it is re-run at every milestone.

A waiver is not a pass. The final release gate requires the original suite to be green or every remaining failure to have an approved, unexpired waiver.

---

## 5. Next actions

1. Add the reproducible harness script under `tools/verification/`.
2. Run it on a clean Windows workspace and compare to this triage.
3. Fix B-01 and B-04 in the harness.
4. Isolate B-02 with per-class H2 databases.
5. Investigate B-03 as a product-behavior question.
6. Re-freeze the baseline only after the rerun evidence is captured.
