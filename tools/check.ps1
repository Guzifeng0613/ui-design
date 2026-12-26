param(
    [string]$AndroidJar = ".check/android.jar",
    [string]$JsonJar = ".check/android-json.jar",
    [string]$Jdk = $env:JAVA_HOME
)
$ErrorActionPreference = "Stop"
if (-not $Jdk) { $Jdk = "$env:ProgramFiles\Android\Android Studio\jbr" }
Push-Location (Join-Path $PSScriptRoot "..")
try {
    & "$Jdk/bin/java.exe" "-Dfile.encoding=UTF-8" "-Duser.language=en" tools/Inspect.java $AndroidJar
    if ($LASTEXITCODE -ne 0) {throw "Android type check failed"}
    if ((Get-FileHash -LiteralPath $JsonJar).Hash -ne "DFB7BAE2F404CFE0B72B4D23944698CB716B7665171812A0A4D0F5926C0FAC79") {throw "Incorrect android-json test library"}
    $base = "app/src/main/java/com/guzifeng/uidesign"
    $sources = @("Design", "Interaction", "ProjectCodec", "Exchange", "Session") | ForEach-Object {"$base/$_.java"}
    New-Item -ItemType Directory -Force -Path .check/host | Out-Null
    # Only the Android-independent test harness runs on the host JVM. No APK or Gradle build.
    & "$Jdk/bin/javac.exe" --release 17 -encoding UTF-8 -proc:none -Xlint:all -cp $JsonJar -d .check/host $sources tools/CoreChecks.java
    if ($LASTEXITCODE -ne 0) {throw "Host test preparation failed"}
    & "$Jdk/bin/java.exe" "-Dfile.encoding=UTF-8" -cp ".check/host;$JsonJar" com.guzifeng.uidesign.CoreChecks
    if ($LASTEXITCODE -ne 0) {throw "Core checks failed"}
} finally {
    Pop-Location
}
