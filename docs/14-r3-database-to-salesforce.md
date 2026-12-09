# 14 — R3: Database-to-Salesforce Execution

**Status:** OAuth live acceptance completed; see [15 — R3 live OAuth acceptance](15-r3-live-acceptance.md)  
**Live Salesforce success:** **PASS — 3 upserted, 3 idempotent updates, 1 rejected row**  
**Date:** 2026-12-08

---

## 1. Starting point

- Repository: `powerpc-in/DL2` (public)
- Starting main: `2b133a5e80ac743a33c353ae53e16886039d3fd3`
- R2 provided shared JDBC SELECT support for PostgreSQL, Snowflake, SQL Server and MySQL-compatible databases.
- R2 generated `database-conf.xml` and a placeholder `process-conf.xml`; it did not execute a migration.

---

## 2. Salesforce credential handling

### Implemented

`SalesforceCredentials` reuses the official Data Loader `EncryptionAesUtil`.

Inputs:

| Value | Source |
|---|---|
| Salesforce username | `--sfdc-username` or `DL2_SFDC_USERNAME` |
| Salesforce password | `DL2_SFDC_PASSWORD` (or `--sfdc-password-env <name>`) |
| Security token (if required) | `DL2_SFDC_SECURITY_TOKEN` (or `--sfdc-security-token-env <name>`) |
| Key file | `--sfdc-key-file` or `DL2_SFDC_KEY_FILE`; default `%USERPROFILE%\.dataloader\dataLoader.key` |

Behavior:

1. The password is read from an environment variable, never a command-line argument.
2. The key file is created if it does not exist, using the official Data Loader key format.
3. If `DL2_SFDC_SECURITY_TOKEN` is set, it is appended to the password exactly as the Data Loader/Partner API expects. It is required only when the login IP is not trusted.
4. The password (and token, when supplied) is encrypted with `EncryptionAesUtil.encryptMsg`.
5. `process-conf.xml` receives the encrypted value and `process.encryptionKeyFile`.
6. The plaintext password/token is not written to any generated file or log.
7. The generated `database-conf.xml`, which contains the database password because the upstream `BasicDataSource` requires it, is deleted after the child Data Loader process exits.

Unit test `SalesforceCredentialsTest` verifies encryption, key creation, security-token composition, and decryption through the official utility. The test password is not committed.

### Remaining limitation

`database-conf.xml` necessarily contains the database password while the child runs. It is placed in a per-run directory and deleted in a `finally` block. The directory ACL should be restricted by the operator.

---

## 3. Execution path

Command:

```text
DatabaseToSalesforceCommand
  --dialect mysql
  --url jdbc:mariadb://127.0.0.1:3307/dl2_demo?useSsl=false
  --db-user dl2
  --query "select id, external_id, name, annual_revenue, active from accounts order by id"
  --entity Account
  --operation upsert
  --external-id-field External_Id__c
  --sfdc-username integration@example.com
  --mapping-file accountUpsert.sdl
  --work-dir <run-dir>
```

Flow:

1. Read database password from `DL2_DB_PASSWORD`.
2. Test the JDBC connection.
3. Discover result columns through JDBC metadata.
4. Generate `database-conf.xml` in the run directory.
5. Read/validate through the existing `DatabaseReader` to confirm the source query.
6. Encrypt the Salesforce password with the official key file.
7. Generate `process-conf.xml` with:
   - `process.operation`
   - `sfdc.entity`
   - `sfdc.username`
   - encrypted `sfdc.password`
   - `process.encryptionKeyFile`
   - `sfdc.externalIdField`
   - optional `process.mappingFile`
   - `dataAccess.type=databaseRead`
   - `dataAccess.name=dl2Source`
   - `process.outputStatusDir`
8. Launch the existing `com.salesforce.dataloader.process.DataLoaderRunner` in a child JVM with:
   - `salesforce.config.dir=<run-dir>`
   - `process.name=dl2DbToSalesforce`
   - `run.mode=batch`
9. Wait for the child and return its exit code.
10. Delete the temporary `database-conf.xml`.
11. Keep the run directory with `process-conf.xml`, logs, last-run state, and whatever success/error files Data Loader produced.

