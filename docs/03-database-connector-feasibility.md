# 03 — Database Connector Feasibility Report

**Status:** Assessment for approval  
**Scope:** SQL Server, Snowflake, MySQL, PostgreSQL, and an extensible JDBC connector architecture.

---

## 1. Executive conclusion

All four requested databases are technically feasible on the existing Java 17 runtime and the generic JDBC foundation used by Data Loader.

The important findings are not connectivity failures; they are:

1. **No JDBC vendor drivers are bundled.** Driver packaging, classpath, architecture, and licensing are deployment concerns.
2. **The existing DAO is vendor-neutral but limited.** It can execute a configured query against any JDBC source, but it is not a schema browser, query editor, or resumable migration engine.
3. **MySQL Connector/J has a redistribution licensing risk.** The technical connector is viable, but a commercial product should not redistribute the GPLv2-licensed Oracle driver without legal review. MariaDB Connector/J (LGPL 2.1) is a strong protocol-compatible alternative.
4. **Snowflake is the highest-complexity connector** because of its driver dependency size, authentication options, metadata semantics, warehouse/role context, and result-format behavior.
5. **SQL Server integrated authentication is the main platform-specific risk** because it may require a native authentication DLL matching the installed driver architecture.

**Recommendation:** proceed with a dialect-based JDBC connector SPI, four first-class dialects, DBCP2 pooling consistent with the existing product, Testcontainers for three databases, and an opt-in live Snowflake test profile.

---

## 2. Connector feasibility matrix

| Criterion | SQL Server | Snowflake | MySQL | PostgreSQL |
|---|---|---|---|---|
| JDBC feasibility | High | High | High | High |
| Java 17 compatibility | Yes | Yes | Yes | Yes |
| Native library needed | Only for integrated Windows auth | No | No | No |
| Driver class | `com.microsoft.sqlserver.jdbc.SQLServerDriver` | `net.snowflake.client.jdbc.SnowflakeDriver` | `com.mysql.cj.jdbc.Driver` | `org.postgresql.Driver` |
| Primary license | MIT | Apache-2.0 | GPLv2 with FOSS exception | BSD-2-Clause |
| Redistribution recommendation | Bundle | Bundle | **Legal review; prefer MariaDB driver** | Bundle |
| Metadata quality | Good | Good, with role/warehouse context | Good | Very good |
| Server-side cursor / fetch control | `selectMethod=cursor` / adaptive | Driver-managed result chunks | `useCursorFetch=true` | `fetchSize` with autocommit off |
| Query timeout | Supported | Supported | Supported | Supported |
| TLS | Supported; encrypt controls | Always TLS to Snowflake | Supported | Supported |
| Authentication complexity | Medium–high (SQL login, Entra ID, Kerberos) | Medium (password, key pair, SSO) | Low–medium | Low–medium |
| Test strategy | Testcontainers | Live account / contract tests | Testcontainers | Testcontainers |
| Overall verdict | **Feasible** | **Feasible with caveats** | **Feasible; licensing gate** | **Feasible** |

Observed Maven Central release values on the assessment date are recorded only to avoid pinning obsolete artifacts. They must not be treated as approved versions:

- `com.microsoft.sqlserver:mssql-jdbc` — latest observed release was a preview variant; select a stable Java 17-compatible release.
- `net.snowflake:snowflake-jdbc` — 4.4.1 observed.
- `com.mysql:mysql-connector-j` — 26.10.0 observed.
- `org.postgresql:postgresql` — 42.7.15 observed.
- `org.mariadb.jdbc:mariadb-java-client` — 4.0.0 observed.

Version selection and compatibility testing are part of Milestone 2, not this assessment.

---

## 3. Per-connector assessment

### 3.1 Microsoft SQL Server

**Driver:** Microsoft JDBC Driver for SQL Server (`mssql-jdbc`), MIT license.

**Typical URL:**

```text
jdbc:sqlserver://<host>:1433;databaseName=<db>;encrypt=true;trustServerCertificate=false
```

**Strengths:**

- Mature, pure-Java driver.
- Strong `DatabaseMetaData` support for catalogs, schemas, tables, views, columns, primary keys, foreign keys, and indexes.
- Good batch and streaming behavior.
- TLS and certificate validation options.
- `datetimeoffset`, `uniqueidentifier`, `varbinary`, JSON stored as `nvarchar`, and XML types are accessible through JDBC.
- Testcontainers support is mature.

**Caveats:**

