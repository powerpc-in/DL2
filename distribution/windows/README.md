# DL2 Milestone 1 machine-wide installer prototype

## Scope

This directory contains an **unsigned MSI prototype** for the DL2 machine-wide
deployment model. It is not the production installer and has not been installed
on a clean elevated Windows VM in this environment.

It demonstrates:

- per-machine installation under `C:\Program Files\DL2\DataLoader`,
- an explicit read/execute ACL for standard users,
- an All Users Start Menu folder and two shortcuts,
- a shared `C:\ProgramData\DL2\DataLoader\Shared` root with restricted ACLs,
- a payload containing the M1 launcher and sidecar JARs.

## Build

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\distribution\windows\Build-MSI.ps1 -MavenRepo .\work\.m2repo
```

Requires WiX 3.14 at `.tools\wix314` or `WIX_HOME`. The build uses `-sval`
(skip ICE validation) because the assessment host cannot access the Windows
Installer service for ICE actions. **Production builds must run full ICE
validation on a clean VM.**

Output:

```text
distribution/windows/out/DL2-0.1.0-M1.msi
```

## Verified in Milestone 1

- MSI built successfully: `DL2-0.1.0-M1.msi`.
- Administrative extraction (`msiexec /a`) succeeded and produced the expected
  payload tree under `DL2\DataLoader`.
- Decompiled MSI tables show:
  - `InstallRootAcl` with `Users` read/execute and Administrators/SYSTEM full,
  - `SharedRootAcl` with the same restriction,
  - an All Users `ProgramMenuFolder` containing the classic and Studio shortcuts.
- Full installation, shortcut creation, and ACL enforcement require an elevated
  clean VM and are part of the D4 validation gate.

## Known limitations

- Shortcuts target `.cmd` prototype launchers. The production launcher will be
  a signed executable.
- The private Temurin JRE is not bundled in this prototype.
- Drive-space, upgrade, rollback, and uninstall validation are deferred to the
  production installer milestone.
- The MSI has not been signed.
