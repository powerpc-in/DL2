# Verifies the NTFS ACL shape used by the machine-wide MSI: standard users
# read/execute, administrators/SYSTEM full control, no Users write.
#
# This test exercises the ACL technique on a staging directory. It does not
# replace an elevated MSI install on a clean VM.

[CmdletBinding()]
param(
    [string]$Path = "",
    [string]$EvidencePath = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
if (-not $Path) { $Path = Join-Path $repoRoot "work\m1-acl\DataLoader" }
if (-not $EvidencePath) { $EvidencePath = Join-Path $repoRoot "artifacts\verification\install-acl.txt" }
New-Item -ItemType Directory -Force -Path $Path | Out-Null

& icacls $Path /inheritance:r `
    /grant:r "*S-1-5-32-544:(OI)(CI)F" `
    /grant:r "*S-1-5-18:(OI)(CI)F" `
    /grant:r "*S-1-5-32-545:(OI)(CI)RX" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "icacls failed with exit code $LASTEXITCODE" }

$acl = (& icacls $Path) -join "`n"
$usersLine = ($acl -split "`n" | Where-Object { $_ -match 'S-1-5-32-545|BUILTIN\\Users' }) -join "`n"
if (-not $usersLine) { throw "Users ACE not found in ACL" }
if ($usersLine -notmatch '\(RX\)|\(OI\)\(CI\)\(RX\)') {
    throw "Users ACE does not grant read/execute: $usersLine"
}
if ($usersLine -match '\(W\)|\(M\)|\(F\)') {
    throw "Users ACE unexpectedly grants write/modify/full: $usersLine"
}

New-Item -ItemType Directory -Force -Path (Split-Path $EvidencePath) | Out-Null
@"
DL2 install ACL verification
============================
Date: $(Get-Date -Format o)
Result: PASS
Path: $Path
Users ACE: $usersLine
Full ACL output:
$acl
"@ | Set-Content $EvidencePath -Encoding UTF8

Write-Host "PASS: Users have read/execute and no write on $Path"
Write-Host "Evidence: $EvidencePath"
