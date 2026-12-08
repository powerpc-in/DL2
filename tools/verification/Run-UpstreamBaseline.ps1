# DL2 hardened upstream baseline runner
#
# Copies the exact upstream v67.0.0 source to work/, sets an isolated user
# home and temp directory, forces UTF-8, and runs the original Maven package
# lifecycle. It never modifies upstream/.
#
# The original suite is not green as found. This script exists to reproduce and
# compare the known failures; it does not turn them into passes.

[CmdletBinding()]
param(
    [string]$MavenRepo = "",
    [string]$LogPath = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$upstream = Join-Path $repoRoot "upstream\dataloader-67.0.0"
$work = Join-Path $repoRoot "work"
$source = Join-Path $work "upstream-baseline-src"
$baselineHome = Join-Path $work "upstream-baseline-home"
$tmp = Join-Path $work "upstream-baseline-tmp"
if (-not $LogPath) {
    $LogPath = Join-Path $repoRoot "artifacts\logs\baseline-hardened.log"
}

if (-not (Test-Path (Join-Path $upstream "pom.xml"))) {
    throw "Upstream source not found at $upstream"
}
foreach ($dir in @($work, $baselineHome, $tmp)) {
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}
New-Item -ItemType Directory -Force -Path (Join-Path $baselineHome ".dataloader") | Out-Null

if (Test-Path $source) { Remove-Item $source -Recurse -Force }
Copy-Item $upstream $source -Recurse -Force

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $repoRoot ".tools\jdk-17.0.21.1+2" }
$mavenHome = if ($env:MAVEN_HOME) { $env:MAVEN_HOME } else { Join-Path $repoRoot ".tools\apache-maven-3.9.11" }
$env:JAVA_HOME = $javaHome
$env:TMP = $tmp
$env:TEMP = $tmp
$env:Path = (Join-Path $javaHome "bin") + ";" + (Join-Path $mavenHome "bin") + ";" + $env:Path
if (Test-Path (Join-Path $repoRoot ".tools\7zip\7z.exe")) {
    $env:Path = (Join-Path $repoRoot ".tools\7zip") + ";" + $env:Path
}

$mvn = Join-Path $mavenHome "bin\mvn.cmd"
$mvnArgs = @(
    "-B", "-ntp", "clean", "package",
    "-DargLine=-Duser.home=..\upstream-baseline-home -Duser.timezone=America/Los_Angeles -Dfile.encoding=UTF-8"
)
if ($MavenRepo) { $mvnArgs += "-Dmaven.repo.local=$MavenRepo" }
elseif (Test-Path (Join-Path $work ".m2repo")) {
    $mvnArgs += "-Dmaven.repo.local=" + (Join-Path $work ".m2repo")
}

Push-Location $source
try {
    & $mvn @mvnArgs *> $LogPath
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

Write-Host "Maven exit code: $exitCode"
Write-Host "Log: $LogPath"

$reports = Join-Path $source "target\surefire-reports"
$tests = 0
$failures = 0
$errors = 0
$skipped = 0
if (Test-Path $reports) {
    Get-ChildItem $reports -Filter "TEST-*.xml" | ForEach-Object {
        [xml]$xml = Get-Content $_.FullName
        $tests += [int]$xml.testsuite.tests
        $failures += [int]$xml.testsuite.failures
        $errors += [int]$xml.testsuite.errors
        $skipped += [int]$xml.testsuite.skipped
    }
    Write-Host "Surefire XML totals (includes reruns): tests=$tests failures=$failures errors=$errors skipped=$skipped"
}
Get-Content $LogPath -Tail 25

exit $exitCode
