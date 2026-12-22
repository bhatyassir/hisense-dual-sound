[CmdletBinding()]
param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$Keystore,
    [string]$KeyAlias
)

$ErrorActionPreference = 'Stop'
if (!$Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if ([bool]$Keystore -ne [bool]$KeyAlias) { throw 'Supply both Keystore and KeyAlias to sign.' }
$tools = Join-Path $Sdk 'build-tools\35.0.1'
$platform = Join-Path $Sdk 'platforms\android-35\android.jar'
$source = Join-Path $PSScriptRoot 'DualSound'
$build = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$unsigned = Join-Path $build 'DualSound-unsigned.apk'
$aligned = Join-Path $build 'DualSound-aligned.apk'
$signed = Join-Path $build 'DualSound.apk'
New-Item -ItemType Directory -Path $classes,$dex -Force | Out-Null

function Invoke-BuildCommand([string]$Command, [string[]]$Arguments) {
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command exited with code $LASTEXITCODE" }
}

$javaFiles = (Get-ChildItem -LiteralPath $source -Filter '*.java' -File).FullName
Invoke-BuildCommand 'javac.exe' (@('-encoding','UTF-8','--release','8','-classpath',$platform,'-d',$classes) + $javaFiles)
$classFiles = (Get-ChildItem -LiteralPath $classes -Filter '*.class' -Recurse -File).FullName
Invoke-BuildCommand (Join-Path $tools 'd8.bat') (@('--min-api','30','--lib',$platform,'--output',$dex) + $classFiles)
$aapt = Join-Path $tools 'aapt.exe'
Invoke-BuildCommand $aapt @('package','-f','-M',(Join-Path $source 'AndroidManifest.xml'),'-S',(Join-Path $source 'res'),'-I',$platform,'-F',$unsigned)
Push-Location -LiteralPath $dex
try {
    Invoke-BuildCommand $aapt @('add',$unsigned,'classes.dex')
} finally {
    Pop-Location
}
Invoke-BuildCommand (Join-Path $tools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
if ($Keystore) {
    $signer = Join-Path $tools 'apksigner.bat'
    Invoke-BuildCommand $signer @('sign','--ks',$Keystore,'--ks-key-alias',$KeyAlias,'--v4-signing-enabled','false','--out',$signed,$aligned)
    Invoke-BuildCommand $signer @('verify','--print-certs',$signed)
} else {
    Write-Output $aligned
}