The child uses the normal `ProcessRunner` path, so mapping, field conversion, batching, upsert, success files, error files, and rejected-record handling are the original Data Loader behavior. No new migration engine was added.

---

## 4. Actual execution evidence

A real MySQL-compatible source was used:

- MariaDB Server 11.4.5
- `dl2_demo.accounts`, 3 rows
- MariaDB Connector/J 3.5.11

The command was run with deliberately invalid Salesforce credentials and an explicit endpoint:

```text
Database connection successful: MariaDB 11.4.5-MariaDB (749 ms)
Data Loader config directory: ...\r3-endpoint-check
Launching existing Data Loader databaseRead process...
Salesforce Data Loader banner
Loaded DynaBean dl2DbToSalesforce from process-conf.xml
Salesforce login attempted as dummy@example.com
Data Loader exit code: 3
```

This proves:

- the database source worked,
- the generated `database-conf.xml` was accepted,
- the generated `process-conf.xml` was loaded,
- the existing `ProcessRunner` / `DataLoaderRunner` path was entered,
- the only failure was Salesforce authentication.

It does **not** prove a live upsert. No real Salesforce credentials were available. No records were created or updated in Salesforce, and no success/error file can be called a successful migration result.

`database-conf.xml` was deleted after the child exited; only the encrypted process config and logs remained.

---

## 5. Test results

| Suite | Result |
|---|---|
| JDBC module | **13 tests, 0 failures, 0 errors, 0 skipped** |
| Full reactor | **28 tests, 0 failures, 0 errors, 0 skipped** |
| PostgreSQL integration | PASS |
| MariaDB/MySQL integration | PASS |
| Credential encryption/decryption | PASS |
| Process config generation | PASS |
| Live Salesforce operation | **NOT TESTED** |
| GitHub Actions (header `a7d0369`) | **SUCCESS** — 28 tests, 2 live DB tests skipped |

CI: [run 48081207480](https://github.com/powerpc-in/DL2/actions/runs/48081207480)

Evidence files:

- `artifacts/verification/r3-execution.txt`
- `artifacts/verification/r3-full-build.log`
- `artifacts/verification/r3-jdbc-tests.log`
- `artifacts/verification/r3-ci.txt`

---

## 6. Salesforce-to-database assessment

The existing Data Loader already supports this direction:

```text
process.operation=extract
dataAccess.type=databaseWrite
dataAccess.name=<DatabaseWriter config bean>
```

`DatabaseWriter` and `DatabaseContext` handle inserts, updates, deletes, batch commits, named parameters, and rollback on batch failure. `ProcessRunner` handles the Salesforce extraction and mapping. No separate export engine is needed.

Minimum changes to make it usable from DL2:

1. Generate a `databaseWrite` process config with a target `SqlConfig`, mapping, and output status directory.
2. Add a CLI command analogous to `DatabaseToSalesforceCommand` but with Salesforce as source and JDBC as destination.
3. Validate with a sandbox and a real database, including batch/commit behavior and rejected rows.
4. Decide how target connection credentials are protected; the same transient `database-conf.xml` approach can be used initially.

Not implemented in R3.

---

## 7. Known limitations

- No live Salesforce validation.
- Salesforce password is environment-supplied; no OS credential-store integration yet.
- `database-conf.xml` contains the DB password temporarily; directory ACL and deletion are the controls.
- `--prepare-only` is present for diagnostics but leaves generated configs; it is not a production path.
- Data Loader batch endpoint selection uses the generated `sfdc.oauth.environment` / `sfdc.endpoint.<Environment>` entries. Verify sandbox behavior with real credentials.
- Mapping file is optional at the CLI level, but a real upsert normally needs a mapping and a valid external ID.
- No automatic cleanup of the run directory; logs and encrypted process config are retained for diagnosis.
- No Salesforce-to-database CLI yet.

---

## 8. Next step

Provide a dedicated Salesforce sandbox user with permission to upsert a test object. Then run the same command with:

- encrypted password generated from the sandbox password,
- a minimal mapping,
- a test external ID field,
- a 3-row dataset,
- a second identical run to prove idempotency.

Only after that should the milestone claim end-to-end migration success.
