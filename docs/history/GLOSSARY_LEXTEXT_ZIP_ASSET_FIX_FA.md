# اصلاح بارگذاری بسته ZIP خروجی LexText

## علت مشکل
واردکننده `GlossaryImportService.previewFile` از ZIP بومی LexText پشتیبانی می‌کرد، اما تابع `syncLocalGlossaryFiles` هنگام فهرست‌کردن assets فقط فایل‌های `.json` را انتخاب می‌کرد و ZIP را کاملاً نادیده می‌گرفت. بنابراین بسته در هیچ‌یک از buildهای Admin و Viewer وارد نمی‌شد.

## اصلاح
- فایل‌های `.zip` و `.json` در `assets/glossary/packages/` شناسایی می‌شوند.
- هر دو قالب از مسیر `previewFile(bytes, fileName)` عبور می‌کنند.
- ZIP خروجی LexText بدون استخراج و با قرارداد v3.2 خوانده می‌شود.
- ورود همچنان افزایشی، تأییدشده، تراکنشی و بر اساس شناسه پایدار بسته است.
- منطق مشترک در `AppNavigation` برای هر دو flavor اجرا می‌شود؛ کد اختصاصی یا تفاوت جداگانه برای Viewer اضافه نشده است.

## بسته قرارگرفته در پروژه
`app/src/main/assets/glossary/packages/LexText_Dictionary_Package_Approved_33.zip`

این بسته ۱۹ مدخل، ۳۰ معنی و ۳۵ منبع دارد و `approved_only=true` است.

## آزمون انجام‌شده
ساختار ZIP و manifest بررسی شد؛ ZIP شامل `manifest.json`, `entries.json`, `sources.json`, `annotations.json` و قرارداد `lextext-taaziye-dictionary-v3.2` است. بیلد واقعی Android در این محیط اجرا نشده است.
