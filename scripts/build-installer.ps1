Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

$inputDirectory = Join-Path $projectRoot 'target\installer-input'
$installerDirectory = Join-Path $projectRoot 'target\installer-icon'
$sourceImagePath = Join-Path $projectRoot 'src\main\resources\org\example\min\client\ui\icon.png'
$iconPath = Join-Path $projectRoot 'target\installer-icon.ico'
$jarPath = Join-Path $projectRoot 'target\min-chat-0.1.0-SNAPSHOT.jar'

$mavenArguments = @(
    'package'
    'dependency:copy-dependencies'
    "-DoutputDirectory=$inputDirectory"
    '-DincludeScope=runtime'
)
& .\mvnw.cmd @mavenArguments
if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed with exit code $LASTEXITCODE."
}

Copy-Item -LiteralPath $jarPath -Destination $inputDirectory -Force

if (-not ('InstallerIconNativeMethods' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

public static class InstallerIconNativeMethods
{
    [DllImport("user32.dll", SetLastError = true)]
    public static extern bool DestroyIcon(IntPtr iconHandle);
}
'@
}

Add-Type -AssemblyName System.Drawing
$sourceImage = $null
$bitmap = $null
$icon = $null
$iconStream = $null
$iconHandle = [IntPtr]::Zero
try {
    $sourceImage = [System.Drawing.Image]::FromFile($sourceImagePath)
    $bitmap = [System.Drawing.Bitmap]::new($sourceImage, 256, 256)
    $iconHandle = $bitmap.GetHicon()
    $icon = [System.Drawing.Icon]::FromHandle($iconHandle)
    $iconStream = [System.IO.File]::Create($iconPath)
    $icon.Save($iconStream)
}
finally {
    if ($iconStream) { $iconStream.Dispose() }
    if ($icon) { $icon.Dispose() }
    if ($iconHandle -ne [IntPtr]::Zero) {
        [InstallerIconNativeMethods]::DestroyIcon($iconHandle) | Out-Null
    }
    if ($bitmap) { $bitmap.Dispose() }
    if ($sourceImage) { $sourceImage.Dispose() }
}

New-Item -ItemType Directory -Path $installerDirectory -Force | Out-Null
$wixDirectory = Join-Path $projectRoot 'target\wix3'
if ((Test-Path (Join-Path $wixDirectory 'candle.exe')) -and (Test-Path (Join-Path $wixDirectory 'light.exe'))) {
    $env:PATH = "$wixDirectory;$env:PATH"
}

$jpackageArguments = @(
    '--type', 'exe',
    '--name', 'MIN Chat',
    '--app-version', '0.1.0',
    '--vendor', 'MIN Chat',
    '--input', $inputDirectory,
    '--dest', $installerDirectory,
    '--main-jar', 'min-chat-0.1.0-SNAPSHOT.jar',
    '--main-class', 'org.example.min.client.ui.ChatClientLauncher',
    '--icon', $iconPath,
    '--win-shortcut',
    '--win-menu',
    '--win-per-user-install'
)
& jpackage @jpackageArguments
if ($LASTEXITCODE -ne 0) {
    throw "jpackage failed with exit code $LASTEXITCODE."
}

Write-Output "Installer created: $(Join-Path $installerDirectory 'MIN Chat-0.1.0.exe')"