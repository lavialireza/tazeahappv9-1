# بسته ادغام تغییرات درخواست شماره ۱۲ در شاخه main

مخزن: `lavialireza/tazeahappv9-1`
درخواست: #12 — Enforce Viewer read-only boundaries for shared content writes
شاخه مبدأ: `security/enforce-viewer-readonly-write-boundaries`
Commit مبدأ: `0661adde80624ed1ade5dfa421e49742ee6d4b20`
مبنای مقایسه شاخه main هنگام تهیه بسته: `e837b9884fb544d589a4f440582177937002c4e8`

## روش اعمال

1. این ZIP را دریافت و از حالت فشرده خارج کنید.
2. چهار فایل و پوشه‌هایشان را در ریشه مخزن `tazeahappv9-1` روی شاخه `main` بارگذاری کنید.
3. سه فایل موجود را جایگزین و فایل تست جدید را اضافه کنید.
4. فقط همین چهار مسیر را ثبت کنید؛ کل پروژه یا فایل‌های Workflow را از ZIP کامل قبلی جایگزین نکنید.
5. یک commit با پیام پیشنهادی زیر ایجاد کنید:
   `Merge PR #12: enforce Viewer read-only write boundaries`
6. پس از بارگذاری، Workflow اعتبارسنجی PR/QA را اجرا کنید. این بسته به‌تنهایی به معنی تأیید تست‌ها یا انتشار برنامه نیست.

## چهار فایل داخل بسته

- `app/src/main/java/com/example/bookapp/data/BackupHelper.kt` — جلوگیری از خروجی/بازیابی پاورقی محتوای اصلی در Viewer؛ داده‌های شخصی همچنان قابل پشتیبان‌گیری و بازیابی‌اند.
- `app/src/main/java/com/example/bookapp/ui/AppNavigation.kt` — محدودسازی عملیات افزودن/ویرایش/حذف تصاویر گالری و پاورقی به Admin و افزودن Guard به مسیرهای نوشتن.
- `app/src/test/java/com/example/bookapp/data/DataLayerTest.kt` — تطبیق انتظار بازیابی پاورقی با رفتار Admin و Viewer.
- `app/src/test/java/com/example/bookapp/data/ViewerProtectedWriteBoundaryTest.kt` — تست جدید مرز نوشتن Viewer و حفظ مجوزهای Admin.

نکته: `ViewerContentWriteGuard.kt` از قبل در شاخه `main` وجود دارد و در این ادغام نباید جایگزین شود.
