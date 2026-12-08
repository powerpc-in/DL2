# 10 — Windows Multi-User and Multi-Session Validation Plan

**Status:** Plan and partial evidence; D4 gate **not passed**  
**Decision:** D4 — Windows Server and multi-user RDP require an explicit validation gate  
**Date:** 2026-12-08

---

## 1. Objective

Prove that DL2 can be installed once per machine and used safely by:

1. Multiple Windows accounts on one VM.
2. Multiple simultaneous RDP sessions.
3. Multiple sessions under the same Windows account where Windows permits it.

Production support for Windows Server must not be claimed until this plan passes.

---

## 2. Environment matrix

| Environment | Purpose | Minimum |
|---|---|---|
| Windows Server 2022 x64 (or 2019/2025, per customer) | Target server validation | Clean VM, RDP enabled, local/domain accounts |
| Windows 11 x64 | Vendor-supported baseline | Clean VM or dedicated test device |
| Standard user accounts A and B | Two-account isolation | No local admin |
| Same account A, two RDP sessions | Same-user session isolation | RDP session limit permits multiple |
| Elevated administrator | Install/upgrade/uninstall only | Used only for installation |

Record exact OS build, RDP role/config, account type (local/domain), and group membership in the evidence.

---

## 3. Test cases

### MU-01 — Machine-wide installation

1. Sign in as a local administrator.
2. Install the signed MSI.
3. Confirm:
   - `C:\Program Files\DL2\DataLoader` exists,
   - `BUILTIN\Users` has read/execute and no write,
   - All Users Start Menu contains `DL2 Data Loader` and `DL2 Migration Studio`,
   - no per-user profile was created by the installer.
4. Launch as a standard user.

**Pass:** install succeeds; standard user launches both shortcuts; no elevation prompt during normal use.

### MU-02 — No writes to the installation tree

1. As administrator, capture a recursive hash/ACL snapshot of the install root.
2. As standard user A, launch classic and Studio, open settings, and run a harmless operation.
3. Recapture.
4. Repeat after an intentional crash.

**Pass:** no file content, file creation, or ACL change in the install root.

### MU-03 — Two Windows accounts

1. User A launches classic and Studio; leave both idle.
2. User B launches both in a second session.
3. Confirm separate:
   - `%LOCALAPPDATA%\DL2\DataLoader\profile`,
   - `sessions`,
   - `logs`,
   - status/temp,
   - credential stores.
4. Confirm User B cannot read User A's profile (standard-user attempt).

**Pass:** both users run concurrently; cross-user reads fail; no config/status/log collision.

### MU-04 — Same account, two RDP sessions

1. User A signs in to two RDP sessions (if policy permits).
2. Launch classic in each.
3. Record each `dl2.session.id`, session root, config dir, log path, temp path.
4. Change a setting in session 1; confirm session 2 does not see the live session config.
5. Exercise the settings merge policy (once implemented): different keys merge; same-key conflict is logged.

**Pass:** distinct session roots and configs; no overwrite/corruption; logs remain separate.

### MU-05 — Same account, two JVMs in one session

1. Launch classic twice without closing the first.
2. Confirm distinct PID/GUID session roots.
3. Verify each can write its own status and temp files.
4. Verify the session lock prevents accidental reuse of one root.

**Pass:** both processes run independently.

### MU-06 — Credentials

1. User A enters a Salesforce credential and a database credential.
2. User B attempts to read A's key/secret files and logs.
3. Inspect logs and support bundles for secrets.

**Pass:** cross-user access fails; no plaintext secret appears.

### MU-07 — Shortcuts and working directory

1. Launch from each All Users shortcut.
2. Confirm working directory is outside the install root.
3. Confirm the launcher child receives `salesforce.config.dir` and the isolated temp/log paths.

**Pass:** no install-root writes; correct session paths.

### MU-08 — Upgrade and rollback (later installer milestone)

1. Install version N.
2. Create user settings/projects.
3. Upgrade to N+1.
4. Verify settings/projects survive.
5. Roll back to N.
6. Verify the application and data are usable.

**Pass:** documented upgrade/rollback works without data loss.

### MU-09 — Uninstall

1. Uninstall as administrator.
2. Confirm app files and All Users shortcuts are removed.
3. Confirm user data is preserved by default.
4. Test explicit full removal.

