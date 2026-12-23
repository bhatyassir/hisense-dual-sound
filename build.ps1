[CmdletBinding()]
param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$BuildToolsVersion,
    [string]$Keystore,
    [string]$KeyAlias,
    [string]$KeyPassEnv
)

$ErrorActionPreference = 'Stop'
if (!$Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if ([bool]$Keystore -ne [bool]$KeyAlias) { throw 'Supply both Keystore and KeyAlias to sign.' }

$buildToolsRoot = Join-Path $Sdk 'build-tools'
if ($BuildToolsVersion) {
    $tools = Join-Path $buildToolsRoot $BuildToolsVersion
    if (!(Test-Path $tools)) { throw "Build-Tools version $BuildToolsVersion not found under $buildToolsRoot" }
} elseif (Test-Path (Join-Path $buildToolsRoot '35.0.1')) {
    $tools = Join-Path $buildToolsRoot '35.0.1'
} else {
    $latestTools = Get-ChildItem -LiteralPath $buildToolsRoot -Directory |
        Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } -Descending |
        Select-Object -First 1
    if (!$latestTools) { throw "No Android Build-Tools found under $buildToolsRoot" }
    $tools = $latestTools.FullName
}
Write-Output "Using Build-Tools: $tools"

$platform = Join-Path $Sdk 'platforms\android-35\android.jar'
if (!(Test-Path $platform)) { throw "Android platform jar not found: $platform" }

$source = Join-Path $PSScriptRoot 'DualSound'
$build = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$gen = Join-Path $build 'gen'
$unsigned = Join-Path $build 'DualSound-unsigned.apk'
$aligned = Join-Path $build 'DualSound-aligned.apk'
$signed = Join-Path $build 'DualSound.apk'

# Clean previous build outputs so deleted or renamed files cannot linger in the APK.
foreach ($dir in @($classes, $dex, $gen)) {
    if (Test-Path $dir) { Remove-Item -LiteralPath $dir -Recurse -Force }
    New-Item -ItemType Directory -Path $dir -Force | Out-Null
}
foreach ($oldApk in @($unsigned, $aligned, $signed)) {
    if (Test-Path $oldApk) { Remove-Item -LiteralPath $oldApk -Force }
}

function Invoke-BuildCommand([string]$Command, [string[]]$Arguments) {
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command exited with code $LASTEXITCODE" }
}

$aapt = Join-Path $tools 'aapt.exe'
# Generate R.java so Java code can reference @drawable/icon directly.
Invoke-BuildCommand $aapt @('package','-f','-m','-J',$gen,'-M',(Join-Path $source 'AndroidManifest.xml'),'-S',(Join-Path $source 'res'),'-I',$platform,'-F',$unsigned)

$javaFiles = @(Get-ChildItem -LiteralPath $source -Filter '*.java' -File).FullName +
             @(Get-ChildItem -LiteralPath $gen -Filter '*.java' -Recurse -File).FullName
Invoke-BuildCommand 'javac.exe' (@('-encoding','UTF-8','--release','8','-classpath',$platform,'-d',$classes) + $javaFiles)

$classFiles = (Get-ChildItem -LiteralPath $classes -Filter '*.class' -Recurse -File).FullName
Invoke-BuildCommand (Join-Path $tools 'd8.bat') (@('--min-api','30','--lib',$platform,'--output',$dex) + $classFiles)

Push-Location -LiteralPath $dex
try {
    Invoke-BuildCommand $aapt @('add',$unsigned,'classes.dex')
} finally {
    Pop-Location
}
Invoke-BuildCommand (Join-Path $tools 'zipalign.exe') @('-f','4',$unsigned,$aligned)

if ($Keystore) {
    $signer = Join-Path $tools 'apksigner.bat'
    $signArgs = @('sign','--ks',$Keystore,'--ks-key-alias',$KeyAlias,'--v4-signing-enabled','false')
    if ($KeyPassEnv) {
        $signArgs += @('--ks-pass',"env:$KeyPassEnv",'--key-pass',"env:$KeyPassEnv")
    }
    $signArgs += @('--out',$signed,$aligned)
    Invoke-BuildCommand $signer $signArgs
    Invoke-BuildCommand $signer @('verify','--print-certs',$signed)
    Write-Output "Signed APK: $signed"
} else {
    Write-Output "Aligned (unsigned) APK: $aligned"
}
