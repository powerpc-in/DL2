# 17 — R5 Multi-RDBMS Compatibility Validation

**Status:** Partial. MariaDB and PostgreSQL read/write foundations validated.
PostgreSQL Salesforce migration and SQL Server/Snowflake live validation remain
outstanding.  
**Date:** 2026-12-11  
**Branch:** `feature/r5-multi-rdbms-validation` (not merged)

---

## 1. Result matrix

| Database | DB → Salesforce | Salesforce → DB | Live status |
|---|---|---|---|
| MariaDB 11.4.5 | **PASS** (R3) | **PASS** (R4) | Fully live from R3/R4; R5 regression suite green |
| PostgreSQL 18.6 | **Pending interactive OAuth** | **Pending interactive OAuth** | JDBC read + writer live; Salesforce commands not completed |
| SQL Server | **Pending infrastructure** | **Pending infrastructure** | No server available |
| Snowflake | **Pending infrastructure/credentials** | **Pending infrastructure/credentials** | No account available |

R5 is **not complete** under its own definition because PostgreSQL has not
completed both Salesforce directions and SQL Server/Snowflake have no live
validation.

---

## 2. MariaDB regression

Existing reference implementation retained:

- Driver: MariaDB Connector/J 3.5.11
- Server: MariaDB 11.4.5
- Auth: database user/password
- R3: databaseRead → Salesforce upsert (3 records, idempotency, update, rejected
  row) previously live-validated.
- R4: Salesforce extract → DatabaseWriter (insert, duplicate-rollback, update,
  constraint failure) previously live-validated.

R5 full reactor with MariaDB and PostgreSQL running:

```text
JDBC module: 21 tests, 0 failures, 0 errors, 0 skipped
Full reactor: 36 tests, 0 failures, 0 errors, 0 skipped
```

No R3/R4 production code was changed in R5.

---

## 3. PostgreSQL

### Environment

- PostgreSQL 18.6, isolated local cluster on `127.0.0.1:5433`
- Existing `dl2` role, trust auth for the isolated local test cluster
- Database `dl2_demo`
- No change to the installed PostgreSQL service or its authentication

### Connectivity

PASS:

- JDBC driver `org.postgresql:postgresql:42.7.15`
- Connection, product/version, simple query
- Schema `public` and table metadata discovery

### Read path

`PostgresLegacyReaderTest` PASS through the existing `DatabaseReader`.
Source fixture `dl2_r5_source` contains:

| Type | Value |
|---|---|
| VARCHAR | text |
| NUMERIC(16,2) | 1234.56 / -45.67 |
| BOOLEAN | true / false |
| DATE | 2026-12-01 |
| TIMESTAMP | 2026-12-01 10:15:00 |

### Write path

`PostgresWriteIntegrationTest` PASS through the existing `DatabaseWriter` and
generated `DatabaseConfig`/`SqlConfig`:

- one row inserted;
- duplicate primary key rejected;
- transaction rolled back;
- row count remained 1;
- temporary table cleaned.

### Native BOOLEAN defect

Generated INSERT with a PostgreSQL native `BOOLEAN` target failed:

```text
ERROR: column "test_active" is of type boolean but expression is of type character varying
```

Cause: upstream `DatabaseWriter` passes the extracted checkbox value as
lowercase text (`"true"`/`"false"`), not a Java `Boolean`. PostgreSQL's typed
prepared parameter does not implicitly cast that varchar to boolean.

Disposition: **documented limitation and column-design workaround**, not a
custom conversion fix. The supported target design is `VARCHAR(5)` for
`Test_Active__c`, matching MariaDB. Changing upstream `DatabaseWriter` requires
approval and is not part of R5.

### PostgreSQL Salesforce directions

A real `DatabaseToSalesforceCommand` PG run was launched against
`dl2_r5_source` and waited on the native Data Loader OAuth browser callback.
The callback was not completed in this session, so **PG → Salesforce is NOT
counted as passing**. No Salesforce records were created for R5 PG.

The corresponding Salesforce → PG extraction was therefore not executed; the
writer path was independently live-tested with the existing `DatabaseWriter`.

---

## 4. SQL Server

