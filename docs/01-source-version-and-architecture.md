# 01 — Source, Version and Architecture Assessment

**Status:** Assessment for approval  
**Baseline:** Salesforce Data Loader v67.0.0  
**No upstream source was modified.**

---

## 1. Exact source lineage

### 1.1 Verified release identity

| Item | Verified value |
|---|---|
| Official repository | `https://github.com/forcedotcom/dataloader` |
| Release tag | `v67.0.0` |
| Tag target commit | `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a` |
| Commit subject | `Merge pull request #1662 ... Append DBR/DBW client-name suffix for batch database DAO + bump to v67` |
| POM version | `67.0.0` |
| Packaged runtime version | `67.0.0` |
| Java minimum | `17` |
| Official release asset | `dataloader_v67.0.0.zip` |
| Release asset SHA-256 | `ca9e67558772d76e794e95c9c9db3ec5286faa31dcf83b6faf3312818da66587` |
| Release asset MD5 | `2d2e9359dfe6fb5c4a23afee9d185b42` |
| Source archive SHA-256 | `768ea803cfefe2343dfc674f918912b20843457a35a1da8774f89a874e81c3a9` |

Evidence:

- GitHub release metadata and tag resolution were read from the GitHub API.
- The official release ZIP's MD5 matches the value published in the release notes.
- The official release ZIP's SHA-256 matches the `digest` published by GitHub for the asset.
- `dataloader-67.0.0.jar` contains `com/salesforce/dataloader/version.properties` with `dataloader.version = 67.0.0` and `java.min.version = 17`.

### 1.2 Source archive

The tag archive expands to `dataloader-67.0.0/`. It was downloaded from the tagged `codeload` URL and hashed. The POM at the archive root declares:

```xml
<groupId>com.force</groupId>
<artifactId>dataloader</artifactId>
<version>67.0.0</version>
<packaging>jar</packaging>
```

The commit's own diff confirms the version bump from 66.0.0 to 67.0.0 and the Force Partner API dependency bump to 67.0.0.

### 1.3 Release support statement

The v67.0.0 release notes state:

- Java Runtime Environment 17 or later.
- Windows 10 and Windows 11 on Intel x86-64.
- macOS 13–15 on Intel and Apple Silicon.
- At least 120 MB disk and 256 MB RAM.
- Known issue: some real-time event objects with JSON fields may fail to query with the bundled Partner API 67.0.0.

**Windows Server is not listed as a supported platform by Salesforce.** The DL2 target environment must therefore be validated explicitly (see doc 04 and doc 06, risk R1).

### 1.4 Missing supplied package

The workspace did not contain the stated `dataloader_v67.0.0.zip`. The official release asset was downloaded instead, and both hashes match the published values. If DL2's original package differs (for example, a vendor-repackaged ZIP), it must be compared and reconciled before the baseline is frozen.

---

## 2. Repository inventory

The v67.0.0 tree contains **490 files**:

| Category | Count |
|---|---:|
| Java source files | 286 |
| Main Java | 227 |
| Test Java | 58 |
| Contribution Java (`contrib/xlstocsv`) | 1 |
| `.sdl` mapping files | 59 |
| `.csv` fixtures | 50 |
| XML/Spring/property/Markdown/build files | remainder |

Code size:

| Area | Approx. lines |
|---|---:|
| Main Java | 35,463 |
| Test Java | 13,294 |

Largest main areas (line count approximations from the source scan):

- `ui` — 8,871 lines, 39 classes
- `config` — 2,665 lines
- `bulk` — 2,168 lines
- `mapping` — 2,124 lines
- `action` — 1,437 lines
- `client` — 1,991 lines
- `dao` — 549 lines plus `database` 965 lines and `csv` 607 lines
- `process` — 814 lines

The complete file and class manifests are in:

- `artifacts/inventory/source-files.csv`
- `artifacts/inventory/java-classes.csv`

---

## 3. Original architecture

### 3.1 Layering

