# DL2 — Salesforce Data Loader Extension and Data Migration Platform

**Repository:** `powerpc-in/DL2` (public)  
**Status:** Internal-use RDBMS extension; PostgreSQL/MySQL live; database-to-Salesforce execution path implemented, live Salesforce validation pending credentials  
**Classic product:** Salesforce Data Loader v67.0.0  
**Source baseline:** tag `v67.0.0`, commit `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a`  
**License:** BSD-3-Clause (see `LICENSE` and `NOTICE`)

---

## 1. What DL2 is

DL2 is an internal team tool built alongside the existing Salesforce Data Loader desktop application.

The current priority is narrow:

1. **Preserve the classic Data Loader** and all existing CSV/Salesforce operations.
2. **Add practical RDBMS source and destination support** using JDBC and the existing Data Loader DAO/process architecture.

Milestone 1 established the repository and Windows foundation. The RDBMS slice
now supports a shared JDBC source path for PostgreSQL, SQL Server, Snowflake,
and MySQL-compatible databases, reading bounded batches through the existing
`DatabaseReader` and writing through the existing `CSVFileWriter`. PostgreSQL
and MariaDB/MySQL are live-tested. Commercial installer, sharing, orchestration,
and UI work is deliberately deferred. See
[`docs/13-rdbms-connector-status.md`](docs/13-rdbms-connector-status.md).

---

## 2. Protected upstream subsystem

The original Salesforce source is preserved under `upstream/dataloader-67.0.0/` with its original package names, vendor notices, and licensing.

- Upstream package: `com.salesforce.dataloader`
- DL2 package: `com.dl2.*`
- Upstream classes are not renamed, rebranded, or modified in Milestones 0–2.
- Any later upstream exception requires separate written approval and an isolated patch.
- DL2 changes are never pushed to Salesforce's official repository.

Assessment: [`docs/01-source-version-and-architecture.md`](docs/01-source-version-and-architecture.md).

---

## 3. Repository layout

```text
README.md
LICENSE
NOTICE
.gitignore

docs/                     Assessment, decisions, and specifications
artifacts/                Evidence, inventories, and baseline logs
upstream/                 Exact Salesforce v67.0.0 source snapshot
release/                  Release provenance (not redistributed binaries by default)
dataloader/               Fork boundary and preservation policy
platform/                 DL2 sidecar Maven reactor
distribution/windows/     Machine-wide installer and launcher resources
baseline/v67.0.0/         Frozen source/build/test baseline metadata
tools/build/              Reproducible build helpers
tools/verification/       Verification scripts and evidence generators
```

The milestone plan is in [`docs/06-proposed-architecture-and-milestones.md`](docs/06-proposed-architecture-and-milestones.md).

---

## 4. Approved architecture

| ID | Decision |
|---|---|
| D1 | Sidecar Maven reactor with protected upstream baseline |
| D2 | No upstream modifications in Milestones 0–2 |
| D3 | Bundle private Temurin JRE 17; managed external JRE fallback |
| D4 | Windows Server/multi-user RDP validation gate |
| D5 | Approved permissively licensed JDBC drivers; MySQL redistribution requires legal review; MariaDB Connector/J preferred candidate |
| D6 | Per-user/per-session isolation plus controlled shared workspace |
| D7 | Harden and document the regression baseline before enforcing gates |
| D8 | H2 for v1 checkpoints behind a replaceable interface |

Full register: [`docs/08-architecture-decision-register.md`](docs/08-architecture-decision-register.md).

---

## 5. Windows deployment model

Shared application files:

```text
C:\Program Files\DL2\DataLoader\
```

Per-user private state:

```text
%LOCALAPPDATA%\DL2\DataLoader\
```

Controlled shared workspace:

```text
C:\ProgramData\DL2\DataLoader\Shared\
```

The shared installation is read-only for standard users. The launcher supplies a per-user, per-session `salesforce.config.dir` and isolated status, temp, and log paths. See:

