<#
.SYNOPSIS
  Builds the Milestone 1 machine-wide MSI prototype.

.DESCRIPTION
  Builds the DL2 sidecar platform, stages the launcher payload, harvests it
  with WiX Heat, and links a per-machine MSI. It does not install the MSI.

  Requires:
    - JDK 17 and Maven on PATH, or work/.m2repo plus a JDK in .tools
    - WiX 3.14 binaries in .tools/wix314 or WIX_HOME
#>
[CmdletBinding()]
param(
    [string]$Configuration = "Release",
    [string]$MavenRepo = "",
    [switch]$SkipPlatformBuild
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$windowsRoot = Join-Path $repoRoot "distribution\windows"
$staging = Join-Path $windowsRoot "staging"
$installer = Join-Path $windowsRoot "installer"
$outDir = Join-Path $windowsRoot "out"
$payloadWxs = Join-Path $installer "Payload.wxs"
$productWxs = Join-Path $installer "DL2.wxs"

function Resolve-Tool {
    param([string]$Name, [string[]]$Candidates)
    $command = Get-Command $Name -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    throw "Required tool '$Name' was not found. Checked: $($Candidates -join ', ')"
}

$wixHome = if ($env:WIX_HOME) { $env:WIX_HOME } else { Join-Path $repoRoot ".tools\wix314" }
$candle = Resolve-Tool "candle.exe" @((Join-Path $wixHome "candle.exe"))
$light = Resolve-Tool "light.exe" @((Join-Path $wixHome "light.exe"))
$heat = Resolve-Tool "heat.exe" @((Join-Path $wixHome "heat.exe"))

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $repoRoot ".tools\jdk-17.0.21.1+2" }
$env:JAVA_HOME = $javaHome
$env:Path = (Join-Path $javaHome "bin") + ";" + $env:Path
$mvn = Resolve-Tool "mvn.cmd" @((Join-Path $repoRoot ".tools\apache-maven-3.9.11\bin\mvn.cmd"))
$tmp = Join-Path $repoRoot "work\tmp"
New-Item -ItemType Directory -Force -Path $tmp | Out-Null
$env:TMP = $tmp
$env:TEMP = $tmp

if (-not $SkipPlatformBuild) {
    Push-Location (Join-Path $repoRoot "platform")
    try {
        $mvnArgs = @("-B", "-ntp", "package")
        if ($MavenRepo) { $mvnArgs += "-Dmaven.repo.local=$MavenRepo" }
        & $mvn @mvnArgs
        if ($LASTEXITCODE -ne 0) { throw "Platform Maven build failed with exit code $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
}

if (Test-Path $staging) { Remove-Item $staging -Recurse -Force }
New-Item -ItemType Directory -Force -Path (Join-Path $staging "app"),
    (Join-Path $staging "launcher"),
    (Join-Path $staging "defaults"),
    (Join-Path $staging "runtime"),
    (Join-Path $staging "drivers"),
    (Join-Path $staging "docs") | Out-Null

Copy-Item (Join-Path $windowsRoot "launcher\dl2-classic.cmd") (Join-Path $staging "launcher") -Force
Copy-Item (Join-Path $windowsRoot "launcher\dl2-studio.cmd") (Join-Path $staging "launcher") -Force
Copy-Item (Join-Path $windowsRoot "launcher\README.md") (Join-Path $staging "launcher") -Force
Copy-Item (Join-Path $windowsRoot "defaults\*") (Join-Path $staging "defaults") -Force

$platformTargets = Get-ChildItem (Join-Path $repoRoot "platform") -Directory |
    ForEach-Object { Join-Path $_.FullName "target" } |
    Where-Object { Test-Path $_ }
$jarCount = 0
foreach ($target in $platformTargets) {
    Get-ChildItem $target -Filter "*.jar" -File |
        Where-Object { $_.Name -notlike "*-sources.jar" -and $_.Name -notlike "*-javadoc.jar" } |
        ForEach-Object {
            Copy-Item $_.FullName (Join-Path $staging "app") -Force
            $jarCount++
        }
}

# The M1 prototype is intended to exercise the classic launch path. Include
# the official release JAR and the Windows SWT JAR when they are present
# locally. These binaries are not committed to the repository.
$releaseJar = Join-Path $repoRoot "release\v67.0.0\dataloader-67.0.0.jar"
if (Test-Path $releaseJar) {
    Copy-Item $releaseJar (Join-Path $staging "app") -Force
} else {
    Write-Warning "Official Salesforce JAR not found; classic launch will not work in the staged prototype."
}
$swtJar = Get-ChildItem (Join-Path $repoRoot "upstream\dataloader-67.0.0\local-proj-repo\local\swt\swtwin32_x86_64") -Recurse -Filter "swtwin32_x86_64-*.jar" -File -ErrorAction SilentlyContinue |
    Select-Object -First 1
if ($swtJar) {
    Copy-Item $swtJar.FullName (Join-Path $staging "app") -Force
} else {
    Write-Warning "Windows SWT JAR not found; classic UI launch will not work in the staged prototype."
}
if ($jarCount -eq 0) { throw "No platform JARs found. Run the platform build first." }

@"
DL2 Milestone 1 prototype
Product: DL2
Salesforce baseline: 67.0.0
Install root: C:\Program Files\DL2\DataLoader
No migration features are implemented.
"@ | Set-Content (Join-Path $staging "VERSION.txt") -Encoding UTF8

Push-Location $installer
try {
    & $heat dir $staging -cg Payload -dr INSTALLDIR -gg -g1 -srd -sfrag -out $payloadWxs
    if ($LASTEXITCODE -ne 0) { throw "heat failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}

New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$productWixObj = Join-Path $outDir "DL2.wixobj"
$payloadWixObj = Join-Path $outDir "Payload.wixobj"
$msi = Join-Path $outDir "DL2-0.1.0-M1.msi"

& $candle -nologo -arch x64 -ext WixUtilExtension -out $productWixObj $productWxs
if ($LASTEXITCODE -ne 0) { throw "candle (product) failed with exit code $LASTEXITCODE" }
& $candle -nologo -arch x64 -ext WixUtilExtension -out $payloadWixObj $payloadWxs
if ($LASTEXITCODE -ne 0) { throw "candle (payload) failed with exit code $LASTEXITCODE" }
# ICE validation requires a working Windows Installer service and an elevated
# environment. The M1 build host cannot run ICE actions, so validation is
# skipped here. Production MSI builds must run full ICE validation on a clean
# Windows VM before release.
& $light -nologo -ext WixUtilExtension -b $staging -sval -out $msi $productWixObj $payloadWixObj
if ($LASTEXITCODE -ne 0) { throw "light failed with exit code $LASTEXITCODE" }

Write-Host "Built MSI: $msi"
Write-Host "Staged payload: $staging"
