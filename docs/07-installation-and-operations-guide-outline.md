# 07 — Installation and Operations Guide Outline (Provisional)

**Status:** Outline and provisional runbook for approval  
**Not the final installation guide.** The production guide is a Milestone 7 deliverable and must be validated against the signed installer.

---

## 1. Document set to be delivered in Milestone 7

| Guide | Audience | Required content |
|---|---|---|
| Administrator Installation Guide | Windows administrator | Prerequisites, MSI, ACLs, JRE, drivers, shortcuts, upgrade, rollback, uninstall, logs |
| End-User Launch Guide | Business user | Classic vs Studio, sign-in, sessions, profiles, safe use, logs/support |
| Java Prerequisites Guide | Administrator | Bundled vs external JRE, version checks, updates, compatibility |
| Windows Server Multi-User Guide | Administrator | Accounts, RDP, session isolation, profile paths, disk/backup, Group Policy |
| Database Driver Guide | Administrator | Approved drivers, checksums, install paths, licensing, TLS, test procedure |
| Salesforce Authentication Guide | Administrator/user | OAuth/ECA, permissions, IP ranges, MFA, sandbox, least privilege |
| Upgrade Guide | Administrator | Pre-checks, backup, MSI upgrade, data compatibility, verification, rollback |
| Uninstallation and Rollback Guide | Administrator | Remove app, preserve/remove user data, restore previous version |
| Troubleshooting Guide | Administrator/user | Symptom → diagnosis → action → log/support bundle |

---

## 2. Target prerequisites

### 2.1 Operating system

- Windows 10 or Windows 11 x64: vendor-supported by Salesforce for Data Loader 67.
- Windows Server 2019/2022/2025 x64: **DL2 validation target; not listed as Salesforce-supported for v67.0.0.** Do not promise support until the validation gate passes and risk is accepted.
- Current Windows updates and TLS 1.2+.
- Sufficient disk for application, JRE, drivers, logs, checkpoints, and audit.
- At least 8 GB RAM recommended for concurrent sessions; size by workload.

### 2.2 Java

Preferred: a private Eclipse Temurin JRE 17 bundled under:

```text
C:\Program Files\DL2\DataLoader\runtime\jre-17\
```

Fallback: a machine-managed JRE 17+ with:

- 64-bit architecture,
- `JAVA_HOME` set correctly,
- no conflicting `java.exe` earlier on `PATH`,
- vendor-supported update policy.

Data Loader v67 requires Java 17 or later. Do not install a 32-bit JRE for a 64-bit SWT build.

### 2.3 Database drivers

- Only approved driver versions from the signed `driver-manifest.json`.
- Correct architecture (x64).
- Correct driver class and URL.
- Matching native authentication DLL for SQL Server integrated auth, if used.
- License review completed, especially for MySQL Connector/J.

### 2.4 Salesforce

- Dedicated integration user or OAuth connected/external client app.
- API access enabled.
- Permissions for the target objects/fields and Bulk API.
- MFA and IP restrictions compatible with the server's egress.
- Sandbox for validation before production.

### 2.5 Administrative access

- Local administrator for installation/upgrade/uninstall.
- Standard user for normal execution. Do not run Studio as administrator.
- Ability to set file ACLs and All Users Start Menu shortcuts.

---

## 3. Installation procedure (target behavior)

### 3.1 Interactive

1. Sign in with an administrator account.
2. Run the signed DL2 installer.
3. Accept the license.
4. Confirm the fixed installation path:
   `C:\Program Files\DL2\DataLoader\`.
5. Select the Java option:
   - install private JRE 17 (recommended), or
   - use an existing JRE 17+.
6. Select approved database drivers.
7. Install.
8. Verify:
   - application directory exists and is read-only for Users,
   - All Users Start Menu shortcuts exist,
   - no per-user config was created by the installer,
   - MSI log shows success.
9. Launch as a standard user; the first-run profile/session directories are created.

### 3.2 Silent/enterprise

Target:

```powershell
msiexec /i DL2-DataLoader-<version>.msi /qn /l*v C:\Temp\ppc-install.log `
  PRIVATEJRE=1 DRIVERS="sqlserver,postgresql,snowflake"
```

Exact property names will be fixed in Milestone 7.

### 3.3 Verification commands (design targets)

```powershell
# Application tree should be readable, not writable, by standard users
icacls "C:\Program Files\DL2\DataLoader"

# All Users Start Menu
Get-ChildItem "$env:ProgramData\Microsoft\Windows\Start Menu\Programs\DL2 Data Migration"

# Application version
Get-Content "C:\Program Files\DL2\DataLoader\VERSION"
```

Do not use these as final acceptance commands until the installer is built and signed.

---

