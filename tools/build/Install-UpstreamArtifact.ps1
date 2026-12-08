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
if (-not $Jar) { $Jar = Join-Path $repoRoot "release\v67.0.0\dataloader-67.0.0.jar" }
if (-not (Test-Path $Jar)) {
    throw "Salesforce Data Loader JAR not found: $Jar. Place the official v67.0.0 release JAR there."
}
if (-not $MavenRepo) { $MavenRepo = Join-Path $repoRoot "work\.m2repo" }
if (-not $MavenHome) { $MavenHome = if ($env:MAVEN_HOME) { $env:MAVEN_HOME } else { Join-Path $repoRoot ".tools\apache-maven-3.9.11" } }
if (-not $JavaHome) { $JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $repoRoot ".tools\jdk-17.0.21.1+2" } }

$targetJar = Join-Path $MavenRepo "com\force\dataloader\67.0.0\dataloader-67.0.0.jar"
if (Test-Path $targetJar) {
    Write-Host "Upstream artifact already installed: $targetJar"
    exit 0
}

$env:JAVA_HOME = $JavaHome
$env:Path = (Join-Path $JavaHome "bin") + ";" + (Join-Path $MavenHome "bin") + ";" + $env:Path
$mvn = Join-Path $MavenHome "bin\mvn.cmd"

& $mvn -B -ntp install:install-file `
    "-Dfile=$Jar" `
    "-DgroupId=com.force" `
    "-DartifactId=dataloader" `
    "-Dversion=67.0.0" `
    "-Dpackaging=jar" `
    "-DgeneratePom=true" `
    "-Dmaven.repo.local=$MavenRepo"
if ($LASTEXITCODE -ne 0) { throw "install-file failed with exit code $LASTEXITCODE" }
