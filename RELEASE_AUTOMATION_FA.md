# انتشار خودکار نسخه‌ی جدید (Release and Publish Update)

این مرحله ساخت APK نهایی (امضاشده با کلید Release واقعی)، ساخت `update.json` هر دو
Flavor، و push کردن هر دو به ریپازیتوری جدای سرور بروزرسانی را در یک workflow
دستی (`workflow_dispatch`) خودکار می‌کند: `.github/workflows/release.yml`.

این workflow **خودکار روی هر push اجرا نمی‌شود** — عمداً فقط دستی (از تب Actions
گیت‌هاب، دکمه‌ی "Run workflow") اجرا می‌شود، چون یک عمل انتشار واقعی است (امضای
Release + push به ریپازیتوری دیگر)، نه یک build آزمایشی.

## پیش‌نیاز ۱ — ریپازیتوری جدای سرور بروزرسانی

طبق توصیه‌ی امنیتی قبلی، یک ریپازیتوری **کاملاً جدا** بسازید (مثلاً `tazieh-updates`)
که هیچ ربطی به ریپازیتوری سورس اصلی نداشته باشد و Public باشد، با این ساختار اولیه:

```
tazieh-updates/
  admin/
  user/
```
(پوشه‌ها می‌توانند خالی باشند؛ workflow خودش فایل‌ها را داخلشان می‌سازد.)

## پیش‌نیاز ۲ — کلید امضای Release

اگر هنوز نساخته‌اید:
```bash
keytool -genkey -v -keystore release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias tazieh
```
سپس آن را به Base64 تبدیل کنید (برای گذاشتن در GitHub Secret):
```bash
base64 -w0 release-key.jks > release-key.b64.txt
```
محتوای همین فایل `.txt` را در مرحله‌ی بعد کپی می‌کنید.

## پیش‌نیاز ۳ — تنظیم Secrets و Variables در ریپازیتوری سورس

در ریپازیتوری سورس اصلی: **Settings → Secrets and variables → Actions**. همچنین یک GitHub Environment با نام دقیق **production** بسازید و در صورت امکان Required reviewers را فعال کنید. Workflow فقط از شاخه main انتشار می‌دهد؛ شاخه main را نیز با Ruleset/Branch protection محافظت کنید.

### تب Secrets (مقادیر حساس):
| نام | مقدار |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | محتوای فایل `release-key.b64.txt` |
| `RELEASE_STORE_PASSWORD` | رمز keystore |
| `RELEASE_KEY_ALIAS` | `tazieh` (یا هر alias که ساختید) |
| `RELEASE_KEY_PASSWORD` | رمز کلید |
| `UPDATES_REPO_TOKEN` | یک Personal Access Token (زیر توضیح داده شده) |

**الزامی — کلید جدا برای Viewer** (نسخه Release در صورت نبود این کلید متوقف می‌شود):
| نام | مقدار |
|---|---|
| `RELEASE_VIEWER_KEYSTORE_BASE64` | محتوای Base64 یک keystore **دوم و متفاوت** برای Viewer |
| `RELEASE_VIEWER_STORE_PASSWORD` | رمز آن keystore |
| `RELEASE_VIEWER_KEY_ALIAS` | alias آن |
| `RELEASE_VIEWER_KEY_PASSWORD` | رمز کلید آن |

این چهار مورد باید تنظیم شوند. انتشار Viewer با کلید Admin مجاز نیست و Workflow در صورت نبود کلید مستقل متوقف می‌شود.

### کلید امضای Policy دسترسی (RSA — جایگزین HMAC قدیمی)

| نوع | نام | مقدار |
|---|---|---|
| Secret | `ADMIN_POLICY_PRIVATE_KEY` | خروجی Base64 کلید خصوصی RSA (فقط برای build نسخه Admin استفاده می‌شود) |
| Variable | `POLICY_PUBLIC_KEY` | خروجی Base64 کلید عمومی RSA (در هر دو Flavor امن است، چون فقط برای تأیید امضا به کار می‌رود) |

روش ساخت این جفت‌کلید در `local.properties.example` توضیح داده شده (با `openssl`، یک‌بار روی کامپیوتر خودتان). کلید خصوصی هرگز نباید در گیت commit شود. **هشدار امنیتی:** چون Admin برای امضای آفلاین Policy از این کلید استفاده می‌کند، مقدار آن در BuildConfig نسخه Admin قرار می‌گیرد و از APK مدیر قابل استخراج است. این روش در برابر تحلیل‌گر APK مرز امنیتی مطمئن نیست. برای انتشار حساس، امضای Policy باید به سرویس یا ابزار امضای خارج از APK منتقل شود؛ این مورد هنوز در این بسته جایگزین نشده است.

**ساخت `UPDATES_REPO_TOKEN`:** یک Fine-grained PAT بسازید (GitHub → Settings → Developer settings → Personal access tokens → Fine-grained tokens) که فقط روی ریپازیتوری `tazieh-updates` دسترسی `Contents: Read and write` داشته باشد — نه روی کل حساب کاربری، تا اگر این توکن لو رفت، هیچ دسترسی به سورس اصلی ندهد.


### امضای Update Manifest (الزامی)

Manifest بروزرسانی علاوه بر SHA-256 فایل APK، باید امضای RSA/SHA-256 داشته باشد. کلید خصوصی نباید داخل هیچ APK قرار گیرد.

