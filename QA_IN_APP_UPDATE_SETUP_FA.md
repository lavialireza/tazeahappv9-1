# راه‌اندازی آزمایش به‌روزرسانی درون‌برنامه‌ای QA برای Admin و Viewer

این مسیر فقط برای APKهای آزمایشی با شناسه‌های `com.example.bookapp.test` و
`com.example.bookapp.viewer.test` است. فایل‌ها در مخزن جداگانهٔ به‌روزرسانی و فقط
زیر پوشه‌های `qa/admin` و `qa/user` منتشر می‌شوند. مسیرهای `admin/` و `user/`
نسخه‌های رسمی دست‌نخورده می‌مانند.

## ۱. کلید امضای آزمایشی ثابت

برای زنجیرهٔ نصب، هر Build آزمایشی باید با همان گواهی امضا شود. کلید Debug تولیدشده
در runnerهای GitHub Actions بین اجراها ثابت نیست؛ بنابراین این آزمایش از یک
keystore آزمایشی مستقل استفاده می‌کند. این کلید با کلیدهای Release مدیر و Viewer
متفاوت است و نباید جایگزین آن‌ها شود.

یک فایل JKS آزمایشی با نام دلخواه، مثلاً `qa-update.jks`، با JDK 17 بسازید.
آن را در رایانهٔ خود نگه دارید و هرگز به مخزن Git اضافه نکنید. برای ساخت، از
`keytool` استفاده کنید و یک alias و رمزهای مختص همین کلید انتخاب کنید.

محتوای keystore را به Base64 تبدیل کنید و مقدار را مستقیماً در GitHub Actions
Secret قرار دهید؛ مقدار Base64 نیز کلید خصوصی محسوب می‌شود و نباید در گفتگو،
فایل عمومی یا commit قرار گیرد.

## ۲. GitHub Actions Secrets

در مخزن `lavialireza/tazeahappv9-1` از مسیر Settings → Secrets and variables →
Actions → New repository secret این Secretها را تنظیم کنید:

- `QA_UPDATE_KEYSTORE_BASE64`: محتوای Base64 فایل JKS آزمایشی
- `QA_UPDATE_STORE_PASSWORD`: رمز keystore
- `QA_UPDATE_KEY_ALIAS`: alias کلید
- `QA_UPDATE_KEY_PASSWORD`: رمز کلید
- `UPDATE_MANIFEST_PRIVATE_KEY`: کلید خصوصی امضای Manifest موجود
- `ADMIN_POLICY_PRIVATE_KEY`: کلید خصوصی Policy موجود برای Build مدیر
- `UPDATES_REPO_TOKEN`: توکن موجود با دسترسی نوشتن به مخزن مستقل Update

رمزها و محتوای کلید را در چت ارسال نکنید.

## ۳. GitHub Actions Variables

در همان صفحه، بخش Variables، این متغیرها باید تنظیم باشند:

- `UPDATE_MANIFEST_PUBLIC_KEY`: کلید عمومی متناظر با کلید خصوصی Manifest
- `POLICY_PUBLIC_KEY`: کلید عمومی Policy
- `UPDATES_REPO`: نام کامل مخزن مستقل Update به شکل `owner/repository`
- `UPDATE_BASE_URL_ADMIN_TEST`: نشانی HTTPS پوشهٔ `qa/admin` در مخزن Update
- `UPDATE_BASE_URL_VIEWER_TEST`: نشانی HTTPS پوشهٔ `qa/user` در مخزن Update

دو URL باید به مسیر مستقیم فایل‌های پوشه‌های QA اشاره کنند؛ نمونهٔ قالب:
`https://raw.githubusercontent.com/OWNER/UPDATES_REPO/BRANCH/qa/admin`
و
`https://raw.githubusercontent.com/OWNER/UPDATES_REPO/BRANCH/qa/user`.
این‌ها فقط نمونهٔ قالب هستند؛ نام مخزن و شاخهٔ واقعی خودتان را جایگزین کنید.

## ۴. اجرای آزمایش دو مرحله‌ای

گردش‌کار `Build and publish isolated QA update channel` فقط با اجرای دستی
(`workflow_dispatch`) شروع می‌شود.

1. اجرای اول را انجام دهید. این اجرا دو APK با امضای ثابت QA می‌سازد و Manifest
   هم‌نسخهٔ آن‌ها را فقط در مسیرهای QA منتشر می‌کند.
2. APKهای Admin و Viewer را از Artifact همان اجرا دریافت و روی گوشی نصب کنید.
   این نصب اولیه لازم است، چون APKهای QA قبلی با کلید Debug موقت runner ساخته شده‌اند
   و امضای آن‌ها برای نصب به‌روزرسانی از Build جدید قابل اتکا نیست.
3. یک تغییر محتوایی کوچک در بستهٔ واژه‌نامهٔ مشترک اضافه کنید، سپس همان گردش‌کار را
   با یادداشت نسخهٔ جدید دوباره اجرا کنید. شمارهٔ نسخهٔ آزمایشی جدید از نسخهٔ اجرای
   اول بزرگ‌تر خواهد بود.
4. از داخل Admin و Viewer نصب‌شده، «بررسی بروزرسانی برنامه» را اجرا کنید. هر نسخه
   باید فقط APK متناظر با شناسهٔ پکیج خودش را دریافت کند.
5. نصب را در پنجرهٔ تأیید Android انجام دهید و پس از بازگشت، وجود واژه‌های جدید و
   باقی‌ماندن داده‌های قبلی را بررسی کنید.

## محدودیت‌ها و حفاظت‌ها

- این گردش‌کار Google Play، کافه‌بازار یا کانال رسمی انتشار را اجرا نمی‌کند.
- مسیرهای رسمی `admin/` و `user/` در مخزن Update را تغییر نمی‌دهد.
- APKهای QA دارای شناسهٔ `.test` هستند و کنار برنامه‌های رسمی نصب می‌شوند.
- کلید QA فقط برای امضای QA است؛ از کلیدهای Release استفاده نمی‌شود.
- اجرای اول صرفاً نصب پایه را فراهم می‌کند؛ اثبات به‌روزرسانی واقعی در اجرای دوم و
  با اقدام روی گوشی انجام می‌شود.
