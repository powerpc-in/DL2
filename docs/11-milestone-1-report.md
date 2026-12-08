# 11 — Milestone 1 Report

**Status:** Milestone 1 foundation delivered; D4 multi-user/server validation remains open  
**Date:** 2026-12-08  
**Repository:** https://github.com/powerpc-in/DL2 (private)  
**Default branch:** `main`  
**Product source modified:** No Salesforce upstream package changed

---

## 1. Repository and branches

| Branch / ref | Commit | Purpose |
|---|---|---|
| `vendor/v67.0.0` | `973b363ebb7edf20a71517fc3c4a8c2157acd29f` | Immutable upstream source baseline |
| `vendor-v67.0.0` tag | `973b363ebb7edf20a71517fc3c4a8c2157acd29f` | Tagged baseline |
| `main` (assessment) | `325ea72adc92f05400471ff95022dbda4eb8402f` | DL2 assessment and decisions |
| `feature/m1-repository-and-scaffold` (implementation) | `f1a52a83875429baca83751c574c0642d944d018` | M1 implementation and verification |
| `feature/m1-repository-and-scaffold` (report) | `b398b9aaafbeb0354c12ffa185950555a919c400` | M1 report and documentation index |
| `main` (M1 integration) | `b4f750b52703bb3af8dad3ae442a19adc885c2fe` | M1 merge commit |
| `main` (documentation head at report publication) | `17ebf4613ca024f4838612cbe2aa45ddcb76b22b` | M1 report merge record |

The complete 581-entry tree is recorded at `artifacts/repository-tree.txt`.

Repository settings:

- Visibility: private
- Issues: enabled
- Default branch: `main`
- No automatic public access

GitHub branch protection is unavailable on this private account without GitHub Pro/Team. The vendor branch is treated as immutable by policy, and the baseline is additionally tagged `vendor-v67.0.0`. This is a documented control gap, not a claim of enforced protection.

---

## 2. Completed Milestone 1 scope

| # | Requirement | Status |
|---|---|---|
| 1 | Fork/branch structure | Complete |
| 2 | Sidecar Maven reactor skeleton | Complete |
| 3 | One passing smoke test per new module | Complete — 16 tests, 0 failures |
| 4 | Session-aware launcher prototype | Complete |
| 5 | Per-user/per-session config/status/log/temp isolation | Complete in tests and launcher evidence |
| 6 | Machine-wide MSI prototype | Complete — builds and administrative extraction passes |
| 7 | Read-only installation directory ACL | Implemented in MSI; ACL technique tested; post-install enforcement not yet validated |
| 8 | All-users Start Menu shortcuts | Defined in MSI; actual install not yet validated |
| 9 | Test-harness hardening | Complete for environment/UTF-8/evidence; H2 and platform test issues remain |
| 10 | Classic Data Loader Windows smoke test | Complete — packaged launcher opened Salesforce Data Loader 67.0.0 |
| 11 | Windows multi-user validation plan and available evidence | Plan complete; multi-user/RDP execution still open |
| 12 | Mixed-sharing architecture specification | Complete — `docs/09-mixed-sharing-architecture.md` |

No migration feature was implemented.

---

## 3. DL2 isolation and module layout

```text
platform/
  dl2-common/
  dl2-session/
  dl2-jdbc/
  dl2-salesforce/
  dl2-migration/
  dl2-studio/
  dl2-launcher/
  dl2-installer/
```

- New packages are `com.dl2.*`.
- Upstream packages remain `com.salesforce.dataloader`.
- The platform is a sidecar reactor; it does not move or rewrite upstream packages.
- `dl2-jdbc`, `dl2-salesforce`, `dl2-migration`, and `dl2-studio` are intentionally foundation-only markers in M1.

Build command:

```powershell
tools/build/Build-Platform.ps1 -MavenRepo work/.m2repo
```

Result:

```text
BUILD SUCCESS
16 tests passed, 0 failed, 0 skipped
```

Evidence: `artifacts/verification/platform-build.log`, `artifacts/verification/platform-tests.txt`.

---

## 4. Launcher and session isolation

The launcher:

- creates a per-user profile under `%LOCALAPPDATA%\DL2\DataLoader`,
- creates a unique session root from session name + PID + GUID,
- seeds a session-local copy of installed defaults,
- sets `salesforce.config.dir`, status, last-run, temp, and log paths,
- extracts SWT Windows native DLLs into session temp so the install tree stays read-only,
- prepends the Windows SWT JAR before the shaded Salesforce JAR (the shaded JAR contains macOS SWT classes),
- holds a session lock while the child JVM runs.

Evidence:

```text
artifacts/verification/launcher-isolation.txt
Result: PASS
```

Two launches of the same account produced distinct session roots; the install tree hash was unchanged.

