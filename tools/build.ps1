param(
    [string]$SdkRoot = $env:ANDROID_HOME,
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$Keystore = "",
    [string]$StorePass = "",
    [string]$KeyAlias = "litechat",
    [string]$KeyPass = "",
    [switch]$DebugSign,
    [switch]$Install,
    [switch]$SkipClean
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$root = Split-Path -Parent $PSScriptRoot
$src = Join-Path $root 'app\src\main'
$manifest = Join-Path $src 'AndroidManifest.xml'
$build = Join-Path $root 'build'

if (-not $SdkRoot) { $SdkRoot = $env:ANDROID_SDK_ROOT }
if (-not $SdkRoot -or -not (Test-Path $SdkRoot)) {
    throw 'Android SDK not found. Set ANDROID_HOME (or ANDROID_SDK_ROOT), or pass -SdkRoot.'
}
if (-not $JdkHome -or -not (Test-Path (Join-Path $JdkHome 'bin\javac.exe'))) {
    throw 'JDK 17 not found. Set JAVA_HOME or pass -JdkHome.'
}

$buildToolsDir = Join-Path $SdkRoot 'build-tools'
$buildTools = Get-ChildItem $buildToolsDir -Directory -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -match '^\d+(\.\d+)+$' } |
    Sort-Object { [version]$_.Name } -Descending |
    Select-Object -First 1
if ($null -eq $buildTools) { throw "No build-tools found under $buildToolsDir" }

$platforms = Get-ChildItem (Join-Path $SdkRoot 'platforms') -Directory -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -match '^android-\d+$' } |
    Sort-Object { [int]($_.Name -replace 'android-', '') } -Descending
$platform = $platforms | Select-Object -First 1
if ($null -eq $platform) { throw "No Android platform found under $SdkRoot\platforms" }

$androidJar = Join-Path $platform.FullName 'android.jar'
$java = Join-Path $JdkHome 'bin\java.exe'
$javac = Join-Path $JdkHome 'bin\javac.exe'
$keytool = Join-Path $JdkHome 'bin\keytool.exe'
$aapt2 = Join-Path $buildTools.FullName 'aapt2.exe'
$zipalign = Join-Path $buildTools.FullName 'zipalign.exe'
$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'
$d8Jar = Join-Path $buildTools.FullName 'lib\d8.jar'
$python = (Get-Command python -ErrorAction SilentlyContinue).Source

foreach ($tool in @($aapt2, $zipalign, $apksigner, $androidJar, $java, $javac, $d8Jar)) {
    if (-not (Test-Path $tool)) { throw "Missing build tool: $tool" }
}
if (-not $python) { throw 'Python 3 is required (used only to package classes.dex).' }

$manifestText = Get-Content $manifest -Raw
$versionMatch = [regex]::Match($manifestText, 'android:versionName="([^"]+)"')
$codeMatch = [regex]::Match($manifestText, 'android:versionCode="(\d+)"')
if (-not $versionMatch.Success -or -not $codeMatch.Success) {
    throw 'Could not read versionCode/versionName from AndroidManifest.xml'
}
$versionName = $versionMatch.Groups[1].Value
$versionCode = $codeMatch.Groups[1].Value
$packageName = [regex]::Match($manifestText, 'package="([^"]+)"').Groups[1].Value
$apkName = "LiteChat-$versionName.apk"

$gen = Join-Path $build 'gen'
$classes = Join-Path $build 'classes'
$dexDir = Join-Path $build 'dex'
$resZip = Join-Path $build 'resources.zip'
$unaligned = Join-Path $build 'app-unaligned.apk'
$withDex = Join-Path $build 'app-with-dex.apk'
$aligned = Join-Path $build 'app-aligned.apk'
$unsigned = Join-Path $build 'LiteChat-unsigned.apk'
$final = Join-Path $build $apkName

if (-not $SkipClean) {
    foreach ($dir in @($gen, $classes, $dexDir)) {
        if (Test-Path $dir) { Remove-Item $dir -Recurse -Force }
    }
    foreach ($file in @($resZip, $unaligned, $withDex, $aligned, $unsigned, $final)) {
        if (Test-Path $file) { Remove-Item $file -Force }
    }
}
foreach ($dir in @($gen, $classes, $dexDir)) {
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}

