# Build script for BiliAdSkip (portable)
# Usage: pwsh -File build.ps1
# Optional: pwsh -File build.ps1 -KeystorePath .\release.jks -KeystorePass yourpass

param(
    [string]$KeystorePath = '',
    [string]$KeystorePass = '',
    [string]$KeyAlias = 'biliunlock'
)

$ErrorActionPreference = 'Continue'
$root = $PSScriptRoot

# ---- locate Android SDK ----
$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk -or -not (Test-Path $sdk)) {
    $candidates = @(
        "$env:LOCALAPPDATA\Android\Sdk",
        "C:\Android\Sdk",
        "$env:USERPROFILE\AppData\Local\Android\Sdk"
    )
    foreach ($c in $candidates) { if (Test-Path $c) { $sdk = $c; break } }
}
if (-not $sdk -or -not (Test-Path $sdk)) { throw 'Android SDK not found. Set ANDROID_HOME.' }

$buildTools = Get-ChildItem "$sdk\build-tools" -Directory -ErrorAction SilentlyContinue |
              Sort-Object Name -Descending | Select-Object -First 1
if (-not $buildTools) { throw 'build-tools not found' }
$d8        = Join-Path $buildTools.FullName 'd8.bat'
$aapt2     = Join-Path $buildTools.FullName 'aapt2.exe'
$zipalign  = Join-Path $buildTools.FullName 'zipalign.exe'
$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'

$platform = Get-ChildItem "$sdk\platforms" -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending | Select-Object -First 1
$androidJar = Join-Path $platform.FullName 'android.jar'

# ---- locate JDK ----
$javac = 'javac'
$jarExe = 'jar'
$javaHome = $env:JAVA_HOME
if ($javaHome -and (Test-Path "$javaHome\bin\javac.exe")) {
    $javac = "$javaHome\bin\javac.exe"
    $jarExe = "$javaHome\bin\jar.exe"
}

Write-Output "SDK     : $sdk"
Write-Output "android : $androidJar"
Write-Output "javac   : $javac"

$out = Join-Path $root 'out'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
foreach ($d in 'stubs','classes','dex') { New-Item -ItemType Directory -Force -Path "$out\$d" | Out-Null }

# ---- compile ----
$stubSrc = Get-ChildItem "$root\stubs" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -source 8 -target 8 -nowarn -bootclasspath $androidJar -d "$out\stubs" $stubSrc 2>$null
if ($LASTEXITCODE -ne 0) { throw 'stub compile failed' }

$hookSrc = Get-ChildItem "$root\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -source 8 -target 8 -nowarn -bootclasspath $androidJar -classpath "$out\stubs" -d "$out\classes" $hookSrc 2>$null
if ($LASTEXITCODE -ne 0) { throw 'Hook.java compile failed' }

& $jarExe cf "$out\own.jar" -C "$out\classes" com
if (-not (Test-Path "$out\own.jar")) { throw 'jar failed' }

& $d8 --release --min-api 26 --lib $androidJar --output "$out\dex" "$out\own.jar"
if (-not (Test-Path "$out\dex\classes.dex")) { throw 'd8 failed' }

# ---- resources and manifest ----
& $aapt2 compile --dir "$root\res" -o "$out\res.zip"
& $aapt2 link -o "$out\base.apk" -I $androidJar --manifest "$root\AndroidManifest.xml" -A "$root\assets" "$out\res.zip" --min-sdk-version 26 --target-sdk-version 34
if (-not (Test-Path "$out\base.apk")) { throw 'aapt2 link failed' }

# ---- inject dex and xposed metadata ----
$inject = @"
import zipfile, shutil, os
base = r'$out\base.apk'
tmp  = r'$out\base2.apk'
dex  = r'$out\dex\classes.dex'
meta = r'$root\meta'
zin = zipfile.ZipFile(base, 'r')
zout = zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED)
for item in zin.infolist():
    if item.filename == 'classes.dex':
        continue
    if item.filename.startswith('META-INF/xposed/'):
        continue
    zout.writestr(item, zin.read(item.filename))
zin.close()
zout.write(dex, 'classes.dex')
for name in ('module.prop', 'scope.list'):
    p = os.path.join(meta, name)
    if os.path.exists(p):
        zout.write(p, 'META-INF/xposed/' + name)
        print('injected META-INF/xposed/' + name)
zout.close()
shutil.move(tmp, base)
print('injected classes.dex')
"@
[System.IO.File]::WriteAllText("$out\inject.py", $inject, (New-Object System.Text.UTF8Encoding($false)))
& python "$out\inject.py"
if ($LASTEXITCODE -ne 0) { throw 'inject failed' }

& $zipalign -f -p 4 "$out\base.apk" "$out\aligned.apk"
if (-not (Test-Path "$out\aligned.apk")) { throw 'zipalign failed' }

$apkName = 'BiliAdSkip-v2.5.34-test.apk'

# ---- sign ----
if ($KeystorePath -and (Test-Path $KeystorePath)) {
    & $apksigner sign --ks $KeystorePath --ks-pass "pass:$KeystorePass" --key-pass "pass:$KeystorePass" --ks-key-alias $KeyAlias --out "$out\$apkName" "$out\aligned.apk"
    if (-not (Test-Path "$out\$apkName")) { throw 'sign failed' }
    & $apksigner verify "$out\$apkName" | Select-Object -First 2
} else {
    Write-Output 'No keystore provided, output is UNSIGNED (sign before installing)'
    Copy-Item "$out\aligned.apk" "$out\$apkName"
}

Write-Output ''
Write-Output '=== DONE ==='
Write-Output ("APK: " + $out + "\" + $apkName)
