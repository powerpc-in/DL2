# Baseline v67.0.0

This directory freezes the Salesforce Data Loader v67.0.0 assessment baseline used by DL2.

## Provenance

| Field | Value |
|---|---|
| Tag | `v67.0.0` |
| Commit | `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a` |
| Upstream source | `upstream/dataloader-67.0.0/` |
| Official release SHA-256 | `ca9e67558772d76e794e95c9c9db3ec5286faa31dcf83b6faf3312818da66587` |
| Source archive SHA-256 | `768ea803cfefe2343dfc674f918912b20843457a35a1da8774f89a874e81c3a9` |

The originally supplied ZIP was absent. The official GitHub release asset was used and verified. See `release/v67.0.0/PROVENANCE.md`.

## Contents

| File | Purpose |
|---|---|
| `SOURCE_COMMIT` | Exact upstream commit |
| `SHA256SUMS` | Baseline and release hashes |
| `build-info.txt` | Toolchain and build environment |
| `config-defaults.properties` | 110 default configuration properties |
| `test-triage.md` | Actual test results, failure triage, owners, and waiver status |
| `known-failures.json` | Machine-readable baseline failure manifest for harness comparison |

## Baseline command

The assessment build was run from a clean copy, never from `upstream/` directly:

```powershell
# Toolchain used for the assessment:
#   Temurin JDK 17.0.21.1+2
#   Apache Maven 3.9.11
#   Windows x64

$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:TMP = "C:\path\to\workspace\work\tmp"
$env:TEMP = $env:TMP

mvn -B -ntp clean package `
  "-Dmaven.repo.local=..\.m2repo" `
  "-DargLine=-Duser.home=..\userhome -Duser.timezone=America/Los_Angeles -Dfile.encoding=UTF-8"
```

The build requires `7z` on `PATH` for the upstream Ant packaging step. Current 7-Zip rejects the upstream `7z -d` invocation; the assessment used a local wrapper. This is a known build-harness issue, not a production defect.

## Results

### As found

```text
Tests run: 230, Failures: 8, Errors: 10, Skipped: 1
BUILD FAILURE
```

### Controlled environment

```text
Tests run: 230, Failures: 6, Errors: 7, Skipped: 1
BUILD FAILURE
```

The controlled run isolated `user.home`, timezone, and the temporary directory; it eliminated three encryption-key errors but not the remaining failures.

### Hardened environment

```text
Unique tests: 230
Passed:       221
Failures:     2
Errors:       6 unique database tests (12 reported)
Skipped:      1
BUILD FAILURE
```

The hardened run added UTF-8 and resolved all five CSV/BOM failures. It did not resolve the H2 fixture, timezone, or Windows `echo` failures.

The original suite is **not green**. See [`test-triage.md`](test-triage.md) and [`hardened-results.txt`](hardened-results.txt). No green baseline claim is made.

## Freeze rules

- Do not edit `upstream/` to make tests pass.
- Do not delete failing tests.
- Every known failure has an owner, rationale, replacement coverage, and expiry.
- The manifest is updated only with evidence of a rerun and review.
- The baseline is regenerated on a clean Windows runner before a release gate.
