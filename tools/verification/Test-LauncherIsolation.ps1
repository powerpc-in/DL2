# Verifies that two DL2 launches of the same Windows account receive
# distinct, writable session trees and that the installation tree is not
# modified.

[CmdletBinding()]
param(
    [string]$Java = "",
    [string]$Classpath = "",
    [string]$EvidencePath = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$install = Join-Path $repoRoot "work\m1-verify\install"
$user = Join-Path $repoRoot "work\m1-verify\user"
if (-not $EvidencePath) { $EvidencePath = Join-Path $repoRoot "artifacts\verification\launcher-isolation.txt" }

if (-not $Java) {
    $Java = Join-Path $repoRoot ".tools\jdk-17.0.21.1+2\bin\java.exe"
}
if (-not (Test-Path $Java)) { throw "Java not found: $Java" }
if (-not $Classpath) {
    $Classpath = @(
        (Join-Path $repoRoot "platform\dl2-common\target\dl2-common-0.1.0-SNAPSHOT.jar"),
        (Join-Path $repoRoot "platform\dl2-session\target\dl2-session-0.1.0-SNAPSHOT.jar"),
        (Join-Path $repoRoot "platform\dl2-launcher\target\dl2-launcher-0.1.0-SNAPSHOT.jar")
    ) -join ";"
}

New-Item -ItemType Directory -Force -Path (Join-Path $install "defaults") | Out-Null
Copy-Item (Join-Path $repoRoot "distribution\windows\defaults\*") (Join-Path $install "defaults") -Force
if (Test-Path $user) { Remove-Item $user -Recurse -Force }
New-Item -ItemType Directory -Force -Path $user | Out-Null

$before = (Get-ChildItem $install -Recurse -File | Get-FileHash -Algorithm SHA256 |
    Sort-Object Path | ForEach-Object { "$($_.Path)=$($_.Hash)" }) -join "`n"

$common = @(
    "-cp", $Classpath,
    "com.dl2.launcher.LauncherMain",
    "--install-root", $install,
    "--user-root", $user,
    "--session-name", "DL2-M1-Test#1"
)
$dryRun = & $Java @common --dry-run -- run.mode=ui
$session1 = (& $Java @common --prepare).Trim()
$session2 = (& $Java @common --prepare).Trim()

if ($session1 -eq $session2) { throw "Two launches reused the same session root" }
foreach ($session in @($session1, $session2)) {
    if (-not (Test-Path $session)) { throw "Session was not created: $session" }
    foreach ($child in @("config", "status", "tmp", "state")) {
        if (-not (Test-Path (Join-Path $session $child))) {
            throw "Missing session directory: $(Join-Path $session $child)"
        }
    }
    if (-not (Test-Path (Join-Path $session "config\config.properties"))) {
        throw "Config seed missing in $session"
    }
    if (-not (Test-Path (Join-Path $session "session.json"))) {
        throw "Session manifest missing in $session"
    }
}

$after = (Get-ChildItem $install -Recurse -File | Get-FileHash -Algorithm SHA256 |
    Sort-Object Path | ForEach-Object { "$($_.Path)=$($_.Hash)" }) -join "`n"
if ($before -ne $after) { throw "Installation tree was modified by the launcher" }

$profileLog = Join-Path $user "profile\logs"
if (-not (Test-Path $profileLog)) { throw "Per-user log root was not created" }

New-Item -ItemType Directory -Force -Path (Split-Path $EvidencePath) | Out-Null
@"
DL2 launcher isolation verification
===================================
Date: $(Get-Date -Format o)
Result: PASS
Install root: $install
User root: $user
Session 1: $session1
Session 2: $session2
Distinct session roots: True
Install tree unchanged: True
Required dirs per session: config, status, tmp, state
Per-user log root: $profileLog
Dry-run JSON: $dryRun
"@ | Set-Content $EvidencePath -Encoding UTF8

Write-Host "PASS"
Write-Host "Session 1: $session1"
Write-Host "Session 2: $session2"
Write-Host "Evidence: $EvidencePath"
