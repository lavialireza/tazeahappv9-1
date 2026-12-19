$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..\\..")
Push-Location $repoRoot

try {
    $adbCommand = Get-Command adb -ErrorAction SilentlyContinue
    if (-not $adbCommand) {
        throw "ADB پیدا نشد. Android SDK Platform-Tools را نصب کنید و پوشه platform-tools را به PATH اضافه کنید."
    }

    $deviceOutput = & adb devices
    if ($LASTEXITCODE -ne 0) {
        throw "اجرای adb devices ناموفق بود."
    }

    $devices = @(
        $deviceOutput |
            Where-Object { $_ -match '^\\S+\\s+device$' }
    )

    if ($devices.Count -ne 1) {
        Write-Host "دستگاه‌های شناسایی‌شده:"
        $deviceOutput | ForEach-Object { Write-Host $_ }
        throw "برای جلوگیری از اجرای آزمون روی دستگاه اشتباه، دقیقاً یک دستگاه با وضعیت device باید متصل باشد."
    }

    $gradleWrapper = Join-Path $repoRoot "gradlew.bat"
    if (Test-Path $gradleWrapper) {
        $gradleCommand = $gradleWrapper
        $gradleArgs = @(
            ":app:connectedAdminQaAndroidTest",
            ":app:connectedViewerQaAndroidTest",
            "--stacktrace",
            "--warning-mode", "all"
        )
        Write-Host "استفاده از Gradle Wrapper مخزن."
        & $gradleCommand @gradleArgs
    }
    else {
        $gradle = Get-Command gradle -ErrorAction SilentlyContinue
        if (-not $gradle) {
            throw "Gradle پیدا نشد و gradlew.bat نیز در ریشه مخزن وجود ندارد."
        }
        Write-Host "استفاده از Gradle نصب‌شده روی سیستم."
        & $gradle.Source :app:connectedAdminQaAndroidTest :app:connectedViewerQaAndroidTest --stacktrace --warning-mode all
    }

    if ($LASTEXITCODE -ne 0) {
        throw "آزمون دستگاهی Admin/Viewer شکست خورد. گزارش‌ها را در app\\build\\reports\\androidTests و app\\build\\outputs\\androidTest-results بررسی کنید."
    }

    Write-Host ""
    Write-Host "موفق: آزمون‌های دستگاهی SQLCipher برای Admin و Viewer پایان یافتند."
    Write-Host "گزارش‌ها: app\\build\\reports\\androidTests"
}
finally {
    Pop-Location
}
