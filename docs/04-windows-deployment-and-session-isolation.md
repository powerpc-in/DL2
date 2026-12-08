# 04 — Windows Machine-Wide Deployment and Multi-Session Isolation Design

**Status:** Design for approval  
**Target:** One machine-wide installation, multiple Windows users, multiple RDP sessions, multiple independent JVMs.

---

## 1. Why the original installer cannot be used unchanged

The v67.0.0 installer is a **per-user** installer:

- Default install root: `%USERPROFILE%\dataloader\v<version>`.
- Interactive prompt for installation folder.
- Creates desktop and Start Menu shortcuts in the current user's profile (`Preferences.userRoot()`, `%APPDATA%`).
- Copies application files into the user's chosen directory.
- Does not create a machine-wide installation, common Start Menu entry, or shared read-only ACL.

Evidence:

- `USERHOME` and default install path: [Installer.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/install/Installer.java#L53), [Installer.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/install/Installer.java#L157)
- Start Menu via current-user registry/`%APPDATA%`: [Installer.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/install/Installer.java#L379)
- Desktop shortcut in current user's desktop: [Installer.java](../upstream/dataloader-67.0.0/src/main/java/com/salesforce/dataloader/install/Installer.java#L336)

In addition, the runtime defaults to a writable `configs` directory next to the JAR and a sibling `status` directory. A machine-wide installation under `C:\Program Files` would violate both the Windows application-data model and the product requirement of no writes to the installation directory.

**Therefore:** build a dedicated DL2 per-machine installer and a session-aware launcher. Do not adapt the Salesforce interactive installer into the production installation mechanism.

---

## 2. Target directory model

### 2.1 Shared, read-only installation

```text
C:\Program Files\DL2\DataLoader\
  launcher\
    ppc-launcher.exe
    ppc-launcher.ini
  app\
    dataloader-67.0.0.jar
    dl2-common.jar
    dl2-jdbc.jar
    dl2-salesforce.jar
    dl2-migration.jar
    dl2-studio.jar
  drivers\
    sqlserver\<version>\...
    postgresql\<version>\...
    snowflake\<version>\...
    mysql\<version>\...
  runtime\
    jre-17\...
  defaults\
    config.properties
    log4j2.properties
    database-conf.xml
    process-conf.xml
    mappings\
  docs\
    ...
  VERSION
```

ACL:

| Principal | Rights |
|---|---|
| `BUILTIN\Users` | Read & execute, list folder, read |
| `BUILTIN\Administrators` | Full control |
| `NT AUTHORITY\SYSTEM` | Full control |
| `CREATOR OWNER` | None |

Rules:

- No `Modify`, `Write`, `Create files`, or `Create folders` for standard users anywhere under the installation root.
- No user-writable subdirectory under the installation root.
- Driver JARs are read-only and checksum-verified.
- The installation root is owned by `Administrators`/`SYSTEM`, not by an interactive user.
- MSI repair/upgrade runs elevated; normal execution never elevates.

### 2.2 Machine-wide defaults (no secrets)

```text
C:\ProgramData\DL2\DataLoader\
  defaults\
  licenses\
  driver-manifest.json
  install.log
```

ACL: Users read/execute; Administrators/SYSTEM full control. No runtime writes by standard users.

### 2.2.1 Controlled shared workspace

```text
C:\ProgramData\DL2\DataLoader\Shared\
  projects\
  connections\
  mappings\
  templates\
  catalog\
  locks\
  audit\
  quarantine\
```

- Read access is granted to the DL2 shared-readers security group.
- Write access is limited to the DL2 shared-authors group on content folders.
- Administrators and SYSTEM retain full control.
- `BUILTIN\Users` and `Everyone` have no access; the implementation fails closed if the ACL is too permissive.
- Credentials are never stored in shared projects or shared connection definitions. Shared connections reference a per-user credential that is resolved from the executing user's protected secret store.
- Project locking, immutable revisions, conflict handling, and shared audit are specified in doc 09.
- No cloud service, database server, or network share is required for single-machine sharing.

### 2.3 Per-user persistent state

```text
%LOCALAPPDATA%\DL2\DataLoader\
  profile\
    config\
      config.properties
      database-conf.xml
      process-conf.xml
      mappings\
      log4j2.properties
    security\
      dataLoader.key
      secrets.db                (DPAPI-protected, new Studio secrets)
    settings\
      studio-preferences.json
    logs\
      <session-id>\
    state\
      audit\
      checkpoints\
  sessions\
    <session-id>\
      config\
      status\
      state\
      tmp\
      logs\
      session.lock
  archives\
    <session-id>\...
```

ACL on the per-user tree:

| Principal | Rights |
|---|---|
| The owning user SID | Full control |
| `NT AUTHORITY\SYSTEM` | Full control |
| `BUILTIN\Administrators` | Full control |
| `BUILTIN\Users` | No access |
| `Everyone` | No access |

Inheritance from `%LOCALAPPDATA%` may be preserved only if the resulting effective ACL remains owner-only. The installer/launcher should explicitly verify access rather than assume profile defaults.

**Why `%LOCALAPPDATA%` instead of `%APPDATA%`:** configuration contains machine-bound encrypted credentials, session state, and potentially large checkpoints. Roaming these files can create duplicate sessions and stale locks across machines. Use local per-user storage. If centralized settings are required later, use an explicit enterprise policy channel, not roaming profiles.

### 2.4 Session identity

A session directory name is:

```text
s<windows-session-id>-p<process-id>-<random-guid>
```

Examples:

```text
s2-p18432-5f6f2a2c-81a1-4fd8-a6e6-2f1a7d04a111
s7-p9032-2a1eab44-6c5b-4e4e-a7ef-8fbfb2bb0a72
```

Components:

| Component | Source | Why |
|---|---|---|
| Windows session ID | `ProcessIdToSessionId` / `WTSQuerySessionInformation` | Separates RDP/console sessions for the same account. |
| Process ID | OS process ID | Separates multiple JVMs in the same session. |
| Random GUID | Cryptographically random | Prevents reuse and race conditions. |
| Account SID | Windows token | Included for audit and ACL verification, not necessarily in the path. |

Do **not** use only the Windows user name or only the Windows session ID. Both can collide across time or concurrent processes.

---

## 3. Launcher contract

The launcher is a small, signed Windows executable (not a `.bat` and not a PowerShell script) with two visible shortcuts:

- **DL2 Data Loader** — classic mode.
- **DL2 Migration Studio** — new workspace.

It is invisible during normal operation and returns the child JVM's exit code.

### 3.1 Startup sequence

1. Resolve the installation root from its own executable path; reject paths outside the expected root.
2. Verify application manifest/checksums (at least the launcher, core JAR, and driver manifest) against the installed `VERSION`/manifest.
3. Determine account SID, Windows session ID, process ID, and a random GUID.
4. Create `%LOCALAPPDATA%\DL2\DataLoader\` with a protected ACL if absent.
5. Create the session directory atomically.
6. Acquire an exclusive lock on `session.lock`.
7. Seed the session config:
   - If the per-user profile does not exist, copy the installed defaults into `profile\config`.
   - Copy `profile\config` into `session\config`.
   - Generate a session-specific `log4j2.properties` and session output paths.
8. Resolve a private JRE or the approved machine JRE.
9. Build the JVM command line and environment.
10. Launch `com.salesforce.dataloader.process.DataLoaderRunner` in classic mode, or `com.dl2.migration.studio.MigrationStudioMain` in Studio mode.
11. Wait for exit.
12. On clean exit:
    - validate the child exit code,
    - merge safe user-setting changes back to the profile under a profile lock,
    - flush/rotate logs,
    - remove the session temp directory,
    - retain the session manifest and audit for the configured retention period.
13. On crash:
    - retain the session directory for recovery,
    - mark the run `CRASHED` in the audit index,
    - do not merge a partially written config,
    - print/record the recovery path.

### 3.2 JVM and environment settings

The launcher must set at least:

```text
salesforce.config.dir=<session>\config
process.statusOutputDirectory=<session>\status
process.lastRunOutputDirectory=<session>\state\lastrun
java.io.tmpdir=<session>\tmp
TMP=<session>\tmp
TEMP=<session>\tmp
log4j2.configurationFile=<session>\config\log4j2.properties
dl2.session.id=<session-id>
dl2.user.sid=<sid>
dl2.log.dir=<profile>\logs\<session-id>
dl2.install.root=<install-root>
```

Notes:

- `salesforce.config.dir` is the supported Data Loader mechanism; no source modification is needed.
- Setting `process.statusOutputDirectory` explicitly prevents the default `<config-dir>/../status` from being used accidentally.
- Setting `process.lastRunOutputDirectory` prevents last-run collisions.
- Setting `java.io.tmpdir` and `TMP`/`TEMP` prevents the default `%TEMP%\sdl.log` path and other temp collisions.
- `log4j2.configurationFile` points at the per-session config, whose `basePath` is `dl2.log.dir`; log files are durable per-user logs, not temp files.
- Do not override `user.home`; it can break unrelated libraries. The launcher instead sets `process.encryptionKeyFile` to the per-user key path.
- Pass `-XX:ErrorFile=<session>\logs\hs_err_%p.log` so JVM crash files are isolated.
- Do not put secrets on the command line; they are visible in process listings.

### 3.3 Classic launch preservation

The classic shortcut launches the same main class and the same UI. The only differences are environment/path isolation and the wrapper process. No classic wizard, menu, operation, config key, or default is changed.

The launcher must not show a new splash or console window. If the classic application relaunches itself for SWT, the child inherits the same environment and arguments.

### 3.4 Studio launch

Studio uses a separate main class. It may share the same JVM process model but must create its own SWT display/shell and must not call `LoaderWindow`. It reads Salesforce settings through the classic config adapter and stores migration state separately.

---

## 4. Per-user configuration lifecycle

### 4.1 First launch

```
install defaults  ──copy──▶  profile\config  ──copy──▶  session\config
```

- The installed defaults never contain user secrets.
- The profile config is created with owner-only ACL.
- The encryption key is created under `profile\security\dataLoader.key` by the existing encryption utility, or migrated from `%USERPROFILE%\.dataloader\dataLoader.key`.
- `process.encryptionKeyFile` is set to that exact path.

### 4.2 During a session

All writes go to `session\config`. This includes:

- classic UI setting saves,
- last-run properties,
- operation status files,
- temporary generated `database-conf.xml`,
- logs and checkpoints.

Two sessions of the same account have different session config files. They cannot overwrite each other's settings or status.

### 4.3 Merge-back on clean exit

The launcher computes a three-way difference:

```
base      = profile config snapshot at launch
session   = session config at exit
profile   = current profile (may have changed by another session)
```

Only keys changed in `session` relative to `base` are candidates.

Never merge:

- `salesforce.config.dir`
- `run.mode`
- `process.statusOutputDirectory`
- `process.outputSuccess`
- `process.outputError`
- `process.lastRunOutputDirectory`
- last-run timestamps/row counters
- session-only temp paths
- command-line-only options

Merge policy:

1. Acquire `profile\.settings.lock` exclusively.
2. Re-read the current profile.
3. For each changed, mergeable key:
   - If the profile equals the base value: apply the session value.
   - If the profile has changed to the same value: no-op.
   - If the profile has changed to a different value: record a conflict, keep the profile value, and write the session value into `profile\conflicts\<timestamp>.properties` for user review.
4. Write the merged file to a temp file in the same directory.
5. Flush and atomically replace `config.properties`.
6. Keep the previous file as `config.properties.bak-<timestamp>` (bounded retention).
7. Release the lock.

This gives deterministic conflict handling without a shared writable config file. It also avoids corrupting settings if a process crashes mid-save.

### 4.4 Crash behavior

- A crash leaves the session directory intact.
- The profile is not modified.
- The session is tagged `CRASHED` in the audit index.
- The next launch offers "Resume last migration" only for migration state, not for classic settings.
- Stale session cleanup must verify the PID is no longer alive and the age exceeds retention; it must never delete an active session.

---

## 5. Logging and diagnostics isolation

Default source behavior:

- `log4j2.properties` uses `property.basePath = ${sys:java.io.tmpdir}` and writes `${basePath}/sdl.log`.
- `LoggingUtil` looks for `log4j2.properties` or `log-conf.xml` in the config directory.

Design:

- Ship a launcher-managed `log4j2.properties` in each session.
- Set `property.basePath = ${sys:dl2.log.dir}`.
- Log path: `%LOCALAPPDATA%\DL2\DataLoader\profile\logs\<session-id>\sdl.log`.
- Rotate by size/date with bounded retention.
- Set `java.io.tmpdir` to the session temp directory so any third-party temp output is isolated.
- Debug SOAP/REST files must be written under the session or user log directory, never the install directory.
- Support bundles collect logs, session manifest, config (redacted), driver versions, and audit; they must never include decrypted secrets.

---

## 6. Credential isolation

### 6.1 Existing classic mechanism

The existing product encrypts selected properties with AES and a user key file. The default path is `%USERPROFILE%\.dataloader\dataLoader.key`.

Design:

- Keep the format for classic compatibility.
- Move/copy the key to `%LOCALAPPDATA%\DL2\DataLoader\profile\security\dataLoader.key` under owner-only ACL.
- Set `process.encryptionKeyFile` explicitly in the session config.
- Do not place the key in the installation directory or a shared location.
- Do not log decrypted values.
- Document that an administrator can read a user's profile; "credential isolation" means one standard user cannot read another's credentials, not protection from a local administrator.

### 6.2 New Studio secrets

For database passwords and other new secrets:

- Use Windows DPAPI `CurrentUser` scope, stored in `profile\security\secrets.db`.
- Bind the secret record to the connection profile ID and user SID.
- Store only ciphertext on disk.
- Clear plaintext from memory where practical; Java `String` immutability limits guaranteed wiping—document this.
- Never place database passwords in project files, logs, audit events, or generated XML in plaintext.

### 6.3 Credential migration

On first launch, offer to import:

- existing `config.properties` from a legacy per-user installation,
- existing key file from `%USERPROFILE%\.dataloader\`,
- existing mappings and database/process configuration.

Never copy a legacy config directory into the shared installation. Never copy another user's profile.

---

## 7. No-write enforcement for the installation directory

The design must be testable, not aspirational.

### 7.1 Controls

1. ACL: standard users have read/execute only.
2. Launcher always sets a writable config directory and working directory outside the install root.
3. Launcher sets `java.io.tmpdir`, `TMP`, and `TEMP`.
4. Launcher sets all status/last-run paths explicitly.
5. Launcher runs with working directory = session root, not install root.
6. Logs are configured to a per-user path.
7. No generated files are written next to the JAR.

### 7.2 Verification test

Run as a standard user:

1. Start classic and Studio.
2. Log in, open settings, perform a no-op save, run a small extract, run a small migration dry-run.
3. Take a before/after recursive hash and ACL snapshot of `C:\Program Files\DL2\DataLoader`.
4. Assert: no file content changes, no new files, no timestamp changes except access time (or disable access-time comparison).
5. Repeat for two sessions of the same user and two different users.
6. Repeat after an intentional crash.

A Windows filter/audit rule can also log write attempts to the install root during acceptance testing.

---

## 8. Concurrent-session matrix

| Scenario | Session root | Config | Status / last-run | Logs | Temp | Result |
|---|---|---|---|---|---|---|
| User A, console | A + s1 + pid + guid | A profile copy | session | A session log | session | Isolated |
| User A, second window same session | A + s1 + pid2 + guid | separate copy | session | separate log | session | Isolated |
| User A, RDP session 2 | A + s2 + pid + guid | separate copy | session | separate log | session | Isolated |
| User B, same RDP host | B profile | B profile copy | session | B log | session | Isolated by SID/ACL |
| User A, two JVMs launched by scheduler | A + non-interactive + pid + guid | separate copy | session | separate log | session | Isolated |
| Two users, same Windows session (fast user switching) | separate profiles | separate | separate | separate | separate | Isolated |

The only shared writable resource is the profile-level settings merge lock. That lock is held briefly and never covers a migration run.

---

## 9. Installer design

### 9.1 Recommended technology

A per-machine MSI built with WiX Toolset (or an equivalent enterprise MSI toolchain), wrapped by a bootstrapper if a private JRE must be installed.

Why MSI:

- machine-wide install and uninstall,
- all-users Start Menu shortcut,
- standard upgrade/rollback,
- MSI logging and repair,
- Group Policy/enterprise deployment,
- explicit ACL control.

### 9.2 Installer responsibilities

1. Require elevation and x64 Windows.
2. Validate OS build and warn if Windows Server is not a validated target.
3. Validate or install the private JRE 17.
4. Install application files under `C:\Program Files\DL2\DataLoader\`.
5. Apply explicit read/execute ACLs to the application tree.
6. Install machine defaults under `C:\ProgramData\DL2\DataLoader\`.
7. Create All Users Start Menu shortcuts:
   `%ProgramData%\Microsoft\Windows\Start Menu\Programs\DL2 Data Migration\`.
8. Register an uninstall entry and repair path.
9. Optionally add a per-user desktop shortcut at first run; do not require it.
10. Detect a legacy per-user Data Loader installation and offer migration; never delete it automatically.
11. Write an installation log and a manifest/checksum file.
12. Do not write user-specific settings during installation.

### 9.3 Shortcut targets

```text
Shortcut: DL2 Data Loader
Target:   C:\Program Files\DL2\DataLoader\launcher\ppc-launcher.exe --mode classic
Start in: %LOCALAPPDATA%\DL2\DataLoader   (resolved at launch; shortcut may omit)

Shortcut: DL2 Migration Studio
Target:   C:\Program Files\DL2\DataLoader\launcher\ppc-launcher.exe --mode studio
Start in: %LOCALAPPDATA%\DL2\DataLoader
```

Do not target `dataloader.bat` from the shortcut; that can produce a console window and makes error handling fragile.

### 9.4 Upgrade and rollback

- MSI major upgrade; preserve `ProgramData` defaults and all user profiles.
- Stop/relaunch running processes through Restart Manager where possible; never terminate a running migration silently.
- Keep the previous application version directory or MSI cached for rollback.
- Rollback must not downgrade user data formats without a compatibility check.
- Database schema changes for checkpoint/audit stores require migrations with backups.

### 9.5 Uninstall

Default:

- remove application files and All Users shortcuts,
- preserve per-user profiles, logs, audit, and projects,
- preserve `ProgramData` defaults unless explicitly selected.

Optional "remove user data" requires an explicit checkbox and a clear warning.

### 9.6 Code signing and integrity

- Sign the MSI, launcher executable, and DL2 JARs.
- Publish SHA-256 checksums and an SBOM.
- Verify driver checksums against a signed manifest.
- Use HTTPS for all downloads; do not download JREs or drivers at runtime without verification.

---

## 10. Validation plan for the deployment design

| Test | Environment | Pass criterion |
|---|---|---|
| Machine-wide install | Windows Server 2019/2022 x64, non-admin installer test | App installed under Program Files; standard user can run both shortcuts. |
| Read-only installation | Standard user; before/after hash | No writes to install root. |
| Two users concurrently | Two local accounts, simultaneous RDP | Separate configs, logs, credentials, status; no permission errors. |
| Same user, two sessions | Two RDP sessions for one account | Separate session roots; no overwrite or lock collision. |
| Same user, two processes | Two launches in one session | Separate PID/GUID roots; no config merge corruption. |
| Crash recovery | Kill JVM mid-run | Session retained; profile unchanged; recovery path reported. |
| Settings merge | Two sessions change different keys; then same key | Different keys merge; same-key conflict is logged and not silently lost. |
| Upgrade | Install v1, create data, upgrade v2 | Settings and projects preserved; rollback works. |
| Uninstall | Standard uninstall | App removed; user data preserved by default. |
| ACL audit | `icacls`/PowerShell review | No standard-user write ACEs in install tree; profile owner-only. |
| Windows Server support | Server 2019/2022/2025 as applicable | Classic and Studio launch, SWT renders, Bulk API works, installer/uninstaller pass; otherwise risk acceptance. |

---

## 11. Decisions and open points

1. **Bundled JRE** — recommended for deterministic deployment. Requires packaging a Temurin JRE and accepting its size/licensing obligations.
2. **Launcher implementation** — native C++/C# preferred over PowerShell for signing, process control, and no console window.
3. **Installer toolchain** — WiX per-machine MSI preferred; confirm enterprise deployment requirements.
4. **Windows Server validation** — must be scheduled early in Milestone 1, not deferred to Milestone 7.
5. **Profile encryption** — existing AES compatibility is required; new secrets should use DPAPI.
6. **Settings merge** — approve the conflict policy in section 4.3.

---

## 12. Conclusion

The machine-wide and multi-session requirements are achievable without modifying the classic application's code, provided the launcher fully redirects configuration, status, last-run, temp, and log paths and the installer establishes a genuinely read-only application tree.

The two non-negotiable controls are:

1. **Never let the application write into `C:\Program Files\DL2\DataLoader`.**
2. **Never let two sessions share a writable config directory, status directory, log file, or temporary directory.**

Both are testable and will be treated as release-blocking acceptance criteria.
