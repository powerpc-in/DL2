# 15 â€” R3 Live Acceptance: OAuth Database-to-Salesforce

**Status:** Live Developer Edition migration passed  
**Date:** 2026-12-09  
**Org:** `PowerPC-DevOrg` (`pulkit@conamtechnologies.com`, `00D28000001J656EAC`)  
**Endpoint:** `https://login.salesforce.com`

---

## 1. Authentication

DL2 now supports:

```text
--auth password
--auth oauth
```

OAuth mode uses the upstream Data Loader v67 implementation only:

- `OAuthFlowHandler`
- `OAuthServerFlow`
- `OAuthBrowserListener`
- `ProcessRunner.handleOAuthLogin()`

Generated `process-conf.xml` omits `sfdc.password` and
`process.encryptionKeyFile`, and configures:

```text
sfdc.oauth.environment=Production
sfdc.endpoint.Production=https://login.salesforce.com
sfdc.oauth.useExternalClientApp=false
sfdc.oauth.Production.partner.clientid=DataLoaderPartnerUI/
sfdc.oauth.pkce.port=7171
```

The built-in `DataLoaderPartnerUI/` client was accepted by the Developer Edition
org. No External Client App was created.

### Live OAuth result

```text
OAuth callback server started on localhost:7171
Authorization code received successfully
OAuth tokens obtained successfully using Connected App
WebServer with PKCE flow completed successfully
Login succeeded using API 64.0, session API version 67.0
```

A read-only `extract` run through `ProcessRunner` completed successfully before
any upsert. OAuth is interactive and is not headless.

### Browser-launch caveat

The upstream `URLUtil.openURL` call did not visibly open a browser in this
environment. The flow itself was healthy: the local callback server was
listening. Opening the generated authorization URL with the Windows default
browser allowed the callback to complete. DL2 should keep the official flow
and document this local-desktop requirement; do not build a parallel OAuth
engine.

---

## 2. Migration result

Database: MariaDB 11.4.5, `dl2_demo.dl2_migration_test`  
Target: `DL2_Migration_Test__c`  
External ID: `External_ID__c`

### Initial upsert

3 source rows, 3 successful upserts, 0 errors.

| External ID | Salesforce ID | Name | Amount | Active |
|---|---|---|---|---|
| DL2-R3-001 | a0VNS00000hXhkf2AC | DL2 R3 One | 1250.50 | true |
| DL2-R3-002 | a0VNS00000hXhkg2AC | DL2 R3 Two | 875.25 | false |
| DL2-R3-003 | a0VNS00000hXhkh2AC | DL2 R3 Three | 430.00 | true |

Verified independently with:

```powershell
sf data query --target-org PowerPC-DevOrg `
  --query "SELECT Id, Name, External_ID__c, Test_Name__c, Test_Amount__c, Test_Active__c FROM DL2_Migration_Test__c ORDER BY External_ID__c"
```

### Idempotency

Same three rows, same external IDs: **3 successful upserts, 0 errors**, total
still **3**, IDs unchanged, no duplicates. Success file status was
`Item Updated`.

### Update

Changed `DL2-R3-002` in MariaDB to:

```text
name = DL2 R3 Two Updated
test_name = Beta Updated
test_amount = 999.99
```

Result: **3 successful upserts, 0 errors**. The existing Salesforce record
`a0VNS00000hXhkg2AC` was updated in place with the new values.

### Rejected record

Added `DL2-R3-BAD3` with an out-of-range currency value:

```text
999999999999999999999999999999.99
```

Result: **3 successful upserts, 1 error**. Salesforce returned:

```text
NUMBER_OUTSIDE_VALID_RANGE
Test Amount: value outside of valid range on numeric field:
999999999999999999999999999999.99
```

The valid rows were still processed. The bad source row was removed afterward;
the final Salesforce total is **3**.

Two earlier invalid-row attempts were not rejected by Data Loader: a NULL
checkbox converted to `false`, and an overlong Name was truncated to 80
characters. Those test records were deleted immediately. The final rejected
record uses a value Salesforce actually rejects.

---

## 3. Output files

Success and error files are generated under each runâ€™s `status` directory.
Sanitized copies are committed under:

- [initial-success.csv](../artifacts/verification/r3-live/initial-success.csv)
- [initial-error.csv](../artifacts/verification/r3-live/initial-error.csv)
- [idempotent-success.csv](../artifacts/verification/r3-live/idempotent-success.csv)
- [idempotent-error.csv](../artifacts/verification/r3-live/idempotent-error.csv)
- [updated-success.csv](../artifacts/verification/r3-live/updated-success.csv)
- [updated-error.csv](../artifacts/verification/r3-live/updated-error.csv)
- [rejected-success.csv](../artifacts/verification/r3-live/rejected-success.csv)
- [rejected-error.csv](../artifacts/verification/r3-live/rejected-error.csv)

The status property is `process.statusOutputDirectory`; the earlier
`process.outputStatusDir` key was wrong and produced no files.

---

## 4. Security

- No Salesforce password or token is in OAuth `process-conf.xml`.
- No Salesforce CLI token was read or injected.
- No access/refresh token or authorization URL was printed or committed.
- A scan of run logs and configs found no token fields.
- Generated `database-conf.xml` remains transient and is deleted after the
  child process exits.
- Run directories are sensitive because logs can include Salesforce cookie and
  OAuth-flow diagnostics; they are not committed.
- NYCT-UAT was not accessed.

---

## 5. Test counts

| Suite | Result |
|---|---|
| JDBC module | **15 tests, 0 failures, 0 errors, 1 skipped** |
| Full reactor | **30 tests, 0 failures, 0 errors, 1 skipped** |
| MariaDB integration | PASS |
| PostgreSQL integration | Skipped in final build; local server could not bind a port |
| Live OAuth authentication | PASS |
| Live Salesforce upsert | PASS |
| Idempotency | PASS |
| Update | PASS |
| Rejected record | PASS |

The skipped test is the opt-in PostgreSQL test only.

Full-build evidence: `artifacts/verification/r3-oauth-full-build.log`.

---

## 6. Remaining limitations

- OAuth is interactive; no headless mode.
- The upstream browser launch did not work automatically in this desktop
  environment; opening the generated URL manually worked. Do not print that URL
  in logs intended for sharing.
- OAuth tokens are not persisted in batch mode; each run requires interactive
  authorization.
- `database-conf.xml` contains the DB password transiently; directory ACL and
  deletion remain the controls.
- Salesforce CLI authentication is used only for independent verification, not
  by DataLoaderRunner.
- No Salesforce-to-database implementation was added.

