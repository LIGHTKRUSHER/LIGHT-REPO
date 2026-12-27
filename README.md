# LIGHT Repo

Native Android catalog app for **LIGHT Krusher Shizuku Repo**, built with Kotlin and Jetpack Compose Material 3 (no HTML/WebView). Open the app to browse available modules/APKs, check version details and changelogs, and download + install directly on the device.

## Features

- Live module catalog synced from the official LIGHT Krusher Shizuku Repo catalog, with offline cache
- Total download counter displayed at the top of the catalog
- Per-module download counts on every module card and detail sheet, based on GitHub Releases asset statistics for APK, ZIP, and HTML assets
- Magisk-style category tab bar above the catalog with live module counts (Shizuku, AxManager, Performance, Tools, Optional Root, Catalog)
- AxManager tab is ready for zip/html AxManager plugins and modules: add `"categories": ["axmanager"]` to a catalog entry and it appears there automatically
- Search across module names, tags, versions, and descriptions
- Module detail sheet with description, version, size, update date, device requirements, author, source link, and per-version changelog
- In-app downloader with progress bar plus **pause, resume, and cancel** controls; files keep stable filenames so updates replace the previous file
- APK and plugin ZIP downloads go directly to GitHub Releases assets, so every download from LIGHT Repo counts in the release statistics while local filenames stay stable
- Automatic Android package installer launch for APKs; non-APK modules (zip/html) are saved and can be opened from the app
- New neon lightning app icon and header logo from LIGHT branding
- Footer social links with brand icons: Telegram group, Magisk Module profile, GitHub, and LIGHT site
- FCM push notifications for new LIGHT Repo releases (topic `light_repo_updates`)
- Native dark neon cyan/violet interface
- Full UI localization in 9 languages: English, Indonesian, Vietnamese, Filipino, Simplified Chinese, Traditional Chinese, Brazilian Portuguese, Japanese, and Malay
- Catalog content (subtitles, descriptions, requirements, tags, and changelogs) is translated automatically whenever a new APK or AxManager plugin enters the catalog, with offline cache for the active language

## Notes

- **Requirements:** Android 8.0+ (API 26+).
- **Catalog source:** [lightkrusher.github.io/light-krusher-shizuku-repo](https://lightkrusher.github.io/light-krusher-shizuku-repo/).
- **Download stats:** Counts reflect asset downloads on GitHub Releases across all versions.
- **Signing:** APK releases are signed with the LIGHT release key.
- **Push notifications:** Update alerts are delivered through Firebase Cloud Messaging. Android 13+ asks for notification permission on first launch; devices without Google Play Services skip FCM gracefully.
- **AxManager modules:** Use the `axmanager` category in `modules.json`; the tab is always visible and fills automatically as modules are added.
- **Release automation:** Pushing a new version to `main` builds, signs, publishes the APK, and sends an FCM update notification to topic `light_repo_updates`.
- **Downloads:** Get the latest APK from [GitHub Releases](https://github.com/LIGHTKRUSHER/LIGHT-REPO/releases/latest).
