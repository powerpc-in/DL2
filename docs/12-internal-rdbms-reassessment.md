# 12 — Internal-Use RDBMS Reassessment

**Status:** Revised direction for internal use  
**Date:** 2026-12-08  
**Scope:** Small, reliable RDBMS extension of Salesforce Data Loader, not a commercial migration platform.

---

## 1. Direction change

DL2 is now an internal team tool. The priority is:

> Extend the existing Salesforce Data Loader so it can read from and write to RDBMS platforms while preserving all existing Data Loader behavior.

Commercial M1 work is deferred:

- enterprise MSI validation,
- code signing,
- complex multi-user administration,
- enterprise sharing/RBAC,
- sophisticated config synchronization,
- workflow orchestration,
- telemetry and polished UI.

Retained fundamentals:

- basic per-user isolation,
- sensible credential handling,
- no writes to the shared installation tree,
- reliable local execution,
- no upstream changes without approval.

---

## 2. What already exists upstream

The upstream v67.0.0 DAO is more capable than its UI suggests.

| Existing capability | Evidence | Practical meaning |
|---|---|---|
| Generic JDBC read | `DatabaseReader` + `database-conf.xml` | Any JDBC vendor can be read if a driver is on the classpath and the Spring XML is generated. |
| Generic JDBC write | `DatabaseWriter` + `database-conf.xml` | Inserts, updates, deletes, generated keys, batch commit. |
| Named SQL parameters | `@param@` support in `DatabaseContext` | Reusable parameterized SQL. |
| Batch size | `dataAccess.readBatchSize`, Salesforce batch settings | Configurable DAO reads and load batches. |
| Transaction control | `DatabaseContext`/writer | Auto-commit off; commit per write batch; rollback on batch failure. |
| Database-to-Salesforce | `dataAccess.type=databaseRead` in `ProcessRunner` | Existing batch process can use a database as the source. |
| Salesforce-to-database | `dataAccess.type=databaseWrite` in `ProcessRunner` | Existing batch process can write extracts into a database. |
| CSV operations | `csvRead`/`csvWrite` | Fully preserved. |
| Mapping/conversion | `LoadMapper`, `SOQLMapper`, `dyna` | Reusable field mapping and type conversion. |

### What does not exist

- A database connection UI.
- Connection profiles or a test-connection button.
- A SQL query editor.
- Schema/table discovery.
- Bundled vendor drivers.
- Dynamic query configuration without writing `database-conf.xml`.
- A friendly CLI for DB-as-source.

### UI reuse decision

The classic `DataSelectionPage` and `CSVChooserDialog` are CSV-file-centric. They do not expose JDBC selection. Reusing them would require upstream UI changes and a larger redesign.

For the first internal slice, use a **CLI**, not a new UI. The classic UI remains untouched and continues to work with CSV.

---

## 3. Capability matrix

| Capability | Existing support | Required change | Proposed milestone |
|---|---|---|---|
| SQL Server connectivity | Generic JDBC support; driver not installed; no SQL Server test database here | Add approved `mssql-jdbc` driver, connection test, generated config; validate against real SQL Server | R2 |
| PostgreSQL connectivity | Generic JDBC support | PostgreSQL driver + profile/CLI; generated upstream `database-conf.xml` | **R1 — completed** |
| Snowflake connectivity | Generic JDBC support; driver/licensing/auth not assessed for internal use | Add Snowflake JDBC, key-pair/password authentication, warehouse/role context, live test | R4 |
| MySQL connectivity | Generic JDBC support | Driver licensing decision; prefer MariaDB Connector/J; compatibility test | R4 |
| Database-to-Salesforce | Existing `databaseRead` batch process path | Generate `database-conf.xml`/process config; test with a Salesforce sandbox | R2 |
| Salesforce-to-database | Existing `databaseWrite` batch process path | Test with sandbox and target DB; confirm mapping and error handling | R3 |
| SQL query source | Existing `DatabaseReader` supports configured SQL, not ad-hoc input | Generate config from query + metadata; CLI | **R1 — completed** |
| Test connection | None | Small JDBC tester | **R1 — completed** |
| Connection profiles | None | Local JSON/properties profiles with env-based password references | R2 |
| Schema/table discovery | None | Optional lightweight metadata listing | R5 |
| Batch size/commit | Existing DAO/Salesforce settings | Expose CLI flags; stream/batch writer refinement | R1 partial / R2 |
| Clear errors | Existing logs, but technical | CLI wraps SQLState/error code and connection failures | **R1 — basic version completed** |
| Execution history | Classic logs/status only | Optional CSV/JSON run log; not an enterprise audit framework | R3 |

---

## 4. Drivers and licensing

| Database | Driver | License | Decision |
|---|---|---|---|
| PostgreSQL | `org.postgresql:postgresql:42.7.15` | BSD-2-Clause | Use; bundled in the DL2 JDBC module for local/internal use. |
| SQL Server | `com.microsoft.sqlserver:mssql-jdbc` | MIT | Add in R2; choose stable Java 17-compatible release; native integrated auth is optional. |
| Snowflake | `net.snowflake:snowflake-jdbc` | Apache-2.0 | Add in R4 with an explicit driver/profile directory and live tests. |
| MySQL | Oracle Connector/J | GPLv2 with FOSS exception | **Do not redistribute without legal approval.** Prefer MariaDB Connector/J (LGPL 2.1) pending compatibility. |

No new upstream dependency is required for PostgreSQL or SQL Server.

---

## 5. Minimum changes for SQL Server and PostgreSQL

### PostgreSQL (proven)

