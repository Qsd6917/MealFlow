param([ValidateSet("check","build","run")] [string]$Action="check",[string]$Serial)
$ErrorActionPreference="Stop"
$old=@($env:JAVA_HOME,$env:ANDROID_HOME,$env:GRADLE_USER_HOME,$env:ANDROID_USER_HOME)
Push-Location $PSScriptRoot
try {
    $env:ANDROID_USER_HOME="$PSScriptRoot\.local-tools\android-user"
    $env:GRADLE_USER_HOME="$PSScriptRoot\.gradle-home"
    if (!$env:ANDROID_HOME) { $env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk" }
    $adb="$env:ANDROID_HOME\platform-tools\adb.exe"
    $env:JAVA_HOME=@("$PSScriptRoot\.local-tools\jdk17",$env:JAVA_HOME,"$env:ProgramFiles\Android\Android Studio\jbr") | Where-Object { $_ -and (Test-Path "$_\bin\javac.exe") } | Select-Object -First 1
    if (!$env:JAVA_HOME) { throw "JDK 17+ required" }
    if ($Action -eq "check") {
        & .\gradlew.bat --version
        if ($LASTEXITCODE) { throw "Gradle failed" }
        & $adb devices -l
        if ($LASTEXITCODE) { throw "ADB failed" }
        return
    }
    & .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
    if ($LASTEXITCODE) { throw "Build or tests failed" }
    $buildDir = if ($env:MEALFLOW_ISOLATED_BUILD -eq "1") { "app\build\isolated" } else { "app\build" }
    $out = Join-Path $buildDir "outputs\apk\debug"
    $meta=Get-Content "$out\output-metadata.json" -Raw | ConvertFrom-Json
    $id=$meta.applicationId
    if ($id -ne "dev.qdy.mealdiary" -or $meta.elements.Count -ne 1) {throw "Unexpected APK"}
    $apk=(Resolve-Path (Join-Path $out $meta.elements[0].outputFile)).Path
    Write-Output $apk
    if ($Action -eq "build") { return }
    $devices=@(& $adb devices | ForEach-Object { if ($_ -match '^(\S+)\s+device$') { $Matches[1] } })
    if (!$Serial -and $devices.Count -eq 1) { $Serial=$devices[0] }
    if (!$Serial -or $Serial -notin $devices) { throw "Check USB authorization or specify -Serial" }
    & $adb -s $Serial install -r $apk
    if ($LASTEXITCODE) { throw "APK installation failed" }
    $component=(& $adb -s $Serial shell cmd package resolve-activity --brief $id | Select-Object -Last 1)
    if (!$component -or !$component.StartsWith("$id/")) {throw "Launcher not found"}
    $result=& $adb -s $Serial shell am start -W -n $component
    $result
    if (($result -join "`n") -notmatch '(?m)^Status:\s*ok\s*$') {throw "Check app launch"}
    Start-Sleep -Seconds 2
    $top=& $adb -s $Serial shell dumpsys activity activities | Select-String 'topResumedActivity|mResumedActivity|ResumedActivity:'
    if (!(($top -join "`n").Contains("$id/"))) {throw "Unlock phone and verify foreground activity"}
    Write-Output "Foreground confirmed: $id"
} finally {
    Pop-Location
    $env:JAVA_HOME,$env:ANDROID_HOME,$env:GRADLE_USER_HOME,$env:ANDROID_USER_HOME=$old
}
