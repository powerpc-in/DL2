# DL2 sidecar platform

This Maven reactor contains the DL2-authored modules. It does not modify or repackage the upstream Salesforce source.

## Modules

| Module | Current content |
|---|---|
| `dl2-common` | Product identity and common primitives |
| `dl2-session` | Per-user/per-session path calculation, config seeding, session lock, shared workspace paths |
| `dl2-jdbc` | Shared JDBC connection test, SQL source, upstream `DatabaseReader` adapter, streaming CSV CLI, PostgreSQL/SQL Server/Snowflake/MySQL driver selection |
| `dl2-salesforce` | Foundation marker and protected-namespace guard; no adapter implementation |
| `dl2-migration` | Foundation marker; no migration engine |
| `dl2-studio` | Placeholder entry point; no UI |
| `dl2-launcher` | Session-aware launcher prototype, isolation plan, SWT native extraction |
| `dl2-installer` | Canonical installer path constants; MSI lives under `distribution/windows` |

## Build

The JDBC module compiles against the official Salesforce Data Loader JAR. The
build helper installs it from `release/v67.0.0/dataloader-67.0.0.jar` if needed:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
..\tools\build\Build-Platform.ps1
```

Or manually:

```powershell
..\tools\build\Install-UpstreamArtifact.ps1
mvn -B -ntp clean verify
```

### PostgreSQL/MySQL integration tests

The real database tests are opt-in:

```powershell
$env:DL2_PG_URL='jdbc:postgresql://127.0.0.1:55432/dl2_demo'
$env:DL2_PG_USER='dl2'
$env:DL2_PG_PASSWORD=''
$env:DL2_MYSQL_URL='jdbc:mariadb://127.0.0.1:3307/dl2_demo?useSsl=false'
$env:DL2_MYSQL_USER='dl2'
$env:DL2_MYSQL_PASSWORD='<local-test-password>'
mvn -B -ntp -pl dl2-jdbc -am test
```

Without those variables, the tests are skipped and the rest of the build remains offline-safe.

Snowflake and SQL Server drivers are on the classpath and their URL/context
generation is tested, but live tests require external accounts/servers.

## Commands

`com.dl2.jdbc.cli.DatabaseToCsvCommand`:

1. Tests the JDBC connection.
2. Generates the upstream `database-conf.xml` shape.
3. Reads bounded batches through the existing `DatabaseReader`.
4. Writes each batch through the existing `CSVFileWriter`.

`com.dl2.jdbc.cli.DatabaseToSalesforceCommand`:

1. Tests the JDBC connection and validates the SQL.
2. Supports `--auth password` (official Data Loader AES key) and `--auth oauth`
   (official Data Loader PKCE browser flow).
3. Generates `database-conf.xml` and `process-conf.xml`.
4. Launches the existing `DataLoaderRunner` in `databaseRead` batch mode.
5. Returns the Data Loader exit code and leaves timestamped success/error files
   in the run status directory.

See `../docs/15-r3-live-acceptance.md` and
`../artifacts/verification/r3-live-acceptance.txt`.

`com.dl2.jdbc.cli.SalesforceToDatabaseCommand`:

1. Validates the target table and `.sdl` mapping.
2. Generates upstream `DatabaseConfig`/`SqlConfig` write configuration.
3. Generates `process.operation=extract` with `dataAccess.type=databaseWrite`.
4. Launches the existing `DataLoaderRunner`.
5. Supports `insert` and explicit `update` modes; no implicit upsert.

See `../docs/16-r4-salesforce-to-database.md`, `../examples/r4/`, and
`../artifacts/verification/r4-live-acceptance.txt`.

## Boundary

- No schema browser, SQL editor, migration UI, DAG engine, CDC, or enterprise
  checkpoint/recovery is implemented.
- No upstream class is modified.
- The classic Salesforce UI is launched, not rebuilt.