Write-Host "==> SDK: $SdkRoot"
Write-Host "==> JDK: $JdkHome"
Write-Host "==> Building $packageName $versionName ($versionCode)"

Write-Host '==> Compiling resources'
& $aapt2 compile --dir (Join-Path $src 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '==> Linking resources'
& $aapt2 link -o $unaligned -I $androidJar `
    --manifest $manifest `
    -R $resZip --java $gen --auto-add-overlay `
    --min-sdk-version 26 --target-sdk-version 35 `
    --version-code $versionCode --version-name $versionName
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '==> Compiling Java'
$sources = @()
$sources += (Get-ChildItem (Join-Path $src 'java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
$sources += (Get-ChildItem $gen -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
& $javac -encoding UTF-8 --release 17 -classpath $androidJar -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '==> Dexing'
$classFiles = Get-ChildItem $classes -Recurse -Filter '*.class' | ForEach-Object { $_.FullName }
& $java -cp $d8Jar com.android.tools.r8.D8 --release --min-api 26 `
    --lib $androidJar --output $dexDir $classFiles
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '==> Packaging'
& $python (Join-Path $root 'tools\package_apk.py') $unaligned (Join-Path $dexDir 'classes.dex') $withDex
if ($LASTEXITCODE -ne 0) { throw 'APK packaging failed' }

Write-Host '==> Aligning'
& $zipalign -f -p 4 $withDex $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

if ($DebugSign -and $Keystore) {
    throw 'Use either -DebugSign or -Keystore, not both.'
}

$signingKeystore = $null
$signingStorePass = $null
$signingKeyPass = $null
if ($DebugSign) {
    Write-Host '==> Creating/using a local debug signing key (never publish this key)'
    $signingKeystore = Join-Path $build 'litechat-debug.jks'
    $signingStorePass = 'android'
    $signingKeyPass = 'android'
    $KeyAlias = 'litechat-debug'
    if (-not (Test-Path $signingKeystore)) {
        & $keytool -genkeypair -keystore $signingKeystore -storetype PKCS12 `
            -storepass $signingStorePass -keypass $signingKeyPass -alias $KeyAlias `
            -keyalg RSA -keysize 2048 -validity 10000 `
            -dname 'CN=LiteChat Debug, OU=Local, O=LiteChat, C=US' | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
    }
} elseif ($Keystore) {
    $signingKeystore = (Resolve-Path $Keystore -ErrorAction Stop).Path
    if (-not $StorePass) { $StorePass = $env:LITECHAT_STORE_PASS }
    if (-not $KeyPass) { $KeyPass = $env:LITECHAT_KEY_PASS }
    if (-not $KeyPass) { $KeyPass = $StorePass }
    if (-not $StorePass) {
        throw 'Set -StorePass or LITECHAT_STORE_PASS when signing a release build.'
    }
    $signingStorePass = $StorePass
    $signingKeyPass = $KeyPass
} else {
    Write-Host '==> No signing key supplied; building an unsigned APK.'
}

if ($signingKeystore) {
    Write-Host '==> Signing'
    & $apksigner sign --ks $signingKeystore --ks-pass "pass:$signingStorePass" `
        --key-pass "pass:$signingKeyPass" --ks-key-alias $KeyAlias --out $final $aligned
    if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

    & $apksigner verify --verbose $final
    if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }

    $size = [math]::Round((Get-Item $final).Length / 1MB, 2)
    Write-Host "==> APK ready: $final ($size MB)"
} else {
    Copy-Item $aligned $unsigned -Force
    Write-Host "==> Unsigned APK ready: $unsigned"
    $final = $unsigned
}

if ($Install) {
    if (-not $signingKeystore) { throw 'Sign the APK before installing.' }
    $adb = Join-Path $SdkRoot 'platform-tools\adb.exe'
    if (-not (Test-Path $adb)) { $adb = 'adb' }
    Write-Host '==> Installing on connected device'
    & $adb install -r $final
    if ($LASTEXITCODE -ne 0) { throw 'adb install failed' }
    & $adb shell am force-stop $packageName
    & $adb shell am start -n "$packageName/.ui.MainActivity"
}