```text
┌──────────────────────────────────────────────────────────────┐
│ Launch / UI                                                  │
│  DataLoaderRunner  →  Controller  →  LoaderWindow / wizards  │
│  Batch launcher    →  ProcessRunner → ProcessConfig (Spring) │
└──────────────────────────────┬───────────────────────────────┘
                               │
┌──────────────────────────────▼───────────────────────────────┐
│ Configuration and session                                    │
│  AppConfig (static currentConfig), LastRunProperties,        │
│  EncryptionAesUtil, LoggingUtil                              │
└──────────────────────────────┬───────────────────────────────┘
                               │
┌──────────────────────────────▼───────────────────────────────┐
│ Salesforce integration                                       │
│  LoginClient / PartnerClient / BulkV1Client / BulkV2Client   │
│  CompositeRESTClient / SObjectMetaDataClient                 │
│  SOAP Partner API, Bulk API 1.0, Bulk API 2.0, REST          │
└──────────────────────────────┬───────────────────────────────┘
                               │
┌──────────────────────────────▼───────────────────────────────┐
│ Mapping and operations                                      │
│  LoadMapper / SOQLMapper, OperationInfo, Actions, Visitors   │
└──────────────────────────────┬───────────────────────────────┘
                               │
┌──────────────────────────────▼───────────────────────────────┐
│ Data access                                                 │
│  DataAccessObjectFactory                                    │
│  CSVFileReader/Writer                                       │
│  DatabaseReader/Writer → Spring database-conf.xml → JDBC    │
└──────────────────────────────────────────────────────────────┘
```

### 3.2 Configuration singleton

`AppConfig` is a process-wide singleton with a static `currentConfig`. It:

1. Resolves the configuration directory once via `getConfigurationsDir()`.
2. Loads `config.properties` from that directory.
3. Applies defaults, then CLI/process overrides.
4. Initializes `LastRunProperties`.
5. Saves user changes back to the same file on exit or explicit save.

Key source evidence:

