# راهنمای Build و تست پروژه

## پیش‌نیازها

- JDK 17
- Android SDK و Android Build Tools سازگار با پروژه
- اتصال اینترنت در اولین اجرا برای دریافت Gradle 8.6 و وابستگی‌ها

## ویندوز

از پوشه اصلی پروژه در CMD یا PowerShell اجرا کنید:

```bat
gradlew.bat :app:assembleAdminQa :app:assembleViewerQa
```

اجرای تست‌های واحد:

```bat
gradlew.bat :app:testAdminQaUnitTest :app:testViewerQaUnitTest
```

ساخت Release رسمی نیازمند کلیدهای انتشار مستقل Admin و Viewer و کلید عمومی Update Manifest است. Viewer Release بدون keystore مستقل متوقف می‌شود.

## لینوکس / macOS

```bash
./gradlew :app:assembleAdminQa :app:assembleViewerQa
./gradlew :app:testAdminQaUnitTest :app:testViewerQaUnitTest
```

## نکته درباره Gradle bootstrap

در ZIP اولیه Gradle Wrapper JAR استاندارد وجود نداشت و در محیط تهیه این نسخه نیز امکان دریافت آن فراهم نبود. فایل‌های `gradlew` و `gradlew.bat` اضافه‌شده یک bootstrap سبک هستند که Gradle 8.6 را در اولین اجرا از `services.gradle.org` دریافت می‌کنند. برای اجرای کاملاً آفلاین باید توزیع Gradle 8.6 از قبل در مسیر Gradle User Home موجود باشد.

## خروجی‌ها

- Admin QA: `app/build/outputs/apk/admin/qa/app-admin-qa.apk`
- Viewer QA: `app/build/outputs/apk/viewer/qa/app-viewer-qa.apk`
- Admin Release: `app/build/outputs/apk/admin/release/app-admin-release.apk`
- Viewer Release: `app/build/outputs/apk/viewer/release/app-viewer-release.apk`

تست‌های Sync واقعی، نصب/بروزرسانی روی گوشی، Room Migration و بازیابی Backup باید روی دستگاه یا CI دارای Android SDK اجرا شوند.
