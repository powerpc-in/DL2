<#
.SYNOPSIS
  Builds and tests the DL2 sidecar Maven reactor.
.DESCRIPTION
  Uses a workspace-local temp directory so JUnit and Maven do not depend on
  an optionally restricted Windows user temp profile. The upstream source is
  not built or modified by this script.
#>
[CmdletBinding()]
param(
    [string]$JavaHome = "",
    [string]$MavenHome = "",
    [string]$MavenRepo = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$platform = Join-Path $repoRoot "platform"
$tmp = Join-Path $repoRoot "work\tmp"
New-Item -ItemType Directory -Force -Path $tmp | Out-Null

if (-not $JavaHome) {
    $JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $repoRoot ".tools\jdk-17.0.21.1+2" }
}
if (-not $MavenHome) {
    $MavenHome = if ($env:MAVEN_HOME) { $env:MAVEN_HOME } else { Join-Path $repoRoot ".tools\apache-maven-3.9.11" }
}
$env:JAVA_HOME = $JavaHome
$env:TMP = $tmp
$env:TEMP = $tmp
$env:Path = (Join-Path $JavaHome "bin") + ";" + (Join-Path $MavenHome "bin") + ";" + $env:Path

$mvn = Join-Path $MavenHome "bin\mvn.cmd"
if (-not (Test-Path $mvn)) { throw "Maven not found at $mvn" }

if (-not $MavenRepo) {
    $MavenRepo = Join-Path $repoRoot "work\.m2repo"
}
$upstreamJar = Join-Path $MavenRepo "com\force\dataloader\67.0.0\dataloader-67.0.0.jar"
if (-not (Test-Path $upstreamJar)) {
    & (Join-Path $PSScriptRoot "Install-UpstreamArtifact.ps1") -MavenRepo $MavenRepo -MavenHome $MavenHome -JavaHome $JavaHome
}

$mvnArgs = @("-B", "-ntp", "clean", "verify")
if ($SkipTests) { $mvnArgs += "-DskipTests" }
$mvnArgs += "-Dmaven.repo.local=$MavenRepo"

Push-Location $platform
try {
    & $mvn @mvnArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
