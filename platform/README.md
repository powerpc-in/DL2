# DL2 sidecar platform

This Maven reactor contains the DL2-authored modules. It does not modify or repackage the upstream Salesforce source.

## Modules

| Module | Milestone 1 content |
|---|---|
| `dl2-common` | Product identity and common primitives |
| `dl2-session` | Per-user/per-session path calculation, config seeding, session lock, shared workspace paths |
| `dl2-jdbc` | Foundation marker and planned dialect list; no connector implementation |
| `dl2-salesforce` | Foundation marker and protected-namespace guard; no adapter implementation |
| `dl2-migration` | Foundation marker; no migration engine |
| `dl2-studio` | Placeholder entry point; no UI |
| `dl2-launcher` | Session-aware launcher prototype, isolation plan, SWT native extraction |
| `dl2-installer` | Canonical installer path constants; MSI lives under `distribution/windows` |

## Build

```powershell
Set-ExecutionPolicy -Scope Process Bypass
..\tools\build\Build-Platform.ps1
```

or:

```powershell
mvn -B -ntp clean verify
```

The M1 build produced 16 passing tests across the reactor. See `../artifacts/verification/platform-tests.txt`.

## Boundary

- No JDBC connector, schema browser, SQL editor, migration UI, migration execution, DAG engine, or production checkpoint/recovery is implemented.
- No upstream class is modified.
- The classic Salesforce UI is launched, not rebuilt.
