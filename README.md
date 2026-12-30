# MediaDownloader

Native Android on-device media downloader built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **DataStore**, and **`youtubedl-android:0.18.1`** (yt-dlp + FFmpeg + QuickJS). There is no backend server, no account system, and no analytics.

---

## English

### Features
- **On-device extraction & download:** YouTube (`youtube.com`, `m.youtube.com`, `youtu.be`, Shorts) and public Instagram posts/reels via `yt-dlp`, `FFmpeg`, and `QuickJS`.
- **Share target (`ACTION_SEND`):** Extracts the first URL from shared plain text on cold start and `onNewIntent`.
- **Format selection:** Existing video resolutions (MP4/H.264+AAC preferred with FFmpeg merge) and audio (`M4A`, `MP3` with conversion label and optional embedded thumbnail + metadata).
- **Persistent queue & foreground service:** Single `dataSync` foreground service, 1–3 concurrent downloads, Wi-Fi-only metered pause, Android 15+ `onTimeout` handling, interrupted-task recovery on restart.
- **Storage:** App temp dir → `Downloads/MediaDownloader` (MediaStore on Android 10+, legacy Downloads on API 24–28) or custom SAF folder with persisted URI permission and fallback warning.
- **History (Room):** Search by title, filter by type/status, sort newest/oldest, local thumbnail cache, missing-file indicator, Open/Share/Download Again/Remove/Delete File.
- **Settings (DataStore):** Defaults, theme (System/Light/Dark, dynamic color on Android 12+, 6 accent presets), per-app language (`English`, `فارسی`, `System`) via AppCompat locales with full RTL, yt-dlp updater.
- **Privacy & License:** GPL-3.0 compatible (bundles `youtubedl-android`, `yt-dlp`, `FFmpeg`, `QuickJS`). Only download content you own or are authorized to download.

### Build & Install
Requires JDK 17+ and Android SDK:
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
ABI-specific APKs and a universal APK are emitted under `app/build/outputs/apk/debug/`:
- `app-arm64-v8a-debug.apk` (recommended for modern ARM64 phones)
- `app-armeabi-v7a-debug.apk`
- `app-x86_64-debug.apk`
- `app-x86-debug.apk`
- `app-universal-debug.apk`

### Known Limitations
1. **16 KB page-size alignment:** Top-level 64-bit `.so` binaries (`libpython.so`, `libqjs.so`, `libffmpeg.so`, `libffprobe.so`) and `libpython.zip.so` pass `0x4000` (16 KB) ELF alignment, but 5 inner WebP libraries inside `libffmpeg.zip.so` (`libsharpyuv.so`, `libwebpdecoder.so`, `libwebp.so`, `libwebpdemux.so`, `libwebpmux.so`) are `0x1000` (4 KB) aligned in `youtubedl-android:0.18.1`. 32-bit ABIs (`armeabi-v7a`, `x86`) are 4 KB aligned.
2. **FFmpeg child-process cancellation:** Upstream `youtubedl-android:0.18.1` calls `pstree -p <stringId>`. MediaDownloader adds `ProcessTreeKiller` (`/proc` PPID traversal + `SIGTERM`/`SIGKILL`) to terminate child processes per task ID, though physical device confirmation across Android OEMs is still required.
3. **Physical device verification:** Runtime QuickJS detection on YouTube, real audio/video downloads, screen-off foreground persistence, and SAF reboot persistence must be verified on a physical ARM64 Android device.
4. **Unsigned release APK:** Release builds without a configured keystore cannot be installed directly on Android devices.

---

## فارسی

### ویژگی‌ها
- **استخراج و دانلود کاملاً روی دستگاه:** پشتیبانی از یوتیوب (`youtube.com`، `m.youtube.com`، `youtu.be`، Shorts) و پست‌ها و ریل‌های عمومی اینستاگرام با موتورهای `yt-dlp`، `FFmpeg` و `QuickJS`.
- **دریافت پیوند از اشتراک‌گذاری (`ACTION_SEND`):** استخراج اولین URL از متن هم‌رسانی‌شده.
- **انتخاب فرمت:** رزولوشن‌های واقعی ویدیو (اولویت MP4/H.264+AAC با ادغام FFmpeg) و صوت (`M4A` و `MP3` با برچسب تبدیل و گزینه افزودن کاور و متادیتا).
- **صف پایدار و سرویس پس‌زمینه:** سرویس `dataSync` واحد، ۱ تا ۳ دانلود هم‌زمان، توقف خودکار روی شبکه حجمی، مدیریت `onTimeout` در اندروید ۱۵+ و بازیابی تسک‌های نیمه‌کاره.
- **ذخیره‌سازی:** پوشه موقت برنامه ← `Downloads/MediaDownloader` (با MediaStore در اندروید ۱۰+) یا پوشه سفارشی SAF.
- **تاریخچه (Room):** جستجو، فیلتر نوع/وضعیت، مرتب‌سازی، کش محلی کاور، نمایش «فایل یافت نشد»، باز کردن/اشتراک‌گذاری/دانلود مجدد/حذف رکورد/حذف فایل.
- **دوزبانه کامل (فارسی و انگلیسی):** پشتیبانی کامل RTL با حفظ LTR برای نشانی‌ها و گزارش‌های فنی.

### ساخت و نصب
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
برای گوشی‌های مدرن ARM64 فایل `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` را نصب کنید.

### محدودیت‌های شناخته‌شده
1. ۵ کتابخانه WebP داخلی درون `libffmpeg.zip.so` در نسخه `0.18.1` همچنان تراز `4 KB` دارند (اگرچه فایل‌های اصلی ۶۴ بیتی شامل `libqjs.so`، `libpython.so`، `libffmpeg.so` و `libffprobe.so` تراز `16 KB` دارند).
2. در نسخه `0.18.1` کتابخانه `youtubedl-android` پاک‌سازی پردازش‌های فرزند با `pstree` و شناسه رشته‌ای انجام می‌شود؛ کلاس `ProcessTreeKiller` برای خاتمه دادن امن به فرزندان FFmpeg اضافه شده اما نیاز به تأیید روی دستگاه واقعی ARM64 دارد.
3. فایل Release بدون امضای Keystore قابل نصب مستقیم نیست.
4. تنها محتوایی را دانلود کنید که مالک آن هستید یا مجوز دانلود آن را دارید. این برنامه تحت مجوز سازگار **GPL-3.0** عرضه می‌شود.
