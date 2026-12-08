# 13 — RDBMS Connector Status

**Status:** Internal-use connector slice implemented; Snowflake/SQL Server live tests unavailable  
**Date:** 2026-12-08  
**Focus:** Snowflake, SQL Server, MySQL, with PostgreSQL preserved

---

## 1. Summary

The PostgreSQL R1 logic is now generalized into one JDBC path for all four
dialects:

- driver and JDBC URL selection,
- connection test,
- generated upstream `database-conf.xml`,
- result metadata/column discovery,
- bounded batch reads through the existing `DatabaseReader`,
- CSV writes through the existing `CSVFileWriter`,
- optional generated `process-conf.xml` for the existing Data Loader
  `databaseRead` batch path.

No upstream source was modified.

### Live-tested

- PostgreSQL 18.6
- MariaDB Server 11.4.5 (MySQL-compatible, using MariaDB Connector/J)

### Driver/URL-tested only

- Snowflake 4.4.1
- Microsoft SQL Server 13.6.3.jre11

No Snowflake account, SQL Server instance, or Salesforce org was available for
live execution. Those facts are not represented as passing tests.

---

## 2. Driver decisions

| Dialect | Driver | Version | License | Status |
|---|---|---|---|---|
| PostgreSQL | `org.postgresql:postgresql` | 42.7.15 | BSD-2-Clause | Live tested |
| MySQL-compatible | `org.mariadb.jdbc:mariadb-java-client` | 3.5.11 | LGPL-2.1 | Live tested against MariaDB 11.4.5 |
| SQL Server | `com.microsoft.sqlserver:mssql-jdbc` | 13.6.3.jre11 | MIT | Driver/URL tested; no server |
| Snowflake | `net.snowflake:snowflake-jdbc` | 4.4.1 | Apache-2.0 | Driver/URL tested; no account |

### Snowflake 4.x versus 5.x

`4.4.1` was the current stable release in Maven Central at implementation
time. No 5.x release was available there. The 4.x line is Java 17-compatible
and is the only Snowflake major line added to the runtime, avoiding conflicting
major driver versions.

### MySQL driver

MariaDB Connector/J is preferred over Oracle MySQL Connector/J because it is
LGPL-2.1 and avoids the GPLv2/FOSS-exception redistribution question. It was
validated against a real MariaDB 11.4.5 server using the MySQL-compatible SQL
and data types in this slice. Oracle Connector/J was not bundled.

---

## 3. Shared design

Only vendor-specific behavior is separated:

- driver class,
- JDBC URL and context,
- authentication properties.

Everything else is shared:

- `JdbcConnectionTester` — connection validation and SQLState/error codes.
- `DatabaseConfGenerator` — upstream Spring XML.
- `LegacyDatabaseReader` — metadata discovery, existing `DatabaseReader`,
  bounded `readNextBatch`.
- `DatabaseToCsvCommand` — shared CLI.
- `DataLoaderProcessConfigGenerator` — existing `ProcessRunner` batch config.

No result set is accumulated into an unbounded list. The CLI writes each
returned batch directly to `CSVFileWriter`.

### Credentials

- Passwords are read from an environment variable (`DL2_DB_PASSWORD` by
  default), not command-line arguments.
- `JdbcConnectionProfile.toString()` redacts the password.
- Generated `database-conf.xml` is deleted when the DAO reader closes.
- The optional process config contains only a password placeholder:
  `__DL2_SFDC_ENCRYPTED_PASSWORD__`.
- The operator is responsible for the ACL of any directory where a generated
  `database-conf.xml` persists for a batch run.

---

## 4. Capability matrix

| Capability | PostgreSQL | SQL Server | Snowflake | MySQL-compatible |
|---|---|---|---|---|
| JDBC connection test | Live | Code path | Code path | Live |
| SELECT execution | Live | Code path | Code path | Live |
| Result metadata | Live | Code path | Code path | Live |
| Bounded batch reads | Live | Code path | Code path | Live |
| CSV through existing writer | Live | Code path | Code path | Live |
| databaseRead process config | Generated | Generated | Generated | Generated |
| Live Salesforce execution | Not tested | Not tested | Not tested | Not tested |
| Database/schema/context | Native | Database | DB/schema/warehouse/role URL | Database |
| Authentication | User/password | SQL user/password | User/password env | User/password env |
| Windows native auth | n/a | Not implemented | n/a | n/a |

"Code path" means the shared implementation and driver class are present and
unit-tested, but no live server was available.

---

## 5. CLI examples

### PostgreSQL

```powershell
$env:DL2_DB_PASSWORD = "..."
java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToCsvCommand `
  --dialect postgresql --host db.local --database demo --user dl2 `
  --query "select id, name from accounts order by id" `
  --output accounts.csv
```

### Snowflake

```powershell
$env:DL2_DB_PASSWORD = "..."
java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToCsvCommand `
  --dialect snowflake --account acct-1 --database ANALYTICS --schema PUBLIC `
  --warehouse WH_XS --role ROLE_XS --user dl2 `
  --query "select id, name from accounts order by id" `
  --output snowflake.csv
```

### SQL Server

```powershell
$env:DL2_DB_PASSWORD = "..."
java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToCsvCommand `
  --dialect sqlserver --host sql.local --database demo --user dl2 `
  --query "select id, name from accounts order by id" `
  --output sqlserver.csv
```

SQL Server's generated URL defaults to `encrypt=true` and certificate
validation on. Use an explicit `--url` for a trusted internal certificate
configuration.

### MySQL-compatible

```powershell
$env:DL2_DB_PASSWORD = "..."
java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToCsvCommand `
  --dialect mysql --host mysql.local --database demo --user dl2 `
  --query "select id, name from accounts order by id" `
  --output mysql.csv
```

### Direct Data Loader batch handoff

Add:

```text
--process-config-dir .\dl2-process --entity Account --operation upsert
  --sfdc-username integration@example.com [--mapping-file account.sdl]
```

This writes:

- `database-conf.xml` using the upstream Data Loader schema,
- `process-conf.xml` with `dataAccess.type=databaseRead`.

The Salesforce password in `process-conf.xml` is a placeholder. Replace it with
an encrypted value produced by the Data Loader encryption utility. The direct
batch execution has not been run because no Salesforce org credentials are
available.

---

## 6. Verification

| Check | Result |
|---|---|
| PostgreSQL connection/query/CSV | PASS |
| MariaDB/MySQL connection/query/CSV | PASS |
| PostgreSQL + MySQL tests together | 11 tests, 0 failures |
| JDBC module final | 12 tests, 0 failures |
| Full sidecar reactor | 27 tests, 0 failures |
| Snowflake driver class | PASS |
| SQL Server driver class | PASS |
| Snowflake URL/context | PASS |
| SQL Server URL | PASS |
| Process config generation | PASS |
| Upstream source modified | No |
| CI Maven detection | Fixed; full reactor ran on GitHub Actions |

Evidence:

- `artifacts/verification/rdbms-connectors.txt`
- `artifacts/verification/connectors-full-build.log`
- `artifacts/verification/connectors-jdbc-tests.log`
- `artifacts/verification/accounts-from-mysql.csv`
- `artifacts/verification/ci-fix.txt`

---

## 7. Remaining work

1. Live Snowflake test with a real account (account, warehouse, role, database,
   schema, credentials).
2. Live SQL Server test (SQL auth, TLS/certificate behavior, collation).
3. Live database-to-Salesforce upsert using the generated process config and a
   sandbox.
4. Live Salesforce-to-database write test.
5. Optional connection-profile persistence and a small table browser.
6. Distribution/classpath packaging for the three new drivers.
