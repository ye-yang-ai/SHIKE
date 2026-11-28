param([string]$Sdk=$env:ANDROID_HOME,[string]$Jdk=$env:JAVA_HOME,[switch]$Acceptance,[switch]$RestoreTarget)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
if(!$Sdk -or !$Jdk){throw '请通过 -Sdk 和 -Jdk 指定 Android SDK 和 JDK。'}
$env:JAVA_HOME=$Jdk
$bt=Join-Path $Sdk 'build-tools/36.0.0'
$platform=Join-Path $Sdk 'platforms/android-37.0/android.jar'
$out=Join-Path $PSScriptRoot 'build'
$classes=Join-Path $out 'classes'
if($RestoreTarget){$packageArgs=@("--rename-manifest-package","cn.shike.focus.acceptance.restore")} elseif($Acceptance){$packageArgs=@("--rename-manifest-package","cn.shike.focus.acceptance")}else{$packageArgs=@()}
New-Item -Force -ItemType Directory $classes | Out-Null
& "$bt/aapt2.exe" compile --dir "$PSScriptRoot/src/main/res" -o "$out/resources.zip"
& "$bt/aapt2.exe" link --debug-mode @packageArgs --custom-package cn.shike.focus --java "$out/generated" -I $platform --manifest "$PSScriptRoot/src/main/AndroidManifest.xml" -o "$out/base.apk" "$out/resources.zip"
& "$Jdk/bin/javac.exe" -encoding UTF-8 --release 8 -classpath $platform -d $classes "$out/generated/cn/shike/focus/R.java" @(Get-ChildItem "$PSScriptRoot/src/main/java" -Recurse -Filter *.java | ForEach-Object FullName)
& "$Jdk/bin/jar.exe" cf "$out/classes.jar" -C $classes .
& "$bt/d8.bat" --lib $platform --min-api 26 --output $out "$out/classes.jar"
& "$Jdk/bin/jar.exe" uf "$out/base.apk" -C $out classes.dex
& "$bt/zipalign.exe" -f 4 "$out/base.apk" "$out/aligned.apk"
$key=Join-Path $env:USERPROFILE '.android/shike-dev.p12'
if(!(Test-Path $key)){& "$Jdk/bin/keytool.exe" -genkeypair -keystore $key -storepass android -alias shike -keyalg RSA -validity 3650 -dname 'CN=SHIKE Local Debug'}
if($RestoreTarget){$apk="shike-restore-target.apk"} elseif($Acceptance){$apk="shike-acceptance.apk"}else{$apk="shike-debug.apk"}
& "$bt/apksigner.bat" sign --ks $key --ks-pass pass:android --out "$out/$apk" "$out/aligned.apk"