- Driver on the runtime classpath.
- Generate `database-conf.xml` from a JDBC URL, SQL, and result metadata.
- Reuse `DatabaseReader`.
- Write output through existing `CSVFileWriter`.
- No upstream source change.

### SQL Server

The same path applies:

- Add `mssql-jdbc` (MIT) to the runtime.
- Use `jdbc:sqlserver://...` and `com.microsoft.sqlserver.jdbc.SQLServerDriver`.
- Generate the same Spring XML.
- Validate with a real SQL Server instance, TLS, and the target collation.
- No upstream source change expected.
- Integrated Windows auth is optional and requires the native `mssql-jdbc_auth` DLL; do not include it in the first SQL Server slice.

### Snowflake

The generated-XML path also works, but Snowflake needs:

- driver dependency management,
- warehouse/role/schema context,
- key-pair or SSO handling,
- live-account tests,
- JSON/VARIANT conversion decisions.

It is deliberately separate from the first slice.

### MySQL

Technically the same path. The licensing decision gates distribution.

---

## 6. Upstream changes required

**None for the PostgreSQL first slice.**

Expected for SQL Server and Snowflake: **none**, provided DL2 continues to generate `database-conf.xml` and invokes the existing DAO/process path.

A minimal upstream change would only be considered if:

- the generated XML becomes unmaintainable, or
- the existing `DatabaseWriter` cannot express a required destination behavior, or
- the existing batch process cannot be driven without changing a private API.

Any such change requires explicit approval and a regression test.

---

## 7. Recommended sequence

1. **R1 — PostgreSQL SELECT source (completed).**  
   Test connection, generate config, read through `DatabaseReader`, write CSV through `CSVFileWriter`, prove actual rows.
2. **R2 — Direct database-to-Salesforce batch handoff.**  
   Generate `database-conf.xml` and a minimal `process-conf.xml` for `databaseRead`; test against a Salesforce sandbox. Add SQL Server driver and a real SQL Server connection test.
3. **R3 — Salesforce-to-database.**  
   Use existing `databaseWrite`; test with sandbox/export fixture; clear batch/commit errors.
4. **R4 — Snowflake and MySQL.**  
   Separate driver/licensing/auth work; do not block R2/R3.
5. **R5 — Small ergonomics.**  
   Connection profiles, table discovery, simple execution history. Only if the team needs them.
6. **R6 — Optional lightweight UI.**  
   Only after CLI and batch flows are proven. Not a prerequisite.

No workflow designer, CDC, distributed execution, or enterprise sharing.

---

## 8. First slice acceptance (R1)

| Criterion | Result |
|---|---|
| Actual PostgreSQL connection | **PASS** — PostgreSQL 18.6 |
| Execute SELECT | **PASS** — 3-row `accounts` query |
| Use existing `DatabaseReader` | **PASS** |
| Use existing `CSVFileWriter` | **PASS** |
| Configurable read batch size | **PASS** — test used batch size 2 |
| Clear connection errors | **PASS** — unit test + CLI failure path |
| No upstream source changes | **PASS** |
| Automated tests | **PASS** — 6 tests in the JDBC module, including real PostgreSQL |
| Direct Salesforce operation | **NOT PROVEN** — no Salesforce org credentials available; deferred to R2 |

Evidence:

```text
artifacts/verification/rdbms-first-slice.txt
work/accounts-from-pg.csv (ignored working artifact)
```

---

## 9. Decisions requiring approval

| ID | Decision | Status |
|---|---|---|
| R-D1 | PostgreSQL is the first RDBMS target; SQL Server is next. | Chosen because PostgreSQL is installed locally, the driver is BSD-licensed, and it needs no native auth. |
| R-D2 | Direct database-to-Salesforce testing requires a Salesforce sandbox account and credentials. | **Blocked** until provided. |
| R-D3 | MySQL redistribution/driver choice. | Deferred; no MySQL implementation until decided. |
| R-D4 | CLI-first, no database UI for now. | Recommended. |
| R-D5 | Connection-profile secret storage: environment variables first; DPAPI/credential manager later. | Recommended for R2. |

---

## 10. Explicitly deferred

- Enterprise MSI/code signing.
- Full multi-user/RDP validation.
- Shared workspace/RBAC.
- Visual migration designer.
- Transformation engine.
- CDC/bidirectional sync.
- Distributed/Kubernetes execution.
- Advanced checkpoint/recovery.
- Snowflake/MySQL implementation before R2/R3.

---

## 11. Implementation record

The R1 code is on `feature/r1-postgresql-source` at commit
`cabb10fa365bad2be1e8034de31fb093791ec8c3`.

Implemented:

- `com.dl2.jdbc.JdbcConnectionProfile`
- `com.dl2.jdbc.JdbcConnectionTester`
- `com.dl2.jdbc.legacy.DatabaseConfGenerator`
- `com.dl2.jdbc.legacy.LegacyDatabaseReader`
- `com.dl2.jdbc.cli.DatabaseToCsvCommand`
- PostgreSQL driver dependency
- Local upstream-artifact installation helper
- Unit and real-PostgreSQL tests

Actual results:

```text
JDBC module: 6 tests, 0 failures, 0 errors, 0 skipped
Full sidecar reactor: 21 tests, 0 failures, 0 errors, 0 skipped
PostgreSQL: 18.6, 3 rows retrieved, CSV written with 3 data rows
```

Evidence: `artifacts/verification/rdbms-first-slice.txt`.

Next slice:

1. Add SQL Server driver and test a real connection.
2. Generate a minimal batch `database-conf.xml`/`process-conf.xml` for
   database-to-Salesforce and test with a sandbox.
3. Add environment-based connection profiles if the CLI is used regularly.

