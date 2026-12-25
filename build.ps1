param([string]$Repository="AndromedaObserver/Yuanwang",[string]$KeyStore=".tools/debug.p12")
$ErrorActionPreference="Stop"
Set-Location $PSScriptRoot
if($env:JAVA_HOME){$env:Path="$env:JAVA_HOME\bin;$env:Path"}
$b=".tools\android-15"
$api=".tools\android-35\android.jar"
function Invoke-CheckedTool($program) {
    & $program @args
    if ($LASTEXITCODE -ne 0){throw "$program failed"}
}
New-Item -ItemType Directory -Force build/classes,build/tests | Out-Null
Invoke-CheckedTool javac -encoding UTF-8 -d build/tests src/ClockChoice.java src/Cycle.java src/Release.java test/CycleTest.java test/ReleaseTest.java src/TraceBuffer.java test/TraceTest.java
Invoke-CheckedTool java -ea -cp build/tests cn.yuanwang.eye.CycleTest
Invoke-CheckedTool java -ea -cp build/tests cn.yuanwang.eye.ReleaseTest
Invoke-CheckedTool java -ea -cp build/tests cn.yuanwang.eye.TraceTest
$manifest='AndroidManifest.xml'
[xml]$metadata=Get-Content $manifest -Raw -Encoding UTF8
$version=$metadata.manifest.GetAttribute("versionName","http://schemas.android.com/apk/res/android")
if($version -cnotmatch '^[0-9]+(\.[0-9]+){3}$'){throw "Expected a four-part version like 1.5.0.0"}
if($Repository -cnotmatch '\A[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}\z'){throw "Expected owner/repository"}
Set-Content build/Repository.java ('package cn.yuanwang.eye; final class Repository { static final String NAME="'+$Repository+'"; }') -Encoding ascii
Invoke-CheckedTool "$b\aapt2.exe" compile --dir res -o build/res.zip
Invoke-CheckedTool "$b\aapt2.exe" link -I $api --manifest $manifest -o build/base.apk build/res.zip
Invoke-CheckedTool javac -encoding UTF-8 --release 8 -cp $api -d build/classes build/Repository.java src/Release.java src/Main.java src/SystemClockAlarms.java src/PreferencesPage.java src/Alarm.java src/RingService.java src/Bell.java src/Watch.java src/ClockChoice.java src/Cycle.java src/Update.java src/UpdateJob.java src/InstallResult.java src/Trace.java src/TraceBuffer.java src/ReportJob.java
Invoke-CheckedTool jar cf build/classes.jar -C build/classes .
Invoke-CheckedTool java -cp "$b\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $api --output build build/classes.jar
Invoke-CheckedTool jar uf build/base.apk -C build classes.dex LICENSE
Invoke-CheckedTool "$b\zipalign.exe" -f 4 build/base.apk build/aligned.apk
if(!(Test-Path $KeyStore)){throw "Signing key missing"}
$passArgs=@()
if($env:YUANWANG_KS_PASS){$passArgs=@("--ks-pass","env:YUANWANG_KS_PASS")}
Invoke-CheckedTool java -jar "$b/lib/apksigner.jar" sign --ks $KeyStore @passArgs --out build/Yuanwang.apk build/aligned.apk
Invoke-CheckedTool java -jar "$b/lib/apksigner.jar" verify --verbose build/Yuanwang.apk
$permissions=& "$b\aapt2.exe" dump permissions build/Yuanwang.apk
foreach($required in 'ACCESS_NETWORK_STATE','INTERNET','RECEIVE_BOOT_COMPLETED','VIBRATE'){
    if(!($permissions | Select-String -SimpleMatch "android.permission.$required'")){throw "Missing update permission: $required"}
}
