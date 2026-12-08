<#
.SYNOPSIS
  Builds and tests the DL2 sidecar Maven reactor.
.DESCRIPTION
  Resolves Java/Maven from explicit parameters, environment variables, PATH,
  or the local assessment toolchain. Uses a workspace-local temp directory so
  tests do not depend on a restricted Windows profile.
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

function Resolve-JavaHome {
    param([string]$RequestedHome)

    foreach ($candidate in @($RequestedHome, $env:JAVA_HOME)) {
        if ($candidate -and (Test-Path (Join-Path $candidate "bin\java.exe"))) { return $candidate }
    }
    $java = Get-Command java.exe -ErrorAction SilentlyContinue
    if (-not $java) { $java = Get-Command java -ErrorAction SilentlyContinue }
    if ($java) { return Split-Path (Split-Path $java.Source -Parent) -Parent }

    throw "Java was not found. Supply -JavaHome, set JAVA_HOME, or put java on PATH."
}

function Resolve-MavenCommand {
    param([string]$RequestedHome)

    foreach ($candidate in @($RequestedHome, $env:MAVEN_HOME)) {
        if ($candidate) {
            $cmd = Join-Path $candidate "bin\mvn.cmd"
            if (Test-Path $cmd) { return $cmd }
            $sh = Join-Path $candidate "bin\mvn"
            if (Test-Path $sh) { return $sh }
        }
    }
    $mvn = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if (-not $mvn) { $mvn = Get-Command mvn -ErrorAction SilentlyContinue }
    if ($mvn) { return $mvn.Source }

    $local = Get-ChildItem (Join-Path $repoRoot ".tools") -Directory -Filter "apache-maven-*" -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($local) {
        $cmd = Join-Path $local.FullName "bin\mvn.cmd"
        if (Test-Path $cmd) { return $cmd }
    }

    throw "Maven was not found. Supply -MavenHome, set MAVEN_HOME, or put mvn/mvn.cmd on PATH."
}

$resolvedJavaHome = Resolve-JavaHome -RequestedHome $JavaHome
$mvn = Resolve-MavenCommand -RequestedHome $MavenHome
Write-Host "Using Java:  $resolvedJavaHome"
Write-Host "Using Maven: $mvn"

$env:JAVA_HOME = $resolvedJavaHome
$env:TMP = $tmp
$env:TEMP = $tmp
$env:Path = (Join-Path $resolvedJavaHome "bin") + ";" + (Split-Path $mvn -Parent) + ";" + $env:Path

if (-not $MavenRepo) {
    $MavenRepo = Join-Path $repoRoot "work\.m2repo"
}
$upstreamJar = Join-Path $MavenRepo "com\force\dataloader\67.0.0\dataloader-67.0.0.jar"
if (-not (Test-Path $upstreamJar)) {
    & (Join-Path $PSScriptRoot "Install-UpstreamArtifact.ps1") `
        -MavenRepo $MavenRepo -MavenHome (Split-Path (Split-Path $mvn -Parent) -Parent) -JavaHome $resolvedJavaHome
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