**Pass:** behavior matches the documented retention policy.

---

## 4. Sharing tests (D6)

These are specification tests for later implementation, not M1.

| ID | Test | Pass criterion |
|---|---|---|
| SH-01 | Shared root ACL | `Users`/`Everyone` have no write; authorized group has intended rights |
| SH-02 | Two authors, same base revision | Conflict, no silent overwrite |
| SH-03 | Stale lock | Recovered once, with audit |
| SH-04 | Shared connection secret | Contains only a credential reference |
| SH-05 | Missing user credential | Execution blocked with a clear prompt |
| SH-06 | Reader attempts edit | ACL/application denies |
| SH-07 | Cross-user audit | Only authorized group sees shared run metadata |
| SH-08 | Network share | Refused or explicitly unsupported in v1 |

---

## 5. Evidence collection

For each case, capture:

```text
Test ID:
Date/time:
Windows build:
Account SID / type:
Session ID:
Install root:
Profile root:
Session root:
Commands executed:
Observed output:
Screenshot/hash/ACL output:
Result: PASS / FAIL / BLOCKED
Defects raised:
```

Store under `artifacts/validation/<date>/` and link the evidence from the M1 report. Do not store credentials or customer data.

---

## 6. Current M1 evidence

| Test | Status | Evidence |
|---|---|---|
| Launcher creates distinct session roots for two launches | **PASS** (workspace paths) | `artifacts/verification/launcher-isolation.txt` |
| Launcher does not modify the install tree | **PASS** (workspace install root) | `artifacts/verification/launcher-isolation.txt` |
| Session config/status/temp/log paths created | **PASS** (workspace paths) | same |
| MSI builds and administrative extraction succeeds | **PASS** | `artifacts/verification/msi-administrative-extract.txt` |
| MSI ACL/shortcut definitions present | **PASS** (decompiled tables) | same |
| Packaged classic launcher opens Salesforce Data Loader 67.0.0 | **PASS** (extracted MSI payload, workspace LOCALAPPDATA) | `artifacts/verification/classic-smoke.txt` |
| Real Program Files install | **NOT RUN** | requires elevation/clean VM |
| Two Windows accounts | **NOT RUN** | requires VM/user setup |
| Two simultaneous RDP sessions | **NOT RUN** | requires RDP VM |
| Same account, two RDP sessions | **NOT RUN** | requires RDP VM |
| All Users shortcut behavior after install | **NOT VERIFIED** | MSI table only |
| ACL enforcement after install | **NOT VERIFIED** | ACL technique tested separately |
| Windows Server compatibility | **NOT VERIFIED** | release notes list Windows 10/11 only |

**D4 status: OPEN.** No Windows Server production support claim is permitted.

### Host limitation

The assessment host's real user-profile root was ACL-restricted, so the launcher smoke used a workspace `LOCALAPPDATA` redirection. This does not invalidate the code path, but it is not a substitute for a normal-profile test on the target VM.

---

## 7. Procedure sketch

```powershell
# Run elevated, on the clean VM
msiexec /i DL2-0.1.0-M1.msi /qn /l*v C:\Temp\dl2-install.log

# Verify ACL
icacls "C:\Program Files\DL2\DataLoader"

# List sessions
query session

# Capture install-tree hash before/after (PowerShell)
Get-ChildItem "C:\Program Files\DL2\DataLoader" -Recurse -File |
  Get-FileHash -Algorithm SHA256 |
  Sort-Object Path |
  Export-Csv C:\Temp\dl2-install-hashes-before.csv -NoTypeInformation

# Per-user session roots
Get-ChildItem "$env:LOCALAPPDATA\DL2\DataLoader\sessions" -Directory

# Per-user log roots
Get-ChildItem "$env:LOCALAPPDATA\DL2\DataLoader\profile\logs" -Directory
```

Do not run these against a production server without a maintenance window and a tested rollback.

---

## 8. Sign-off

| Role | Name | Date | Result |
|---|---|---|---|
| Product owner | | | |
| Architecture owner | | | |
| Windows administrator | | | |
| Security reviewer | | | |

The sign-off is valid only with the evidence package attached and no unresolved high-severity defect.
