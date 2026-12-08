# DL2 sidecar platform

This Maven reactor contains the DL2-authored modules. It does not modify or repackage the upstream Salesforce source.

## Modules

| Module | Current content |
|---|---|
| `dl2-common` | Product identity and common primitives |
| `dl2-session` | Per-user/per-session path calculation, config seeding, session lock, shared workspace paths |
| `dl2-jdbc` | PostgreSQL JDBC connection test, SQL source, upstream `DatabaseReader` adapter, CSV CLI |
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

### PostgreSQL integration test

The real PostgreSQL test is opt-in:

```powershell
$env:DL2_PG_URL='jdbc:postgresql://127.0.0.1:55432/dl2_demo'
$env:DL2_PG_USER='dl2'
$env:DL2_PG_PASSWORD=''
mvn -B -ntp -pl dl2-jdbc -am test
```

Without those variables, the test is skipped and the rest of the build remains offline-safe.

## First slice

`com.dl2.jdbc.cli.DatabaseToCsvCommand`:

1. Tests the JDBC connection.
2. Generates the upstream `database-conf.xml` shape.
3. Reads through the existing `DatabaseReader`.
4. Writes through the existing `CSVFileWriter`.

See `../docs/12-internal-rdbms-reassessment.md` and
`../artifacts/verification/rdbms-first-slice.txt`.

## Boundary

- No schema browser, SQL editor, migration UI, DAG engine, CDC, or enterprise
  checkpoint/recovery is implemented.
- No upstream class is modified.
- The classic Salesforce UI is launched, not rebuilt.
