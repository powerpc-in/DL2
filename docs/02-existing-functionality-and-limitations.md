# 02 — Existing Functionality Inventory and Limitations

**Status:** Assessment for approval  
**Scope:** Salesforce Data Loader v67.0.0, with emphasis on capabilities relevant to the DL2 migration platform.

---

## 1. Functional inventory

### 1.1 Salesforce operations

| Capability | Status | Reuse position |
|---|---|---|
| Insert | Partner, Bulk v1, Bulk v2 | Reuse Salesforce clients; new executor controls batching/checkpoints. |
| Update | Partner, Bulk v1, Bulk v2 | Reuse. |
| Upsert | Partner, Bulk v1, Bulk v2; external ID configurable | Reuse; preferred idempotent migration operation. |
| Delete | Partner, Bulk v1, Bulk v2 | Reuse. |
| Undelete | Partner only | Reuse; not available through Bulk. |
| Hard delete | Bulk only | Reuse with explicit guardrails. |
| Extract | Partner, Bulk v1, Bulk v2; SOQL or extract-all | Reuse for Salesforce-to-RDBMS export. |
| Extract all | Partner, Bulk v1, Bulk v2 | Reuse with deleted-record semantics. |
| Assignment rules | Supported for inserts/upserts | Preserve in classic; expose only if needed in Studio. |
| Duplicate rules | Pilot properties exist | Do not make migration depend on pilot flags. |
| Batch size / request size | Configurable | Reuse values; enforce safe bounds. |
| Bulk API serial mode | Configurable | Expose as advanced connection/job setting. |
| Binary/attachment extraction | Present, especially Bulk v1 zip content | Not required for initial migration scope; assess separately. |

