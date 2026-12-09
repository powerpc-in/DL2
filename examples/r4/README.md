# DL2 R4 — Salesforce to MariaDB

This example uses the existing Data Loader extraction engine and the existing
`DatabaseWriter`. It does not create a second extraction or JDBC-writing engine.

## 1. Target table

Run `target-mariadb.sql` as a user that can create tables in `dl2_demo`:

```sql
CREATE TABLE dl2_salesforce_extract (
  ID               VARCHAR(18)  NOT NULL PRIMARY KEY,
  NAME             VARCHAR(80),
  EXTERNAL_ID__C   VARCHAR(100),
  TEST_NAME__C     VARCHAR(100),
  TEST_AMOUNT__C   DECIMAL(16,2),
  TEST_ACTIVE__C   VARCHAR(5),
  EXTRACTED_AT     TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
```

`TEST_ACTIVE__C` is text because Data Loader emits checkbox values as
lowercase `"true"`/`"false"` and `DatabaseWriter` does not convert them to a
native database boolean. The `_fail` table has a check constraint rejecting
`DL2-R3-002` for the controlled failure test.

The database user needs `SELECT, INSERT, UPDATE, DELETE` on both tables.

## 2. Mapping

`DL2_Migration_Test__c.sdl` maps Salesforce field names to target columns.
The target names intentionally preserve the Salesforce field case; MariaDB
resolves unquoted column identifiers case-insensitively.

## 3. Command

```powershell
$env:DL2_DB_PASSWORD='<db-password>'

java -cp "<classpath>" com.dl2.jdbc.cli.SalesforceToDatabaseCommand `
  --direction salesforce-to-db `
  --dialect mysql `
  --host 127.0.0.1 --port 3307 --database dl2_demo `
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

OAuth opens the native Data Loader PKCE browser flow. No Salesforce password or
token is written to the environment or generated configuration.

## 4. Supported write operations

| `--write-mode` | SQL generated | Behavior |
|---|---|---|
| `insert` | `INSERT INTO ... VALUES (...)` | Repeated extraction with an existing primary key fails and rolls back that batch |
| `update` | `UPDATE ... SET ... WHERE key = @key@` | Updates existing target rows; use `--key-column Id` |

There is **no implicit upsert**. R4 does not invent merge semantics. Use
`insert` for initial load and `update` for propagation, or supply a target table
whose constraints match the chosen mode.

## 5. Transaction behavior

`DatabaseWriter` manages the JDBC connection with auto-commit disabled:

- each batch is committed after a successful `executeBatch`;
- a failed batch is rolled back by `DatabaseWriter.endException`;
- with batch size 1, valid rows before and after a failed row are committed,
  while the failed row is rolled back and reported in the error CSV.

## 6. Output

Data Loader writes timestamped success/error CSVs to the run status directory.
`process.enableExtractStatusOutput=true` is generated because extraction status
files are off by default upstream.

## 7. Verified limits

Live-tested only against MariaDB 11.4.5. The shared writer configuration can be
generated for PostgreSQL, SQL Server, and Snowflake, but those dialects were not
live-tested in R4. Boolean values need a text-compatible target column unless a
dialect-specific SQL conversion is added later. Date/time conversion and
dialect-specific identifier quoting remain unvalidated.