- [`docs/04-windows-deployment-and-session-isolation.md`](docs/04-windows-deployment-and-session-isolation.md)
- [`docs/09-mixed-sharing-architecture.md`](docs/09-mixed-sharing-architecture.md)

---

## 6. Build and test

Prerequisites: JDK 17, Maven 3.9+, and the official Salesforce Data Loader
v67.0.0 JAR at `release/v67.0.0/dataloader-67.0.0.jar`.

```powershell
# Installs com.force:dataloader:67.0.0 from the release JAR if needed
tools/build/Build-Platform.ps1

# Or manually
tools/build/Install-UpstreamArtifact.ps1
cd platform
mvn clean verify
```

### RDBMS source and migration

```powershell
$env:DL2_DB_PASSWORD=''
java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToCsvCommand `
  --dialect postgresql --host 127.0.0.1 --port 55432 --database dl2_demo `
  --user dl2 --query "select id, external_id, name from accounts order by id" `
  --output accounts.csv
```

This uses the existing Data Loader `DatabaseReader` and `CSVFileWriter`.

For a direct database-to-Salesforce migration through the existing
`databaseRead` batch path:

```powershell
$env:DL2_DB_PASSWORD='<db-password>'
$env:DL2_SFDC_PASSWORD='<salesforce-password>'
# Optional; only when the login IP is not trusted:
# $env:DL2_SFDC_SECURITY_TOKEN='<security-token>'
$env:DL2_SFDC_KEY_FILE="$env:USERPROFILE\.dataloader\dataLoader.key"

java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToSalesforceCommand `
  --dialect mysql --host db.local --database demo --db-user dl2 `
  --query "select id, external_id, name from accounts order by id" `
  --entity Account --operation upsert --external-id-field External_Id__c `
  --mapping-file accountUpsert.sdl --sfdc-username integration@example.com
```

The Salesforce password is encrypted with the official Data Loader key file and
never appears in plaintext in generated configuration. Direct execution was
tested up to Salesforce authentication; live upsert awaits sandbox credentials.
See [`docs/14-r3-database-to-salesforce.md`](docs/14-r3-database-to-salesforce.md).

The upstream build and baseline evidence are recorded in [`baseline/v67.0.0/`](baseline/v67.0.0/). The original suite is **not green as found**; failures are triaged in [`docs/05-regression-baseline-and-test-strategy.md`](docs/05-regression-baseline-and-test-strategy.md).

---

## 7. Branch model

```text
main                        DL2 integration branch
vendor/v67.0.0              exact upstream baseline (protected)
feature/m1-repository-and-scaffold
```

- Do not force-push or rewrite history.
- Do not commit generated build output, Maven caches, or assessment tooling.
- Do not commit credentials or customer data.

---

## 8. Source provenance

- Official source: `https://github.com/forcedotcom/dataloader`
- Tag: `v67.0.0`
- Commit: `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a`
- Official release asset SHA-256: `ca9e67558772d76e794e95c9c9db3ec5286faa31dcf83b6faf3312818da66587`

The workspace did **not** contain the originally supplied `dataloader_v67.0.0.zip`. The official GitHub release asset was used instead. It was verified against the published SHA-256 and MD5. See [`release/v67.0.0/PROVENANCE.md`](release/v67.0.0/PROVENANCE.md).

---

## 9. Milestone boundary

Milestone 1 includes:

- repository and branch structure,
- sidecar Maven reactor with smoke tests,
- session-aware launcher prototype,
- per-user/per-session configuration/status/log/temp isolation,
- machine-wide installer prototype,
- read-only installation ACLs and all-users shortcuts,
- regression harness hardening,
- classic Windows smoke test,
- multi-session validation plan and available evidence,
- mixed-sharing architecture specification.

Milestone 1 excludes JDBC connectors, schema browser, SQL editor, migration mapping UI, database-to-Salesforce or Salesforce-to-database execution, DAG engine, and production checkpoint/recovery.

Do not start Milestone 2 without explicit approval.
