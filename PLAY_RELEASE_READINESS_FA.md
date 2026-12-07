# آمادگی انتشار Google Play برای نسخه ۹

این سند وضعیت آماده‌سازی را ثبت می‌کند. این تغییرات به‌تنهایی انتشار یا ساخت AAB را اجرا نمی‌کنند.

## تغییرات این مرحله

- Android Gradle Plugin به نسخه 8.9.1 ارتقا یافت؛ این حداقل نسخه رسمی پشتیبان API 36 است.
- Gradle Wrapper و هر دو Workflow به نسخه 8.11.1 ارتقا یافتند.
- compileSdk و targetSdk هر دو روی 36 قرار گرفتند.
- CI اکنون برای Pull Request به شاخه main نیز اجرا می‌شود.
- Workflowهای QA و انتشار، نصب Android SDK Platform 36 و Build Tools 36.0.0 را صریحاً درخواست می‌کنند.
- Kotlin 1.9.24، KSP 1.9.24-1.0.20 و Compose Compiler 1.5.14 عمداً بدون تغییر باقی ماندند تا ارتقای AGP از تغییر هم‌زمان چند زنجیره وابستگی جلوگیری کند.

## ساخت AAB در مرحله نهایی

Android Gradle Plugin برای flavorهای فعلی taskهای زیر را فراهم می‌کند:

- `:app:bundleAdminRelease`
- `:app:bundleViewerRelease`

این taskها در این مرحله اجرا نشده‌اند. اجرای آن‌ها باید پس از موفقیت تست‌های QA، بررسی ظاهری برنامه روی دستگاه Android 16 و تکمیل تصمیم‌های امضای Play انجام شود.

## نکته حیاتی درباره امضا و به‌روزرسانی

مکانیزم به‌روزرسانی فعلی پروژه APK را از سرور دریافت می‌کند، امضای Manifest را بررسی می‌کند و APK را با نصب‌کننده Android نصب می‌کند. این مسیر برای توزیع مستقیم APK طراحی شده است؛ AAB یا به‌روزرسانی Google Play را مدیریت نمی‌کند.

در Google Play App Signing، کلید بارگذاری (Upload key) برای ارسال AAB استفاده می‌شود و Google Play APKهای نهایی را با کلید امضای برنامه (App signing key) امضا می‌کند. در نتیجه، APK مستقلی که با keystore محلی فعلی امضا شده باشد لزوماً روی نصب Play قابل نصب به‌عنوان به‌روزرسانی نیست. به‌روزرسانی نصب Play باید از Google Play انجام شود.

برای جداسازی دو مسیر، build type مستقل `playRelease` اضافه شده است. Variantهای آن `adminPlayRelease` و `viewerPlayRelease` هستند و taskهای AAB آن‌ها به‌ترتیب `:app:bundleAdminPlayRelease` و `:app:bundleViewerPlayRelease` خواهند بود.

در این variant:
1. `BuildConfig.ENABLE_EXTERNAL_UPDATER` برابر false است؛ دکمه، تاریخچه و ابزار ساخت Update Manifest مستقل در صفحه تنظیمات پنهان می‌شوند؛
2. توابع بررسی، ساخت Manifest و نصب APK مستقل در `UpdateHelper` نیز در زمان اجرا fail-closed هستند؛
3. آدرس سرور به‌روزرسانی مستقل خالی می‌شود؛
4. مجوز `REQUEST_INSTALL_PACKAGES` از Manifest نهایی Play حذف می‌شود؛
5. سخت‌گیری کوچک‌سازی و مبهم‌سازی Release حفظ می‌شود و هر Flavor همچنان از keystore مستقل خودش استفاده می‌کند.

کلیدهای فعلی Admin و Viewer در این طرح نقش Upload Key برای ارسال AAB را خواهند داشت؛ کلید App Signing که Google Play برای APKهای نصب‌شده تولید/مدیریت می‌کند، تصمیم جداگانه‌ای در Play Console است. به همین دلیل مسیر نصب APK مستقل در نسخه Play عمداً خاموش است.

CI اکنون باید تنظیمات BuildConfig و حذف مجوز نصب APK را برای هر دو Play variant کنترل کند. این کنترل‌ها به Secretهای امضای انتشار نیاز ندارند و به‌تنهایی AAB تولید یا منتشر نمی‌کنند.

Workflow فعلی `release.yml` همچنان مسیر APK مستقل را منتشر می‌کند و نباید برای انتشار Google Play اجرا شود.

## کنترل‌های باقی‌مانده پیش از انتشار

- موفقیت کامل Workflow QA روی همین Pull Request.
- بررسی هشدارها و شکست‌های احتمالی ناشی از AGP/Gradle جدید.
- آزمون دیداری و تعاملی روی Android 16، به‌ویژه نواحی نوار وضعیت/ناوبری و صفحات دارای Scaffold؛ تست واحد به‌تنهایی این موضوع را اثبات نمی‌کند.
- پیاده‌سازی و آزمون variant مخصوص Play و تأیید مسیر آپدیت Play.
- بازبینی مشخصات Play Console، امضای upload و تنظیمات هر دو applicationId.
- تولید AAB امضاشده فقط در مرحله نهایی؛ این مرحله هیچ بارگذاری یا انتشار Play را انجام نمی‌دهد.