1. یک جفت کلید مستقل RSA بسازید:
   ```bash
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out update-manifest-private.pem
   openssl pkey -in update-manifest-private.pem -pubout -outform DER | base64 -w0 > update-manifest-public.b64
   ```
2. محتوای `update-manifest-private.pem` را در Secret با نام `UPDATE_MANIFEST_PRIVATE_KEY` قرار دهید.
3. محتوای `update-manifest-public.b64` را در Variable با نام `UPDATE_MANIFEST_PUBLIC_KEY` قرار دهید.
4. Workflow تطبیق کلید عمومی و خصوصی را کنترل می‌کند و سپس Manifest امضاشده تولید می‌کند.

کلید خصوصی را در مخزن، ZIP، APK یا فایل‌های قابل انتشار قرار ندهید. اگر این کلید افشا شد، باید جفت‌کلید جدید بسازید، کلید عمومی را در نسخه جدید برنامه pin کنید و سپس انتشار را انجام دهید.

### تب Variables (مقادیر غیرحساس):
| نام | مثال مقدار |
|---|---|
| `UPDATES_REPO` | `USERNAME/tazieh-updates` |
| `UPDATE_BASE_URL_ADMIN` | `https://raw.githubusercontent.com/USERNAME/tazieh-updates/main/admin` |
| `UPDATE_BASE_URL_VIEWER` | `https://raw.githubusercontent.com/USERNAME/tazieh-updates/main/user` |

این دو آدرس باید همان مقادیری باشند که در `UPDATE_SERVER_ADMIN_URLS` / `UPDATE_SERVER_VIEWER_URLS` (در `local.properties` یا `update-servers.properties`) هم گذاشته‌اید، تا برنامه‌ی نصب‌شده روی گوشی‌ها همین آدرس‌ها را بررسی کند.

## اجرای انتشار

1. به تب **Actions** ریپازیتوری سورس بروید.
2. workflow با نام **"Release and Publish Update"** را انتخاب کنید.
3. دکمه‌ی **"Run workflow"** را بزنید؛ اگر خواستید، «تغییرات این نسخه» را تایپ کنید (هر خط یک مورد، برای هر دو Admin و Viewer یکسان اعمال می‌شود).
4. اجرا که تمام شد:
   - APK امضاشده‌ی هر دو Flavor ساخته می‌شود (با `versionCode` برابر شماره‌ی اجرای این workflow).
   - `update.json` هر دو از روی همان APK واقعی ساخته و با RSA/SHA-256 امضا می‌شود (packageName/versionCode/versionName/SHA-256 مستقیم از فایل خوانده می‌شود، نه دستی).
   - هر دو APK + `update.json` به ریپازیتوری `tazieh-updates` commit و push می‌شوند.
   - یک نسخه‌ی پشتیبان از APKها هم به‌عنوان Artifact همان workflow run آپلود می‌شود (برای نصب دستی روی گوشی خودتان، چون این‌ها را باید یک‌بار خودتان هم نصب کنید).

از این لحظه، هر کاربری که «تنظیمات → بررسی بروزرسانی برنامه» را بزند، نسخه‌ی جدید را می‌بیند.

## نکات مهم

- اگر می‌خواهید این نسخه را روی گوشی خودتان هم نصب کنید، APK را از بخش **Artifacts** همان اجرای workflow دانلود کنید (چون امضایش با کلید Release واقعی است، اگر قبلاً نسخه‌ای با همین کلید نصب کرده باشید، جایگزین می‌شود نه پاک‌سازی).
- ابزار داخل Admin فقط پیش‌نویس Manifest می‌سازد. این پیش‌نویس امضای دیجیتال ندارد و قابل انتشار نیست؛ Manifest نهایی باید با کلید خصوصی خارج از APK و از طریق اسکریپت CI امضا شود.
- اگر یکی از Secrets/Variables لازم تنظیم نشده باشد، workflow در ابتدای اجرا با نام دقیق موارد ناقص متوقف می‌شود. کلیدهای مستقل Viewer و امضای Manifest نیز در همین بررسی اولیه کنترل می‌شوند. اجرای انتشار از شاخه‌ای غیر از main مجاز نیست.

## کنترل‌های امنیتی تکمیلی

- برای Environment با نام production گزینه Required reviewers را فعال کنید تا انتشار نیازمند تأیید دستی باشد.
- برای شاخه main یک Ruleset/Branch protection فعال کنید: Pull Request اجباری، حداقل یک تأیید، الزام موفقیت آزمون‌های QA، و جلوگیری از force-push و حذف شاخه.
- برای UPDATES_REPO_TOKEN فقط دسترسی Contents: Read and write به مخزن بروزرسانی بدهید؛ توکن را در log یا فایل‌های مخزن قرار ندهید.
- Secrets را ترجیحاً در سطح Environment production نگه دارید، نه در فایل‌ها یا متغیرهای قابل‌نمایش. مقدار Secret از طریق API قابل بازیابی نیست؛ فقط نام و وضعیت تنظیم بودن آن قابل کنترل است.
- در پایان انتشار، Workflow امضای APKها، متفاوت بودن گواهی Admin و Viewer، امضای Manifest و تطبیق SHA-256 را کنترل می‌کند.