No SQL Server service, LocalDB, `sqlcmd`, or running Docker daemon is available
on this machine.

Completed:

- `com.microsoft.sqlserver:mssql-jdbc:13.6.3.jre11` is on the runtime classpath.
- SQL Server URL generation (`jdbc:sqlserver://host:1433;databaseName=...`) is
  unit-tested.
- `DatabaseTargetTable` and `DatabaseWriteConfGenerator` use only standard JDBC
  metadata and `BasicDataSource`/`SqlConfig`, so no separate writer is required.

Not completed:

- Login/authentication.
- Encryption and certificate validation.
- Schema-qualified table behavior.
- DECIMAL/BIT/DATE/DATETIME2 conversion.
- Either migration direction live.

**SQL Server remains unvalidated.**

---

## 5. Snowflake

No Snowflake account or credentials are available to this session.

Completed:

- `net.snowflake:snowflake-jdbc:4.4.1` is on the runtime classpath.
- URL/context generation for account, database, schema, warehouse, and role is
  unit-tested.
- Shared JDBC metadata/writer classes are dialect-neutral for generated SQL.

Not completed:

- Live authentication/SSO.
- Metadata execution.
- NUMBER/BOOLEAN/DATE/TIMESTAMP_NTZ/TIMESTAMP_TZ conversion.
- Either migration direction live.

**Snowflake remains unvalidated.** No credentials were requested or printed.

---

## 6. Type and identifier assessment

| Concern | Finding |
|---|---|
| Text | Works MariaDB/PostgreSQL; VARCHAR sizes must fit source |
| Decimal | Works MariaDB/PostgreSQL with NUMERIC/DECIMAL |
| Integer | JDBC parameter types map via metadata; not separately live-tested |
| Boolean | Upstream writer sends text `"true"`/`"false"`; native boolean columns fail on PG and MariaDB. Use a text-compatible target column or a dialect-specific expression (not implemented). |
| Date/timestamp | PostgreSQL source read tested; writer date/timestamp not live-tested through Salesforce |
| Null | `DatabaseContext` uses `setNull` with SQL type; not exhaustively tested across dialects |
| Identifiers | Only simple `[A-Za-z_][A-Za-z0-9_$]*` identifiers accepted; no quoted/mixed-case identifier support |
| Batch/rollback | MariaDB and PostgreSQL confirmed per-batch commit; failed batch rolls back |
| Upsert | Not supported by either direction; R4 uses explicit insert/update |

---

## 7. Automated tests

| Suite | Count | Result |
|---|---|---|
| JDBC unit/config tests | 18 | PASS |
| MariaDB reader integration | 1 | PASS |
| PostgreSQL reader integration | 1 | PASS |
| PostgreSQL writer integration | 1 | PASS |
| **JDBC total** | **21** | **0 failures, 0 skips** |
| Full reactor | **36** | **0 failures, 0 skips** |

Both MariaDB and PostgreSQL were running for this run. SQL Server and Snowflake
have no integration tests because no infrastructure/credentials exist.

`PostgresWriteIntegrationTest` intentionally logs a duplicate-key error for the
rollback assertion; the test itself passes.

---

## 8. Security and cleanup

- No database passwords or Salesforce tokens committed.
- PostgreSQL test cluster is isolated on 5433 with trust auth only for local test
  use; installed service authentication was not weakened.
- Generated `database-conf.xml` files are sensitive and deleted after child
  runs.
- No OAuth tokens or auth URLs committed.
- No NYCT-UAT access.
- Repository remained public.

---

## 9. Remaining gaps / next milestone

1. Complete PG → Salesforce and Salesforce → PG with interactive OAuth.
2. Provision SQL Server and run both directions; validate TLS/certificates,
   schema-qualified names, DECIMAL/BIT/DATE/DATETIME2.
3. Provision Snowflake and run both directions; validate SSO, role/warehouse,
   NUMBER/BOOLEAN/DATE/TIMESTAMP_NTZ/TIMESTAMP_TZ.
4. Decide whether to request approval for an upstream writer boolean-conversion
   patch, or standardize on text-compatible target columns.
5. Add quoted/mixed-case identifier support only if required by real targets.
6. Keep R5 branch unmerged until the matrix above is satisfied.
