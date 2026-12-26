# LIGHT Repo

Native Android catalog app for **LIGHT Krusher Shizuku Repo**, built with Kotlin and Jetpack Compose Material 3 (no HTML/WebView). Open the app to browse available modules/APKs, check version details and changelogs, and download + install directly on the device.

## Features

- Live module catalog synced from the official LIGHT Krusher Shizuku Repo catalog, with offline cache
- Total download counter displayed at the top of the catalog
- Per-module download counts on every module card and detail sheet, based on GitHub Releases APK asset statistics
- Magisk-style category tab bar above the catalog with live module counts (Shizuku, Performance, Tools, Optional Root, Catalog)
- Search across module names, tags, versions, and descriptions
- Module detail sheet with description, version, size, update date, device requirements, author, source link, and per-version changelog
- In-app APK downloader with progress bar; files keep stable filenames so updates replace the previous file
- Automatic Android package installer launch after download completes
- Native dark neon cyan/violet interface with a custom adaptive icon
- Follows the device language: Indonesian on Indonesian system locales, English on all other locales

## Notes

- **Requirements:** Android 8.0+ (API 26+).
- **Catalog source:** [lightkrusher.github.io/light-krusher-shizuku-repo](https://lightkrusher.github.io/light-krusher-shizuku-repo/).
- **Download stats:** Counts reflect APK asset downloads on GitHub Releases across all versions.
- **Signing:** APK releases are signed with the LIGHT release key.
- **Push notifications:** Update push notifications are not included yet.
- **Downloads:** Get the latest APK from [GitHub Releases](https://github.com/LIGHTKRUSHER/LIGHT-REPO/releases/latest).
