$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Push-Location $repoRoot

try {
    if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
        throw "ADB was not found. Install Android SDK Platform-Tools and add platform-tools to PATH."
    }

    $deviceOutput = & adb devices
    if ($LASTEXITCODE -ne 0) {
        throw "The adb devices command failed."
    }

    $devices = @($deviceOutput | Where-Object { $_ -match '^\S+\s+device$' })
    if ($devices.Count -ne 1) {
        Write-Host "Detected devices:"
        $deviceOutput | ForEach-Object { Write-Host $_ }
        throw "Exactly one authorized device in state 'device' must be connected. No tests were started."
    }

    $gradleArgs = @(
        ":app:connectedAdminDebugAndroidTest",
        ":app:connectedViewerDebugAndroidTest",
        "--stacktrace",
        "--warning-mode", "all"
    )

    $gradleWrapper = Join-Path $repoRoot "gradlew.bat"
    if (Test-Path $gradleWrapper) {
        Write-Host "Using the repository Gradle Wrapper."
        & $gradleWrapper @gradleArgs
    }
    else {
        $gradle = Get-Command gradle -ErrorAction SilentlyContinue
        if (-not $gradle) {
            throw "Gradle was not found and gradlew.bat is missing from the repository root."
        }
        Write-Host "Using the system-installed Gradle."
        & $gradle.Source @gradleArgs
    }

    if ($LASTEXITCODE -ne 0) {
        throw "Admin/Viewer device tests failed. Inspect app\build\reports\androidTests and app\build\outputs\androidTest-results."
    }

    Write-Host ""
    Write-Host "Success: SQLCipher device tests for Admin and Viewer completed."
    Write-Host "Reports: app\build\reports\androidTests"
}
finally {
    Pop-Location
}
