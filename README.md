# LIGHT Repo

Native Android catalog app for **LIGHT Krusher Shizuku Repo**, built with Kotlin and Jetpack Compose Material 3 (no HTML/WebView).

## Features & Functions

- Live module catalog synced from the official LIGHT Krusher Shizuku Repo catalog with offline cache, search, category tabs, and per-module GitHub Releases download counts
- Per-module detail sheet with description, version, size, update date, requirements, author, source link, changelog, and screenshot gallery with fullscreen preview
- Downloader with progress bar, pause/resume/cancel, queued downloads, and streaming SHA-256 checksum verification before install
- Installed-module detection via Android PackageManager, update-available badges, and device compatibility info (Android version, RAM, Shizuku, root)
- Favorites, preset packs (Gaming Starter and Daily & Battery), and sorting by default, newest, most downloaded, name, or size
- What's New feed aggregating all module changelog entries, download history with re-open/re-install, and share via deep link (`lightrepo://module/<id>`) plus site URL
- Self-update banner for new LIGHT Repo releases, background update check every 12 hours via WorkManager (Wi-Fi only by default), and FCM push notifications showing the real app icon with brand silhouette small icon
- Per-module FCM push notifications (English) with module name/version, real module icon, a Download now action that starts the download, a View details action that opens the module sheet, and a toggle in Settings
- Per-module comments with a compact Show/Hide (expand/collapse) section, nickname + comment form, live delivery through ntfy, and automatic archiving to the site catalog so old comments stay readable
- In-app language picker with 9 UI locales (English, Indonesian, Vietnamese, Filipino, Simplified Chinese, Traditional Chinese, Brazilian Portuguese, Japanese, Malay) and automatic catalog translation
- Real module icons loaded from the official catalog with letter-badge fallback, native dark neon cyan/violet interface, automatic APK installer launch, and non-APK plugin ZIP/HTML handling

## Supported Devices

- Entry-level smartphones from 2020-era hardware and newer (Android 8.0+ / API 26+, low-to-mid RAM)
- Shizuku-based modules require the Shizuku app for full module functionality; optional root modules work with root access

## Limitations / Known Issues

- Background update checks and notifications require Google Play Services (FCM); devices without it skip push notifications gracefully
- Module installation requires the "Install unknown apps" permission on the device
- Catalog content and download counts depend on network access to GitHub; offline mode shows the last cached catalog
- Shizuku service must be started again after reboot by the user

Official links: [Telegram Community](https://t.me/lightkrushercommunity) · [MagiskModule](https://www.magiskmodule.com/author/lightkrusher) · [GitHub](https://github.com/LIGHTKRUSHER) · [Website](https://lightkrusher.github.io/light-krusher-shizuku-repo/)
