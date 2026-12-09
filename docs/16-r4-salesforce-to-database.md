# 16 — R4: Salesforce-to-Database Extraction

**Status:** Live-tested against Developer Edition → MariaDB  
**Date:** 2026-12-09  
**Direction:** Salesforce extraction → existing Data Loader `DatabaseWriter` → MariaDB

---

## 1. Architecture

R4 adds a CLI and configuration generators only. The execution engine remains
Data Loader:

```text
DatabaseToSalesforceCommand / R3 OAuth
        ↓
ProcessRunner (process.operation=extract)
        ↓
Salesforce Partner/Bulk extraction
        ↓
SOQLMapper (existing mapping/conversion)
        ↓
DatabaseWriter (existing)
        ↓
DatabaseContext → PreparedStatement batch → commit/rollback
```

New DL2 classes:

| Class | Role |
|---|---|
| `SalesforceToDatabaseCommand` | CLI, target metadata validation, config generation, child DataLoaderRunner launch |
| `SalesforceToDatabaseProcessConfigGenerator` | Generates `process.operation=extract` and `dataAccess.type=databaseWrite` |
| `DatabaseWriteConfGenerator` | Generates `BasicDataSource` + `DatabaseConfig` + `SqlConfig` beans |
| `DatabaseTargetTable` | Reads target JDBC metadata for `SqlConfig` parameter types |
| `DataLoaderMapping` | Parses the existing `.sdl` `SalesforceField=DatabaseColumn` format |

No upstream Salesforce source was modified.

---

## 2. CLI

```powershell
$env:DL2_DB_PASSWORD='<db-password>'

java -cp "<classpath>" com.dl2.jdbc.cli.SalesforceToDatabaseCommand `
  --direction salesforce-to-db `
  --dialect mysql --host 127.0.0.1 --port 3307 --database dl2_demo `
  --db-user dl2 `
  --target-schema dl2_demo --target-table dl2_salesforce_extract `
  --mapping-file .\examples\r4\DL2_Migration_Test__c.sdl `
  --entity DL2_Migration_Test__c `
  --soql "SELECT Id, Name, External_ID__c, Test_Name__c, Test_Amount__c, Test_Active__c FROM DL2_Migration_Test__c ORDER BY External_ID__c" `
  --write-mode insert `
  --auth oauth `
  --sfdc-username pulkit@conamtechnologies.com `
  --sfdc-endpoint https://login.salesforce.com `
  --batch-size 200 `
  --work-dir .\work\r4-extract
```

Authentication:

- `--auth oauth` uses the existing Data Loader PKCE browser flow.
- `--auth password` uses the existing Data Loader AES/key-file flow.
- No Salesforce CLI token is read or injected.
- No OAuth token is written to generated configuration.

---

## 3. Generated upstream configuration

`process-conf.xml` contains:

```text
process.operation=extract
sfdc.entity=DL2_Migration_Test__c
sfdc.extractionSOQL=<SOQL>
sfdc.extractionRequestSize=<batch>
dataAccess.writeBatchSize=<batch>
dataAccess.type=databaseWrite
dataAccess.name=dl2Target
process.mappingFile=<.sdl>
process.enableExtractStatusOutput=true
process.statusOutputDirectory=<status dir>
```

`database-conf.xml` contains:

```xml
<bean id="dl2TargetDataSource" class="org.apache.commons.dbcp2.BasicDataSource">
  ...
</bean>
<bean id="dl2Target" class="com.salesforce.dataloader.dao.database.DatabaseConfig">
  <property name="sqlConfig" ref="dl2TargetSql"/>
  <property name="dataSource" ref="dl2TargetDataSource"/>
</bean>
<bean id="dl2TargetSql" class="com.salesforce.dataloader.dao.database.SqlConfig">
  <property name="sqlString" value="INSERT INTO schema.table (...) VALUES (@col@, ...)"/>
  <property name="sqlParams">...</property>
</bean>
```

The generated `database-conf.xml` contains the target DB password and is
deleted in a `finally` block after the child exits, on success or failure.

---

## 4. Write operations

| Mode | Generated SQL | Semantics |
|---|---|---|
| `insert` | `INSERT INTO ... VALUES (...)` | No upsert. Re-running with an existing primary key causes a duplicate-key error and batch rollback. |
| `update` | `UPDATE ... SET ... WHERE key = @key@` | Updates existing rows. Requires `--key-column`. |

There is deliberately no implicit upsert or merge logic. R4 uses the existing
writer with a generated `SqlConfig`; it does not add a new writer.

---

## 5. Transaction and rollback behavior

`DatabaseContext` sets `autoCommit=false`; `DatabaseWriter` commits each batch
and rolls back a failed batch via `endException`.