## 4. Windows Server multi-user setup

### 4.1 Accounts

- Use standard domain/local accounts for users.
- Do not share one Windows account among people. Session isolation handles concurrency, but accountability and credential isolation require individual accounts.
- Add users to the local `Users` group only; no local administrator rights.
- Use a separate service account only for scheduled/non-interactive jobs.

### 4.2 RDP/session configuration

- Install RDP roles as required by the host design.
- Set session limits and disconnected-session timeouts deliberately; a disconnected migration session is still running.
- Do not enable "single session per user" if users need concurrent sessions.
- Ensure per-user profile disk space for logs/checkpoints.
- Configure Windows Firewall egress for Salesforce and databases.

### 4.3 First launch per user

1. User signs in.
2. Launcher creates `%LOCALAPPDATA%\DL2\DataLoader\profile\` and a session directory.
3. User configures Salesforce authentication.
4. User configures database connections.
5. User verifies both shortcuts.
6. Administrator confirms ACLs and absence of writes to `Program Files`.

### 4.4 Group Policy

- Do not redirect `%LOCALAPPDATA%` to a network share unless the design is explicitly validated; embedded databases and file locks may fail.
- Exclude DL2 state from roaming profiles.
- Allow execution of the signed launcher and Java runtime.
- Manage driver approval and JRE updates.
- Optionally deploy the MSI and a standard connection profile template.

### 4.5 Backup

- Back up `%LOCALAPPDATA%\DL2\DataLoader\profile\` per user if projects/settings are business-critical.
- Back up audit/checkpoint stores according to retention policy.
- Do not back up secrets to unsecured shares.
- Test restore before production.

---

## 5. Database driver installation

### 5.1 Administrator procedure

1. Obtain the approved driver version from the vendor.
2. Verify the SHA-256 against the signed manifest.
3. Place it under:
   `C:\Program Files\DL2\DataLoader\drivers\<dialect>\<version>\`.
4. Ensure Users have read/execute only.
5. Update the driver manifest if required.
6. Restart the application; open **Connections → Driver Status**.
7. Create a test connection.
8. Record the version in the support bundle.

### 5.2 Prohibited

- Copying an arbitrary driver into a user profile and loading it automatically.
- Loading a driver from an untrusted network share.
- Mixing 32-bit and 64-bit native libraries.
- Disabling TLS certificate validation to "make it work".
- Bundling MySQL Connector/J without license approval.

### 5.3 Driver-specific notes

**SQL Server**

- SQL authentication is the simplest initial path.
- Integrated authentication requires the matching `mssql-jdbc_auth-<version>-x64.dll` on `java.library.path`.
- Test certificate trust and collation.

**Snowflake**

- Configure account, database, schema, warehouse, role.
- Use key-pair authentication where required; do not put private keys in project files.
- Validate network egress and proxy behavior.

**MySQL**

- Prefer MariaDB Connector/J for redistribution, or let the customer supply Oracle Connector/J.
- Test `caching_sha2_password`, TLS, and timezone settings.

**PostgreSQL**

- Use `sslmode=verify-full` where possible.
- Remember `fetchSize` streaming requires autocommit off.

---

## 6. Salesforce authentication setup

### 6.1 Recommended: OAuth / External Client App

1. Create the connected app/external client app in the target org.
2. Configure callback/redirect URI and scopes.
3. Grant the integration user least-privilege access.
4. Enable Bulk API and object/field permissions.
5. Configure the app in DL2.
6. Complete browser sign-in.
7. Verify API limits and a describe call.

### 6.2 Username/password (classic compatibility)

- Supported for classic parity.
- Use an encrypted password/key file; never store plaintext.
- Do not use a personal administrator account.
- Enforce IP restrictions and MFA compatible with the client.

### 6.3 Permissions checklist

- API Enabled.
- Bulk API / Bulk API 2.0 access as applicable.
- CRUD/FLS for target objects and fields.
- Permission to run the chosen operation (insert/update/upsert/delete/hard delete).
- Access to `Describe` metadata.
- Any required duplicate/assignment rule permissions.

### 6.4 Sandbox first

Run all migrations against a sandbox with a representative schema before production. Validate:

- object/field API names,
- external ID uniqueness,
- picklist values,
- record types,
- validation rules,
- duplicate rules,
- sharing/ownership,
- Bulk API limits.

---

## 7. Upgrade procedure

### 7.1 Pre-upgrade

1. Read the release notes and compatibility matrix.
2. Back up:
   - MSI or cached installer,
   - application version,
   - per-user config and projects,
   - checkpoint/audit stores,
   - database target schema.
3. Ensure no migration is running; drain or pause scheduled jobs.
4. Validate disk space and Java/driver compatibility.
5. Stage the new MSI in a test VM.

### 7.2 Upgrade

1. Run the MSI as administrator.
2. Allow Restart Manager to close/restart idle applications.
3. Do not terminate a running migration.
4. Verify application version, shortcuts, ACLs, driver manifest, and JRE.
5. Launch classic and Studio as a standard user.
6. Run a smoke migration in a sandbox.

### 7.3 Rollback

1. Stop all DL2 processes.
2. Uninstall the new version or run the MSI rollback.
3. Reinstall the previous signed MSI.
4. Restore user state only if its schema changed; otherwise preserve it.
5. Verify classic and Studio.
6. Reconcile any run that was active during upgrade.

---

## 8. Uninstallation and rollback

### 8.1 Default uninstall

- Remove application files.
- Remove All Users Start Menu shortcuts.
- Remove MSI registration.
- Preserve per-user profiles, projects, audit, and checkpoints.
- Preserve `ProgramData` defaults unless selected.

### 8.2 Full removal

Only with explicit confirmation:

- remove user profiles and state for each user,
- remove logs/audit/checkpoints,
- remove driver/runtime content,
- remove `ProgramData`.

### 8.3 Rollback after a bad release

- Use the cached previous MSI and documented rollback procedure.
- Restore checkpoint/audit stores only if the schema is backward compatible.
- Do not point a new version at a checkpoint database created by a newer schema without a migration.

---

## 9. Troubleshooting guide structure

| Symptom | First checks | Likely causes | Resolution |
|---|---|---|---|
| Application will not start | Java version, launcher log, session dir ACL | JRE missing/wrong arch, config not writable, SWT mismatch | Install JRE 17 x64, fix profile ACL, use launcher |
| "Config not writable" | `salesforce.config.dir`, ACL | Launcher not used; config still under Program Files | Launch from DL2 shortcut; repair profile |
| Blank/broken UI | SWT native library, display/theme | Wrong SWT artifact, remote session graphics | Use supported OS/theme; collect logs |
| Login fails | Endpoint, proxy, MFA, IP range | Network/firewall, wrong org, expired credentials | Test with browser, check proxy, re-auth |
| Bulk API errors | Job ID, API limits, permissions | 429/5xx, field permissions, batch size | Check audit/job, reduce batch, retry |
| Database connection fails | Driver status, URL, TLS, DNS | Missing driver, wrong classpath, cert, auth | Install approved driver, fix TLS, test |
| Query timeout | Statement timeout, warehouse, indexes | Long-running query, resource limits | Tune query, increase timeout, cancel |
| Migration stuck | Run lock, session PID, job status | Crashed owner, Bulk job pending | Reconcile run, release lock, resume |
| Duplicate rows | Checkpoint/key strategy | Non-idempotent insert replay | Use upsert/external ID, clean duplicates |
| Session collision | Session path, profile ACL | Launcher bypassed; shared config | Launch via launcher; inspect paths |
| Installer fails | MSI log, disk, permissions | Existing process, ACL, JRE | Stop processes, free space, repair |
| Access denied to user data | ACL/owner | Profile copied from another user | Restore correct owner; recreate profile |

### 9.1 Log and support bundle locations

Design target:

```text
%LOCALAPPDATA%\DL2\DataLoader\profile\logs\<session-id>\
%LOCALAPPDATA%\DL2\DataLoader\profile\state\audit\
%TEMP%\...                              (session-only, ephemeral)
C:\ProgramData\DL2\DataLoader\install.log
```

Support bundle must include:

- app/OS/JRE/driver versions,
- session manifest,
- redacted config,
- relevant logs,
- audit excerpts,
- run ID/job IDs,
- checksums.

It must never include passwords, tokens, decrypted secrets, or full data rows.

---

## 10. Security operations

- Run as a standard user.
- Keep the application tree read-only.
- Patch Java, drivers, and Windows.
- Use TLS certificate validation.
- Rotate Salesforce and database credentials.
- Restrict log/audit access to the owning user and administrators.
- Review audit logs for destructive operations.
- Remove inactive users' profile data per retention policy.
- Sign and verify releases; maintain an SBOM.

---

## 11. Acceptance checklist for the final guide

- [ ] Every command and path verified on a clean Windows VM.
- [ ] Screenshots match the signed release.
- [ ] Standard-user and administrator procedures separated.
- [ ] Windows Server caveat stated accurately.
- [ ] Java and driver prerequisites complete.
- [ ] Salesforce auth and permissions complete.
- [ ] Upgrade and rollback tested.
- [ ] Uninstall data-retention behavior explicit.
- [ ] Troubleshooting covers the top failure modes.
- [ ] No secrets or customer data in examples.
- [ ] Reviewed by an administrator and an end user.