- Integrated Windows authentication (`integratedSecurity=true`) requires the matching `mssql-jdbc_auth-<version>-x64.dll` on `java.library.path`. This is a native DLL, not pure Java. It must be installed from a trusted, version-pinned source and never loaded from an untrusted user-writable path.
- Microsoft Entra ID authentication requires additional driver dependencies and tenant/application configuration.
- Kerberos requires a correctly configured `krb5.conf`, SPN, and ticket cache. This is an enterprise integration project of its own.
- Default certificate trust must not be disabled silently. `trustServerCertificate=true` should be an explicit, warned option.
- Case sensitivity and collation affect identifier handling and comparisons.
- The driver's `sendStringParametersAsUnicode` and date/time behavior should be tested against the target schema.

**Verdict:** feasible; prioritize SQL authentication and TLS first. Add Entra ID/Kerberos as a separately tested adapter only if the customer requires it.

### 3.2 Snowflake

**Driver:** Snowflake JDBC (`snowflake-jdbc`), Apache-2.0.

**Typical URL:**

```text
jdbc:snowflake://<account>.snowflakecomputing.com/?db=<db>&schema=<schema>&warehouse=<wh>&role=<role>
```

**Strengths:**

- Standard JDBC API with a large feature set.
- Key-pair authentication and password authentication.
- `DatabaseMetaData` plus rich `INFORMATION_SCHEMA`.
- Query result formats and chunked results.
- TLS by default.
- Strong fit for a read-only source or a bulk export target.

**Caveats:**

- The driver has a large transitive dependency footprint. It should not be shaded into the core JAR; install it in a connector-specific `lib` directory.
- A warehouse, database, schema, and role must be selected; otherwise queries fail or use an unintended context.
- Role-based metadata visibility means the schema browser shows only what the role can see.
- Identifier case semantics differ from the other databases. Unquoted identifiers are usually uppercase; quoted identifiers are case-sensitive. The browser must display the exact identifier and generated SQL must quote consistently.
- Snowflake `VARIANT`, `ARRAY`, and `OBJECT` values are not simple JDBC scalars. Decide whether to serialize them as JSON strings and document the loss of structure.
- Automatic retries and query timeouts must be coordinated with the migration retry policy to avoid double-retrying a remote job.
- The driver's result-format and chunk settings can materially affect performance; these belong in a validated advanced profile, not guesswork.
- A live Snowflake account is required for true end-to-end testing. Contract tests can mock metadata, but they cannot prove warehouse behavior.

**Verdict:** feasible with an explicit connector profile and a live integration-test gate.

### 3.3 MySQL

**Driver options:**

1. **Oracle MySQL Connector/J** — `com.mysql:mysql-connector-j`.
2. **MariaDB Connector/J** — `org.mariadb.jdbc:mariadb-java-client`.

**Typical URL:**

```text
jdbc:mysql://<host>:3306/<db>?useSSL=true&requireSSL=true&serverTimezone=UTC&useCursorFetch=true
```

**Strengths:**

- Mature drivers.
- Good metadata.
- Testcontainers support is mature.
- Streaming reads are available with cursor fetch and autocommit disabled.
- `ON DUPLICATE KEY UPDATE` is useful for idempotent destination writes, but it is MySQL-specific and must sit behind a dialect method.

**Caveats:**

- **Licensing:** MySQL Connector/J is GPLv2 with a FOSS exception. Redistributing it inside a commercial product without an Oracle commercial license is a legal risk. Do not bundle it by default unless counsel approves.
- **Preferred alternative:** MariaDB Connector/J is LGPL 2.1 and speaks the MySQL protocol. Validate it against the customer's MySQL version and authentication plugin (for example `caching_sha2_password`).
- TLS configuration and certificate trust are frequently weak in existing MySQL estates. Do not default to `useSSL=false`.
- `serverTimezone`, `zeroDateTimeBehavior`, and `useLegacyDatetimeCode` can change date/time results. Set these explicitly.
- Identifier quoting uses backticks; `ANSI_QUOTES` changes behavior.
- Large `OFFSET` pagination is slow. Use keyset pagination where a stable key exists.
- `SELECT ... FOR UPDATE` and isolation behavior depend on the storage engine.

**Verdict:** technically feasible; licensing is the gating decision. Recommend MariaDB Connector/J for redistribution, or a "bring your own driver" model for Oracle MySQL Connector/J.

### 3.4 PostgreSQL

**Driver:** PostgreSQL JDBC (`org.postgresql:postgresql`), BSD-2-Clause.

**Typical URL:**

```text
jdbc:postgresql://<host>:5432/<db>?sslmode=verify-full
```

**Strengths:**

- Very mature JDBC driver.
- Excellent metadata, including schemas, views, materialized views, foreign keys, and indexes.
- Server-side cursors with `fetchSize` when autocommit is off.
- Strong TLS options.
- Testcontainers support is mature.
- `ON CONFLICT ... DO UPDATE` enables idempotent upserts.
- `jsonb`, arrays, and custom types need explicit handling but are well documented.