Evidence: [OperationInfo.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/action/OperationInfo.java#L47), [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L338).

### 1.2 Salesforce connectivity and authentication

| Capability | Status | Notes |
|---|---|---|
| Username/password login | Yes | Classic behavior must remain unchanged. |
| OAuth browser/PKCE flow | Yes | Reuse for Studio sign-in; verify headless behavior. |
| OAuth access/refresh token | Yes | Token persistence/encryption rules need tests. |
| External Client App support | Yes | Preserve endpoints/client IDs. |
| Production/sandbox selection | Yes | Endpoint validation exists. |
| Proxy support | HTTP/HTTPS, NTLM fields | Reuse; document Windows proxy nuances. |
| Session reuse | Configurable | Keep per-process session isolation. |
| API selection | Partner / Bulk v1 / Bulk v2 / REST | New engine should choose explicitly, not rely on UI globals. |
| API limit display | Yes, in classic UI | Studio should display limits independently. |

### 1.3 Configuration

| Capability | Status | Notes |
|---|---|---|
| `config.properties` | Yes | 110 properties in the generated config metadata; exact defaults must be frozen. |
| `salesforce.config.dir` | Yes | Supported CLI/system setting; primary isolation mechanism. |
| `process-conf.xml` | Yes | Spring bean definitions for batch processes. |
| `database-conf.xml` | Yes | Spring bean definitions for JDBC data sources and SQL. |
| Mapping files (`.sdl`) | Yes | Reuse for classic and possibly plain Studio mappings. |
| Last-run state | Yes | Stored under config dir or configured last-run directory. |
| Encrypted values | Yes | AES with user key file. |
| Per-user settings save | Yes | Writes directly to config file, non-atomically. |
| Command-line overrides | Yes | `key=value` arguments. |
| Read-only config mode | Yes | Internal/test flag; not a multi-user solution by itself. |
| Locale/timezone | Yes | Impacts date conversions; must be explicit in migration jobs. |

### 1.4 Data access

| Capability | Status | Notes |
|---|---|---|
| CSV read/write | Yes | Delimiter, charset, BOM, header behavior. |
| Generic JDBC read | Yes | `databaseRead` via `database-conf.xml`. |
| Generic JDBC write | Yes | `databaseWrite`; inserts, updates, deletes. |
| Named SQL parameters | Yes | `@param@` syntax mapped to prepared-statement parameters. |
| Generated keys | Model exists | `SqlConfig` has generated-key column names, but writer support is limited/not used by default. |
| Connection pool | DBCP2 `BasicDataSource` | Configurable only through Spring XML; no UI. |
| Transaction control | Manual commit | Auto-commit disabled; commit per write batch; rollback on batch exception. |
| Vendor drivers | Not bundled | User/deployment must provide JDBC drivers. |
| Schema/table browser | No | New capability required. |
| SQL editor | No | New capability required. |
| Query timeout/cancel | No | New capability required. |
| Checkpoint/resume | No | New capability required. |
| Batch parallelism | No | Sequential today; new engine requirement is sequential. |

### 1.5 Mapping and conversion

| Capability | Status | Notes |
|---|---|---|
| Salesforce field mapping | Yes | `LoadMapper` / `SOQLMapper`. |
| Auto-match | Yes | Useful as a starting point. |
| Relationship/lookup handling | Yes | External ID and parent lookup formats. |
| Type conversion | Yes | `dyna` converters for boolean, date, integer, references. |
| Rich text handling | Yes | Regex-based HTML handling. |
| Arbitrary transforms | No | New transformation engine required. |
| Mapping validation | Partial | Existing validation tied to described metadata. |
| Transform testability | No | New engine must be independently unit-testable. |

### 1.6 UI and operations

| Capability | Status | Notes |
|---|---|---|
| SWT/JFace desktop UI | Yes | Classic interface must remain. |
| Operation wizards | Yes | Insert/update/upsert/delete/undelete/hard delete/extract. |
| CSV viewer | Yes | Reusable pattern, not necessarily code. |
| Advanced settings | Yes | Large property surface. |
| Progress monitor | Yes | Per-operation UI progress. |
| Batch mode | Yes | Windows-supported per Salesforce. |
| Encryption utility | Yes | Key creation, encrypt/decrypt. |
| Installer | Per-user | Not machine-wide. |
| Upgrade check | Yes | Network call at startup in UI/batch. |
| Update download | Link/dialog | Not an enterprise patch-management mechanism. |

### 1.7 Logging and diagnostics

| Capability | Status | Notes |
|---|---|---|
| Log4j2 | Yes | Configurable via config directory. |
| Default log | `${java.io.tmpdir}/sdl.log` | Shared by same-user sessions unless redirected. |
| Debug SOAP/REST files | Yes | Paths configured explicitly. |
| Status success/error CSVs | Yes | Default sibling `status` directory. |
| Last-run properties | Yes | Per config dir by default. |
| Audit trail | No | New append-only audit required. |

---

## 2. Configuration behavior that affects deployment

### 2.1 Default configuration directory is inside the installation

```text
<directory containing dataloader.jar>/configs
```

`AppConfig.getDefaultConfigDir()` calls `AppUtil.getDirContainingClassJar(AppConfig.class)`. In a machine-wide install this resolves to `C:\Program Files\DL2\DataLoader\configs`.

The UI then checks that `config.properties` is writable before opening:

- [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1881)
- [Controller.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/controller/Controller.java#L326)

If the installation directory is correctly read-only for standard users, classic Data Loader **will refuse to start** unless the launcher redirects the config directory. This is a hard requirement, not a preference.

### 2.2 Writable state derived from the config directory

| State | Default location | Consequence |
|---|---|---|
| `config.properties` | `<config-dir>/config.properties` | Shared if config dir shared. |
| `defaultConfig.properties` | `<config-dir>/defaultConfig.properties` | Seed file. |
| `database-conf.xml` | `<config-dir>/database-conf.xml` | Per-user DB definitions. |
| `process-conf.xml` | `<config-dir>/process-conf.xml` | Per-user batch definitions. |
| Mapping files | `<config-dir>/...` or explicit path | Per-user. |
| `lastRun` properties | `<config-dir>/<prefix>_lastRun.properties` by default | Collision if config shared. |
| Status success/error CSVs | `<config-dir>/../status` by default | Collision if config shared. |
| Log | `${java.io.tmpdir}/sdl.log` | Same-user session collision. |
| Encryption key | `%USERPROFILE%\.dataloader\dataLoader.key` | Per-user by default, but path should be explicit and ACL-controlled. |

Evidence: [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L665), [Controller.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/controller/Controller.java#L452), [log4j2.properties](../upstream/dataloader-67.0.0/src/main/resources/log4j2.properties#L1).

### 2.3 Save behavior is not concurrency-safe

`AppConfig.save()` writes `config.properties` with a plain `FileOutputStream` after mutating/restoring in-memory properties. There is no file lock, atomic temporary-file replace, or conflict detection.

Consequences:

- Two same-user processes saving at the same time can overwrite or corrupt settings.
- A crash during save can leave a partial file.
- A shared config directory is unacceptable even for the same Windows account with multiple sessions.

Evidence: [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L1337).

### 2.4 Credential handling

- Sensitive values are encrypted with AES before persistence; names include Salesforce password, proxy password, OAuth tokens, OAuth client secrets, and external client app secrets.
- The default encryption key is under the user profile, not the installation.
- The source constant is `dataLoader.key` (capital L); the README refers to `dataloader.key`. This discrepancy must be handled explicitly in migration and documentation.
- Existing `EncryptedDataSource` can decrypt a database password in `database-conf.xml` using the same mechanism.

Evidence: [AppConfig.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/config/AppConfig.java#L600), [EncryptionAesUtil.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/security/EncryptionAesUtil.java#L121), [EncryptedDataSource.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/dao/EncryptedDataSource.java#L57).

Implication: per-user credential isolation is possible without changing the classic encryption format, provided each process uses its own config directory and the user's key file, and directory ACLs prevent other users from reading them.

### 2.5 Configuration defaults are a compatibility contract

There are 110 properties in the generated `properties.csv` metadata, and 147 extracted string-valued constants (the latter includes endpoint/client-ID values that are not all user-configurable). Some properties are internal, read-only, or unpublished. The DL2 fork must freeze:

- key names,
- default values,
- which keys are persisted,
- which keys are encrypted,
- which keys are read-only,
- command-line override behavior.

An automated compatibility test should compare a generated config metadata snapshot against the v67.0.0 baseline.

`AppConfig` already generates `ConfigPropertyMetadata` CSV on initialization. That can seed a compatibility test, but the baseline must be captured before changes.

---

## 3. Existing database DAO: reuse assessment

### 3.1 What works

- Vendor-neutral JDBC by design.
- Prepared statements and named parameters.
- Fetch-size control.
- Manual transaction control with commit per batch.
- Rollback on batch exception.
- Connection validation.
- Supports read and write modes.
- Already demonstrated by the sample database-to-Salesforce upsert and Salesforce-to-database extract.

### 3.2 Limitations that matter for migration

| Limitation | Evidence | Impact |
|---|---|---|
| SQL is fixed in `database-conf.xml`; no ad-hoc execution API | `DatabaseReader` reads `SqlConfig.getSqlString()` | A SQL editor and dynamic jobs need generated config or a new layer. |
| Column list is manually configured | `SqlConfig.columnNames`; `DatabaseReader.initializeDaoColumnsList` | Column drift and case/alias mismatches; metadata should drive columns. |
| Result rows are read by column label | `rs.getObject(columnName)` | Case-sensitive or duplicate labels can fail; SQL Server/Snowflake aliases need care. |
| Total row count reads every row, then closes and reopens the reader | `DAORowUtil.calculateTotalRows` | Doubles source work and breaks progress accuracy/performance for large tables. |
| No query timeout or cancellation | `PreparedStatement` usage has no timeout | Long queries can hang UI/session; no clean cancel. |
| No checkpoint/cursor persistence | Reader is process-local | Crash means restart from the beginning. |
| No keyset/offset management | External query responsibility | Large-table migration needs deterministic pagination. |
| Writer commit per batch, no idempotency | `DatabaseWriter.writeRowList` | A crash after commit and before external checkpoint can duplicate writes. |
| Batch success accounting is weak | Writer only interprets `SUCCESS_NO_INFO` specially | Counts can under-report; needs a new writer for migration. |
| Named-parameter parser is naive | `@param@` scanning; requires `start > 0` | Parameters at the start of SQL and literal `@` are fragile. |
| LOB/CLOB/JSON types are not first-class | Type mapping only handles date/time/numeric/string | Snowflake VARIANT, SQL Server `uniqueidentifier`, JSON, and large text need explicit handling. |
| Connection pool tuning is only via XML | `BasicDataSource` bean | No connection-profile UI or validation policy. |
| Writer's injectable constructor is package-private | `DatabaseWriter(AppConfig, String, BasicDataSource, SqlConfig)` | Programmatic use outside `com.salesforce...` is restricted. |
| Spring XML can instantiate arbitrary classes | `FileSystemXmlApplicationContext` | User-editable config is powerful but increases hardening requirements. |

### 3.3 Reuse decision

**Use the existing DAO in two places:**

1. **Classic compatibility path** — preserve `databaseRead`/`databaseWrite` exactly.
2. **Simple Studio jobs** — where a configured query and batch write are sufficient.

**Do not use it as the migration engine.** Build a new JDBC layer that:

- streams with keyset pagination,
- applies query timeouts and cancellation,
- exposes metadata for the browser/editor,
- records batch boundaries,
- supports idempotent destination writes,
- can be tested against vendor test containers.

This is an extension, not a replacement. The classic DAO remains available and unchanged.

---

## 4. Other gaps relevant to the product

| Gap | Required capability |
|---|---|
| No schema browser | Metadata service and UI tree. |
| No SQL editor | Editor with read-only guard, timeout, max rows, cancel, explain. |
| No migration project model | Projects, connections, mappings, tasks, dependencies. |
| No dependency graph | DAG validation, topological order, sequential execution. |
| No checkpoint store | Durable per-run state and resume. |
| No retry policy | Error classification, exponential backoff, max attempts. |
| No audit log | Append-only, redacted, hash-chained run events. |
| No monitoring view | Task and batch progress, throughput, errors, API limits. |
| No installer for machine-wide use | Dedicated DL2 MSI/bootstrapper. |
| No per-session state | Launcher and session manager. |

---

## 5. Conclusion

The existing product provides credible Salesforce connectivity, mapping primitives, and a generic JDBC DAO. It does not provide the database metadata, streaming, checkpointing, or orchestration semantics needed by a migration platform.

The safe strategy is:

- protect and reuse the classic subsystems,
- build a new connector and migration layer under `com.dl2.migration`,
- keep a compatibility adapter to the old DAO,
- avoid changing existing classes until a specific, approved limitation cannot be solved outside them.
