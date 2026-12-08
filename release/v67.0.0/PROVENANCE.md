# Release provenance — Salesforce Data Loader v67.0.0

This directory records the provenance of the Salesforce Data Loader release used for the DL2 assessment and baseline. It intentionally does **not** redistribute the official release ZIP or JAR.

## Official source

| Field | Value |
|---|---|
| Repository | https://github.com/forcedotcom/dataloader |
| Tag | `v67.0.0` |
| Commit | `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a` |
| Release asset | `dataloader_v67.0.0.zip` |
| Release URL | https://github.com/forcedotcom/dataloader/releases/tag/v67.0.0 |
| Asset URL | https://github.com/forcedotcom/dataloader/releases/download/v67.0.0/dataloader_v67.0.0.zip |
| SHA-256 | `ca9e67558772d76e794e95c9c9db3ec5286faa31dcf83b6faf3312818da66587` |
| MD5 | `2d2e9359dfe6fb5c4a23afee9d185b42` |
| Release notes date | 2026-06-25 |

The MD5 matches the value published in the GitHub release notes. The SHA-256 matches the GitHub asset digest.

## Important verification caveat

The workspace supplied for the assessment did **not** contain the originally requested `dataloader_v67.0.0.zip`. The official GitHub release asset was downloaded and verified instead. DL2 must not claim that the originally supplied ZIP was verified.

The official source tag archive was also downloaded and hashed:

| Archive | SHA-256 |
|---|---|
| Tag source archive (`v67.0.0`) | `768ea803cfefe2343dfc674f918912b20843457a35a1da8774f89a874e81c3a9` |

## What the official release contains

```text
dataloader-67.0.0.jar
install.bat
install.command
util/util.bat
util/util.sh
META-INF/MANIFEST.MF
META-INF/stampy.SF
META-INF/stampy.RSA
META-INF/META-INF/stampy.RSA
```

The package does **not** bundle JDBC vendor drivers. The JAR is signed and contains the original `com.salesforce.dataloader` packages.

## License

The upstream source is Copyright (c) 2015, salesforce.com, inc. and is distributed under the BSD-3-Clause license. The original `license.txt` is preserved at:

```text
upstream/dataloader-67.0.0/license.txt
```

See the repository `LICENSE` and `NOTICE` for DL2's preservation and attribution statements.

## Why binaries are not committed

DL2's repository tracks source and provenance, not the 31 MB release ZIP or the 33 MB shaded JAR. The upstream source tree is committed under `upstream/dataloader-67.0.0/` to preserve traceability without committing duplicate release binaries. Release builds must verify downloaded artifacts against the hashes above.