- `AppConfig.getConfigurationsDir()` and `setConfigurationsDir()` — [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1881)
- Default: `getDirContainingClassJar(AppConfig.class) + "/configs"` — [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1888)
- `salesforce.config.dir` system property/argument handling — [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1894)
- Config file creation/extraction and write check — [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1963)
- UI refuses to start if `config.properties` is not writable — [Controller.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/controller/Controller.java#L326)

### 3.3 Launch modes

`DataLoaderRunner` supports:

- `run.mode=ui` (default): installs/relaunches with the SWT native library if needed, then opens `LoaderWindow`.
- `run.mode=batch`: `ProcessRunner.runBatchMode`, loading a process bean from `process-conf.xml`.
- `run.mode=install`: the interactive per-user installer.
- `run.mode=encrypt`: key/password utility.

Batch mode requires a configuration directory and an optional process bean name:

```text
process <configuration-folder> [process-bean-id]
```

Evidence: [DataLoaderRunner.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/process/DataLoaderRunner.java#L78), [ProcessRunner.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/process/ProcessRunner.java#L219).

### 3.4 Data access

`DataAccessObjectFactory` maps four string types:

- `csvRead`
- `csvWrite`
- `databaseRead`
- `databaseWrite`

Evidence: [DataAccessObjectFactory.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/dao/DataAccessObjectFactory.java#L46).

The database types use:

- `database-conf.xml` in the configuration directory.
- Spring `FileSystemXmlApplicationContext` to instantiate `DatabaseConfig` beans.
- A `BasicDataSource` (Apache Commons DBCP2) with driver class, URL, username, password.
- A `SqlConfig` bean with SQL text, column names, optional named parameters, and generated-key names.

Evidence: [DatabaseConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/dao/database/DatabaseConfig.java#L36), [SqlConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/dao/database/SqlConfig.java#L30).

### 3.5 Salesforce operations

Eight operations are modeled in `OperationInfo`:

| Operation | Extraction? | Partner | Bulk v1 | Bulk v2 |
|---|---|---|---|---|
| insert | No | Yes | Yes | Yes |
| update | No | Yes | Yes | Yes |
| upsert | No | Yes | Yes | Yes |
| delete | No | Yes | Yes | Yes |
| undelete | No | Yes | — | — |
| hard_delete | No | — | Yes | Yes |
| extract | Yes | Yes | Yes | Yes |
| extract_all | Yes | Yes | Yes | Yes |

Evidence: [OperationInfo.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/action/OperationInfo.java#L47).

Authentication supports username/password, OAuth browser flow, OAuth tokens, external client apps, and production/sandbox environments. Proxy support is present. Credentials are encrypted for storage with AES and a user key file.

---

## 4. Extension points and coupling

| Extension point | Assessment | Recommended use |
|---|---|---|
| `DataReaderInterface` / `DataWriterInterface` | Clean, small interfaces; suitable for adapters. | Implement DL2 streaming adapters. Reuse for simple legacy paths. |
| `DataAccessObjectFactory` | Hard-coded `if/else`; no ServiceLoader or registry. | Do not edit initially. Build a separate DL2 factory; only patch if a stable upstream extension point is essential. |
| `DatabaseReader` / `DatabaseWriter` | Public classes, but writer's injectable constructor is package-private. Tied to `database-conf.xml` and `AppConfig`. | Reuse via the public single-argument constructors plus generated per-job XML for compatibility; use a new JDBC layer for migration. |
| `Controller` | Public singleton factory, but private constructor and UI-adjacent behavior (version check, mapper, DAO). | Use as a Salesforce session/bootstrap facade where possible; avoid depending on it in domain logic. |
| `PartnerClient`, `BulkV1Client`, `BulkV2Client` | Public; constructors take `Controller`. Bulk v2 connection exposes job create/status/result methods. | Wrap behind `SalesforceGateway`; reuse transport and job primitives. |
| `LoadMapper` / `SOQLMapper` | Public mapping classes tied to metadata clients and `TableRow`. | Reuse for plain field mapping; add a transformation pipeline before mapping. |
| `AppConfig` | Static singleton; not injectable; process-wide. | Keep classic behavior. New modules should use a narrow `LegacyConfigAdapter` rather than spreading singleton access. |
| `OperationInfo` / actions | Enum and action constructors are fixed; actions drive UI progress. | Do not extend for migration. New executor uses operation descriptors. |
| UI | `LoaderWindow` and wizards are tightly coupled to `Controller`. | Do not modify. Build a separate `MigrationStudioWindow`; reuse SWT/JFace widgets and services only. |
| Logging | Log4j2 config resolved from config dir; default file is `${java.io.tmpdir}/sdl.log`. | Inject a session-specific Log4j2 configuration through the launcher. |

### 4.1 Protected subsystem boundary

The following are treated as the protected classic subsystem:

- `com.salesforce.dataloader.process.*`
- `com.salesforce.dataloader.controller.Controller`
- `com.salesforce.dataloader.config.*`
- `com.salesforce.dataloader.action.*`
- `com.salesforce.dataloader.ui.*`
- `com.salesforce.dataloader.dao.*` (existing behavior)
- bundled `config.properties`, `log4j2.properties`, samples, and launch scripts

Rules:

1. No refactoring for style.
2. No renamed classes, signatures, properties, defaults, or operations.
3. No new mandatory initialization in classic startup.
4. Any changed line is linked to a defect or an approved extension need, tested against classic and DL2 paths.
5. The classic JAR must run with no DL2 JARs on the classpath.

---

## 5. Build and runtime observations

- Maven 3.6+ is enforced; Java release 17 is configured.
- The build uses a shaded JAR with main class `com.salesforce.dataloader.process.DataLoaderRunner`.
- The shaded JAR excludes platform SWT artifacts; the build copies SWT native JARs into `target/classes/{win,mac,linux}`.
- Windows build requires a `7z` executable on `PATH`. The Ant task invokes it as `7z -d <jar> ...`; current 7-Zip releases reject `-d` as an archive-delete switch (the standalone command is `d`). In this environment the task logged non-fatal errors and the shaded JAR still built. This must be handled explicitly in the DL2 build image so release builds are clean and reproducible.
- The official release JAR does not bundle any JDBC vendor driver or `META-INF/services/java.sql.Driver` entry.
- The packaged `dataloader_v67.0.0.zip` contains only the JAR, installer launcher, `util` scripts, and signature metadata. The installer extracts `configs`/`samples` and OS launchers from the JAR.

---

## 6. Conclusion

The original codebase is a mature, tightly integrated SWT/JFace desktop application with a usable data-access abstraction and a well-defined Salesforce client layer. It is a good foundation for reuse at the edges, but not a good foundation for a migration orchestrator without a new layer.

The appropriate strategy is **strangler-sidecar**, not fork-wide refactoring:

- Keep the classic application intact.
- Build migration capability outside its packages.
- Reuse stable interfaces and clients.
- Introduce new abstractions only where the classic implementation is insufficient: streaming, cancellation, checkpoints, schema metadata, dialect handling, and multi-session state.

This is carried into the proposed structure in doc 06.