---

## 5. Machine-wide MSI prototype

- WiX 3.14 per-machine MSI.
- Install root: `C:\Program Files\DL2\DataLoader`.
- Shared root: `C:\ProgramData\DL2\DataLoader\Shared`.
- All Users Start Menu folder: `DL2 Data Migration`.
- Shortcuts: `DL2 Data Loader`, `DL2 Migration Studio`.
- ACL tables: Users read/execute; Administrators/SYSTEM full.
- Administrative extraction: exit 0.

MSI size: 34,643,968 bytes (includes the official Salesforce JAR and Windows SWT JAR staged locally; these binaries are not committed).

Evidence:

```text
artifacts/verification/msi-administrative-extract.txt
artifacts/verification/msi-build.log
```

Limitations:

- MSI is unsigned.
- Built with ICE validation skipped (`-sval`) because the host could not run ICE actions.
- Real elevated install, All Users shortcut creation, ACL enforcement, upgrade, rollback, and uninstall are not yet verified.
- Private JRE bundling is not implemented.
- Shortcuts target unsigned `.cmd` prototype launchers.

---

## 6. Classic smoke test

The packaged classic launcher was run from the administratively extracted MSI payload. The child JVM opened:

```text
Salesforce Data Loader 67.0.0
```

The process was killed after the smoke check. SWT natives were present in the session temp tree.

Evidence: `artifacts/verification/classic-smoke.txt`.

The assessment host's real profile root is ACL-restricted, so the test redirected `LOCALAPPDATA` to a workspace path. A normal Windows user profile is writable; this remains a host limitation, not a claim that every machine profile behaves identically.

---

## 7. Regression baseline hardening

The hardened baseline run:

```text
Unique tests: 230
Passed:       221
Failures:     2
Errors:       6 unique database tests
Skipped:      1
BUILD FAILURE
```

Resolved by hardening:

- five CSV/BOM failures (forced UTF-8),
- three encryption errors (isolated writable user home).

Remaining:

- six H2 database fixture tests (read-only state),
- `DateConverterTest.testUserSpecifiedTimeZoneIsUsed`,
- `AppUtilTest.testExec` (Windows `echo` assumption).

No green baseline claim is made. See:

- `docs/05-regression-baseline-and-test-strategy.md`
- `baseline/v67.0.0/test-triage.md`
- `artifacts/logs/baseline-hardened.log`

---

## 8. Naming correction

All newly authored material uses DL2:

- `com.dl2.*`
- `dl2-*` modules
- `C:\Program Files\DL2\DataLoader`
- `%LOCALAPPDATA%\DL2\DataLoader`
- `%ProgramData%\DL2\DataLoader`
- `dl2.*` launcher properties

Historical "PowerPC" references remain only in:

- the naming provenance note,
- the GitHub account/repository path (`powerpc-in/DL2`),
- untouched baseline logs and evidence from the assessment host.

The Salesforce namespace and upstream files are unchanged.

---

## 9. Architecture decisions

D1–D8 are recorded in `docs/08-architecture-decision-register.md` with the approved direction and consequences. D6 sharing is specified in `docs/09-mixed-sharing-architecture.md`.

---

## 10. Open items and risks

| ID | Item | Severity | Owner | Next milestone |
|---|---|---|---|---|
| M1-01 | Real machine-wide MSI install, All Users shortcuts, ACL enforcement | High | DL2 engineering | M1 close / M7 |
| M1-02 | Two Windows accounts and simultaneous RDP validation | High | DL2 engineering + Windows admin | M1/D4 gate |
| M1-03 | Windows Server 2019/2022/2025 validation | High | Architecture + Windows admin | D4 gate |
| M1-04 | Private Temurin JRE bundling | High | Installer | M7 |
| M1-05 | Signed native launcher and signed MSI | High | Release engineering | M7 |
| M1-06 | H2 fixture, timezone, and Windows `echo` test failures | Medium | DL2 engineering | M2 |
| M1-07 | 7-Zip upstream build shim for clean Linux/Windows CI | Medium | Build engineering | M2 |
| M1-08 | GitHub branch protection unavailable on free private repo | Medium | Product owner/account admin | Before M2 |
| M1-09 | Config merge-back is not implemented in the launcher prototype | Medium | Launcher owner | M2 |
| M1-10 | MSI ICE validation and full installer validation | High | Installer/release | M7 |

The D4 gate remains **OPEN**. Windows Server production support must not be claimed.

---

## 11. Milestone boundary confirmation

- No JDBC connector, schema browser, SQL editor, migration mapping UI, DB→Salesforce execution, Salesforce→DB execution, DAG engine, or production checkpoint/recovery was implemented.
- No upstream Salesforce package was modified.
- Milestone 2 must not start without explicit approval.
