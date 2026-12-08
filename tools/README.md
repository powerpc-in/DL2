# DL2 build and verification tools

These scripts are development aids, not product features.

## Build

- `tools/build/Build-Platform.ps1` — build/test the DL2 sidecar reactor with an isolated temp directory.

## Verification

- `tools/verification/Run-UpstreamBaseline.ps1` — reproduce the hardened upstream baseline; it does not turn known failures into passes.
- `tools/verification/Test-LauncherIsolation.ps1` — prove two launches receive distinct session trees and the install tree is untouched.
- `tools/verification/Test-InstallAcl.ps1` — exercise the read/execute ACL shape used by the MSI.

## MSI

- `distribution/windows/Build-MSI.ps1` — build the unsigned M1 machine-wide MSI prototype.

All generated state lives under `work/`, `distribution/windows/staging/`, and `distribution/windows/out/`, which are ignored by Git.