Observed:

- **Insert repeat:** 3 duplicate-key errors; failed batch rolled back; target
  stayed at 3 rows.
- **Batch size 1 failure:** row 1 committed, row 2 constraint failed and was
  rolled back, row 3 committed; final failure table had 2 rows and 1 error.

This is per-batch behavior, not whole-extraction all-or-nothing. Operators must
choose batch size with that behavior in mind.

---

## 6. Live results

### Initial extraction

3 rows, 3 successful extractions, 0 errors. Verified against Salesforce:

| ID | Name | External ID | Test Name | Amount | Active |
|---|---|---|---|---|---|
| a0VNS00000hXhkf2AC | DL2 R3 One | DL2-R3-001 | Alpha | 1250.50 | true |
| a0VNS00000hXhkg2AC | DL2 R3 Two R4 | DL2-R3-002 | Beta Updated | 888.88 | false |
| a0VNS00000hXhkh2AC | DL2 R3 Three | DL2-R3-003 | Gamma | 430.00 | true |

### Repeated insert

0 successes, 3 errors, `Duplicate entry ... for key 'PRIMARY'`; target remained
3 rows.

### Update propagation

Changed Salesforce `DL2-R3-002` name/amount and ran `--write-mode update`.
3 successes, target row updated in place, no duplicates.

### Failure test

Dedicated table with `CHECK (EXTERNAL_ID__C <> 'DL2-R3-002')`, batch size 1:

- 2 successes (`001`, `003`);
- 1 error (`002`);
- failed row rolled back; valid rows committed;
- failure table cleaned afterward.

---

## 7. Field conversion

| Salesforce field | Target MariaDB type | Result |
|---|---|---|
| `Id` | `VARCHAR(18)` | preserved |
| `Name` | `VARCHAR(80)` | preserved |
| `External_ID__c` | `VARCHAR(100)` | preserved |
| `Test_Name__c` | `VARCHAR(100)` | preserved |
| `Test_Amount__c` | `DECIMAL(16,2)` | preserved (`1250.50`, `888.88`, `430.00`) |
| `Test_Active__c` | `VARCHAR(5)` | `"true"` / `"false"` |

### Boolean limitation

The upstream `DatabaseWriter` passes Salesforce checkbox values as lowercase
text. A native MariaDB `BOOLEAN`/`TINYINT` target rejected `"true"`. The target
column is therefore text-compatible. This is an existing Data Loader writer
behavior, not a custom conversion. A future dialect-aware conversion could map
booleans, but R4 does not add one.

Date/time conversion and quoted/case-sensitive identifiers for PostgreSQL,
SQL Server, and Snowflake are not live-tested.

---

## 8. Database dialect assessment

| Dialect | Configuration generation | Live write test |
|---|---|---|
| MariaDB / MySQL | Implemented | **PASS** |
| PostgreSQL | Shared `BasicDataSource` + `SqlConfig` path | Not live-tested; local service password unavailable |
| SQL Server | Shared path | Not live-tested |
| Snowflake | Shared path | Not live-tested |

The generated writer configuration is dialect-neutral for simple INSERT/UPDATE
SQL. Boolean/date formatting, identifier quoting, and type conversion require
per-dialect validation before claiming support.

---

## 9. Output and security

- Success/error files use `process.statusOutputDirectory` and are timestamped.
- `process.enableExtractStatusOutput=true` is required for extraction status
  output.
- Sanitized live artifacts: `artifacts/verification/r4-live/`.
- `database-conf.xml` is transient and deleted after the child exits.
- No Salesforce password/token or authorization URL is committed.
- No CLI token is used.
- R3 source table remains unchanged.
- NYCT-UAT was not accessed.

---

## 10. Tests

| Suite | Result |
|---|---|
| JDBC module | 20 tests, 0 failures, 0 errors, 1 skipped |
| Full reactor | 35 tests, 0 failures, 0 errors, 1 skipped |
| MariaDB integration | PASS |
| PostgreSQL integration | Skipped; local service required a password and a local cluster could not bind a TCP port |
| Live OAuth | PASS |
| Live extract → MariaDB | PASS |
| Repeat insert | PASS — duplicate key, rollback, no duplicates |
| Update propagation | PASS |
| Failure/rollback | PASS |

Full-build evidence: `artifacts/verification/r4-full-build.log`.

---

## 11. Known limitations

- No upsert. Use insert then update, or a target-specific SQL/constraint design.
- Boolean values require a text-compatible target column.
- Date/time and case-sensitive identifier behavior unvalidated across dialects.
- OAuth remains interactive.
- Database password exists in transient `database-conf.xml`; protect the run
  directory and rely on deletion.
- No scheduling, CDC, UI, or new migration framework.
