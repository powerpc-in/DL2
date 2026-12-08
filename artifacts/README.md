# Assessment artifacts and evidence

This directory contains the evidence collected during the DL2 assessment of Salesforce Data Loader v67.0.0.

## Evidence

| Path | Description |
|---|---|
| `evidence/SHA256SUMS-and-baseline.txt` | Source/release checksums and test counts |
| `inventory/source-files.csv` | Every file in the v67.0.0 tag archive |
| `inventory/java-classes.csv` | Java classes, packages, line counts, test flag |
| `inventory/config-keys.csv` | Extracted string-valued configuration constants |
| `inventory/config-property-metadata.csv` | The application's generated configuration metadata (110 properties) |
| `logs/baseline-as-found.log` | First untouched upstream test run |
| `logs/baseline-controlled.log` | Run with isolated user home and timezone |

## Baseline failure triage

The authoritative triage is:

- [`baseline/v67.0.0/test-triage.md`](../baseline/v67.0.0/test-triage.md)
- [`baseline/v67.0.0/known-failures.json`](../baseline/v67.0.0/known-failures.json)

The original suite is **not green**. The logs and triage must not be represented as a passing baseline.

## Naming and provenance

The assessment was originally authored under the working product name "PowerPC" and was renamed to DL2. The baseline logs are preserved verbatim as evidence and therefore contain historical workspace paths such as `D:\PowerPC\Data Loader\...`. Those paths are host artifacts, not DL2 product naming.

The Salesforce source under `upstream/dataloader-67.0.0/` is unchanged and retains its original package names and copyright notices.

## Sensitive data

The logs were inspected for credentials, tokens, and customer data before publication. Test-fixture encryption values (`Encrypted key`, `Encrypted message`, cleartext test strings, and decrypted test strings) were redacted with `[REDACTED]` before the final commit. The logs still contain local build/test paths and test-fixture output. Do not add new logs without a secret scan and redaction review.
