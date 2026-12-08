# Installs the official Salesforce Data Loader v67.0.0 JAR into the local
# Maven repository under com.force:dataloader:67.0.0. The release binary is not
# committed; this script bridges the existing release artifact into the
# sidecar build.

[CmdletBinding()]
param(
    [string]$Jar = "",
    [string]$MavenRepo = "",
    [string]$MavenHome = "",
    [string]$JavaHome = ""
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

function Resolve-MavenCommand {
    param([string]$RequestedHome)

    $candidates = @()
    if ($RequestedHome) { $candidates += $RequestedHome }
    if ($env:MAVEN_HOME) { $candidates += $env:MAVEN_HOME }

    foreach ($candidate in $candidates) {
        $cmd = Join-Path $candidate "bin\mvn.cmd"
        if (Test-Path $cmd) { return $cmd }
        $sh = Join-Path $candidate "bin\mvn"
        if (Test-Path $sh) { return $sh }
    }

    $pathCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if (-not $pathCommand) { $pathCommand = Get-Command mvn -ErrorAction SilentlyContinue }
    if ($pathCommand) { return $pathCommand.Source }

    $localMaven = Get-ChildItem (Join-Path $repoRoot ".tools") -Directory -Filter "apache-maven-*" -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($localMaven) {
        $cmd = Join-Path $localMaven.FullName "bin\mvn.cmd"
        if (Test-Path $cmd) { return $cmd }
    }

    throw "Maven was not found. Supply -MavenHome, set MAVEN_HOME, or put mvn/mvn.cmd on PATH."
}

function Resolve-JavaHome {
    param([string]$RequestedHome)

    $candidates = @()
    if ($RequestedHome) { $candidates += $RequestedHome }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }

    foreach ($candidate in $candidates) {
        if (Test-Path (Join-Path $candidate "bin\java.exe")) { return $candidate }
        if (Test-Path (Join-Path $candidate "bin\java")) { return $candidate }
    }

    $javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
    if (-not $javaCommand) { $javaCommand = Get-Command java -ErrorAction SilentlyContinue }
    if ($javaCommand) {
        $bin = Split-Path $javaCommand.Source -Parent
        return Split-Path $bin -Parent
    }

    throw "Java was not found. Supply -JavaHome, set JAVA_HOME, or put java on PATH."
}

if (-not $Jar) { $Jar = Join-Path $repoRoot "release\v67.0.0\dataloader-67.0.0.jar" }
if (-not (Test-Path $Jar)) {
    throw "Salesforce Data Loader JAR not found: $Jar. Place the official v67.0.0 release JAR there."
}
if (-not $MavenRepo) { $MavenRepo = Join-Path $repoRoot "work\.m2repo" }

$mvn = Resolve-MavenCommand -RequestedHome $MavenHome
$resolvedJavaHome = Resolve-JavaHome -RequestedHome $JavaHome
Write-Host "Using Maven: $mvn"
Write-Host "Using Java:  $resolvedJavaHome"

$targetJar = Join-Path $MavenRepo "com\force\dataloader\67.0.0\dataloader-67.0.0.jar"
if (Test-Path $targetJar) {
    Write-Host "Upstream artifact already installed: $targetJar"
    exit 0
}

$env:JAVA_HOME = $resolvedJavaHome
$env:Path = (Join-Path $resolvedJavaHome "bin") + ";" + (Split-Path $mvn -Parent) + ";" + $env:Path
$tmp = Join-Path $repoRoot "work\tmp"
New-Item -ItemType Directory -Force -Path $tmp | Out-Null
$env:TMP = $tmp
$env:TEMP = $tmp

& $mvn -B -ntp install:install-file `
    "-Dfile=$Jar" `
    "-DgroupId=com.force" `
    "-DartifactId=dataloader" `
    "-Dversion=67.0.0" `
    "-Dpackaging=jar" `
    "-DgeneratePom=true" `
    "-Dmaven.repo.local=$MavenRepo"
if ($LASTEXITCODE -ne 0) { throw "install-file failed with exit code $LASTEXITCODE" }