**Caveats:**

- Schema search path affects unqualified names; always qualify or set it explicitly.
- `fetchSize` only streams inside a transaction; the existing `DatabaseContext` already disables autocommit, which helps, but the new layer must not accidentally re-enable it.
- `bytea`, `jsonb`, arrays, and enum types need deliberate converters.
- Identifier folding to lowercase and quoted-identifier behavior must match the browser/editor.
- Connection pool and statement cache tuning affect large exports.

**Verdict:** feasible; lowest-risk connector.

---

## 4. Extensible JDBC connector architecture

### 4.1 Design goals

- One connector contract, four first-class dialects.
- Add a new database without changing the migration engine.
- Keep vendor drivers outside the core classpath.
- Keep connection profiles testable without a UI.
- Force all SQL through a controlled execution path.
- Make metadata and type conversion explicitly vendor-aware.

### 4.2 Proposed SPI

```text
ConnectionProfile
  id, displayName, dialectId, host, port, database, schema,
  properties, secretRef, sslMode, connectTimeout, queryTimeout, poolSettings

DriverProvider
  id(), driverClassName(), driverJarCoordinates(), supports(profile)
  createDataSource(profile, SecretResolver) -> DataSource
  validateEnvironment() -> ValidationResult

JdbcDialect
  id(), displayName()
  buildUrl(profile)
  quoteIdentifier(String)
  qualify(schema, table)
  metadataQueries()
  explainPrefix()
  limitClause()
  keysetPredicate(columns)
  typeMapper()
  classifyError(SQLException)
  supportsReadOnlyConnection()
  validateQuery(String)

JdbcConnectionManager
  test(profile) -> TestResult
  borrow(profile) -> ManagedConnection
  close(profileId)
  health(profileId)

SchemaBrowser
  listCatalogs/schemas/tables/views/columns/keys/indexes

QueryService
  preview(profile, sql, params, maxRows, timeout)
  explain(profile, sql)
  cancel(queryHandle)

RowStream
  nextBatch(maxRows) -> List<Row>
  checkpoint() -> CursorCheckpoint

BatchWriter
  writeBatch(rows, idempotencyKey) -> WriteResult
```

### 4.3 Reuse of DBCP2

Use Apache Commons DBCP2, already present in the product, rather than introducing a second pool implementation. The connector layer will:

- construct a `BasicDataSource` per connection profile,
- set validation query and validation interval,
- cap max total/idle connections,
- set query timeout defaults,
- close pools deterministically on profile deletion and JVM shutdown.

This minimizes dependency and behavioral divergence from classic.

### 4.4 Driver loading and classpath

Recommended layout:

```text
C:\Program Files\DL2\DataLoader\
  app\
    dataloader-67.0.0.jar
    dl2-*.jar
  drivers\
    sqlserver\<approved-version>\mssql-jdbc.jar
    postgresql\<approved-version>\postgresql.jar
    snowflake\<approved-version>\snowflake-jdbc.jar
    mysql\<approved-version>\mariadb-java-client.jar
  runtime\jre-17\
```

- Shared drivers live in the read-only installation.
- Per-user drivers, if permitted, live under `%LOCALAPPDATA%\DL2\DataLoader\drivers` and are added only to that user's process classpath.
- Driver JARs must be validated against an approved checksum manifest before loading.
- Do not allow a project file to point at an arbitrary JAR path.
- Do not shade vendor drivers into the DL2 core JAR.

### 4.5 Connection profiles and secrets

- A profile stores non-secret connection data and a **secret reference**, not a plaintext password.
- Secrets are stored with Windows DPAPI (`CurrentUser`) in a per-user secret store, or resolved from Windows Credential Manager.
- For classic compatibility, existing encrypted values remain readable through the existing AES key file.
- Generated temporary `database-conf.xml` files must either use `EncryptedDataSource` or be created in a protected session directory with restrictive ACLs and deleted after use.
- Connection strings and passwords must never appear in logs, audit events, or support bundles.
- JDBC URL properties must be allow-listed to prevent a profile from injecting dangerous driver properties.

### 4.6 Schema browser

Metadata sources:

1. `DatabaseMetaData` for portability.
2. Dialect-specific fallback queries when the driver returns incomplete data.
3. Permission-aware empty states: "no objects visible to this role" is different from "connection failed".

Browser capabilities:

- catalogs/databases → schemas → tables/views → columns.
- column type, size, precision, nullability, default.
- primary keys, foreign keys, indexes.
- row-count preview only on demand, with a warning.
- filtering and search.
- refresh and cancel.
- no automatic full-table scans.

Dialect notes:

- SQL Server: database = catalog; schema = `dbo` or custom.
- Snowflake: database, schema, warehouse, role context.
- MySQL: catalog/database semantics vary with `databaseTerm`.
- PostgreSQL: database + schema; include materialized views.

### 4.7 SQL query editor

Safety baseline:

- Editor is **read-only by default**.
- Only a single `SELECT`/`WITH` statement is accepted in preview mode.
- `INSERT`, `UPDATE`, `DELETE`, `MERGE`, DDL, stored-procedure calls, and multiple statements are blocked or require an explicit migration-task context.
- Statement timeout and max row count are mandatory.
- Cancel must call `Statement.cancel()` and close the handle.
- Results are paged, not fully materialized.
- Query history stores SQL text but redacts literal secrets only with a documented heuristic; prefer parameterization.
- Explain/plan support is dialect-specific and best-effort.
- Connection is set read-only where the driver supports it; this is defense in depth, not the only guard.

### 4.8 Type mapping

The connector must define explicit mappings for:

| Category | Examples | Handling |
|---|---|---|
| Integer/decimal | `int`, `bigint`, `numeric`, `number` | BigDecimal-preserving conversion. |
| Boolean | `bit`, `boolean` | Existing boolean converter where compatible. |
| Date/time | `date`, `time`, `timestamp`, `timestamptz`, `datetimeoffset` | Preserve timezone semantics; never silently apply host timezone. |
| Text | `varchar`, `nvarchar`, `text`, `clob` | Bounded streaming; no unbounded memory. |
| Binary | `varbinary`, `bytea`, `binary` | Base64 or destination-specific; explicit policy. |
| JSON/semi-structured | `json`, `jsonb`, Snowflake `VARIANT` | Serialize to JSON string or map; document. |
| UUID | `uniqueidentifier`, `uuid` | String conversion with validation. |
| Arrays | PostgreSQL arrays | Dialect-specific; optional in v1. |

### 4.9 Error classification

Map vendor SQL states and error codes into:

- `AUTHENTICATION`
- `AUTHORIZATION`
- `CONNECTION`
- `TIMEOUT`
- `TRANSIENT`
- `CONSTRAINT`
- `DATA_CONVERSION`
- `SYNTAX`
- `RESOURCE`
- `UNKNOWN`

The retry policy consumes this classification. It must not retry syntax, constraint, or data-conversion errors.

---

## 5. Testing feasibility

| Database | Unit/contract | Integration | Production validation |
|---|---|---|---|
| PostgreSQL | H2 is insufficient for dialect behavior; use mocks for units | Testcontainers PostgreSQL | Customer-like schema and volume |
| MySQL | Mocks + SQL generation tests | Testcontainers MySQL/MariaDB | Target version/auth plugin |
| SQL Server | Mocks + SQL generation tests | Testcontainers SQL Server | TLS, collation, integrated auth if required |
| Snowflake | Mock metadata and error mapping | Opt-in live Snowflake account | Warehouse/role, key-pair auth, volume |

Testcontainers requires Docker or a remote Docker endpoint on the build/VM host. If Docker is unavailable, use dedicated test databases with a CI-only profile; do not fake vendor integration tests with H2 alone.

---

## 6. Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| MySQL driver license | Cannot redistribute legally | Legal review; MariaDB LGPL driver or BYO driver. |
| Native SQL Server auth DLL | Deployment/architecture mismatch | Separate optional auth pack; checksum; architecture check. |
| Snowflake driver footprint/conflicts | Classpath conflicts, slow startup | Connector-specific driver directory; no shading. |
| Driver CVEs | Security exposure | Pinned versions, checksum manifest, dependency scanning, update procedure. |
| Identifier/case errors | Failed queries or wrong objects | Dialect quoting and metadata integration tests. |
| Query timeouts not enforced | Hung sessions | Mandatory statement timeout and cancellation. |
| Result sets too large | Memory pressure | Keyset pagination and bounded batches. |
| Credentials in generated files | Secret exposure | Session-protected temp files, DPAPI, redaction. |
| Windows Server unsupported | Support risk | Validation gate and formal risk acceptance. |

---

## 7. Recommendation

Proceed to Milestone 2 with:

1. A connector SPI and four dialects.
2. DBCP2 pooling and a profile/secret model.
3. A read-only schema browser and query editor.
4. A streaming row reader with keyset pagination.
5. Testcontainers for PostgreSQL, MySQL/MariaDB, and SQL Server.
6. An opt-in Snowflake live test profile.
7. Legal approval for the MySQL driver distribution decision.
8. No changes to the existing DAO until the compatibility adapter proves insufficient.

This gives DL2 a vendor-neutral data layer that reuses the existing JDBC philosophy without inheriting the DAO's fixed-query and non-resumable limitations.
