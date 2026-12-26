# LIGHT Repo

Aplikasi katalog **native Android** (Kotlin + Jetpack Compose Material 3, tanpa HTML/WebView) untuk [LIGHT Krusher Shizuku Repo](https://lightkrusher.github.io/light-krusher-shizuku-repo/).

Buka aplikasi → langsung lihat daftar modul/APK → cari → lihat detail + changelog → unduh → installer Android terbuka otomatis.

## Fitur

- Katalog diambil live dari `https://lightkrusher.github.io/light-krusher-shizuku-repo/modules.json` dan di-cache offline.
- **Total unduhan** ditampilkan di panel atas (di atas daftar modul).
- **Jumlah unduhan per modul** tampil di setiap kartu dan sheet detail, diambil dari statistik aset `.apk` GitHub Releases semua versi.
- Pencarian nama, tag, versi, dan deskripsi modul.
- Bottom sheet detail: deskripsi, versi, ukuran, tanggal update, kebutuhan perangkat, penulis, link sumber GitHub, dan changelog tiap versi.
- Unduh APK dengan progress bar; file disimpan dengan nama tetap sehingga update menimpa file lama.
- Setelah unduhan selesai, installer Android langsung dibuka (minta izin "Instal aplikasi tidak dikenal" bila belum aktif).
- Tema gelap neon cyan/violet khas LIGHT Repo dengan ikon adaptive sendiri.

## Build

```bash
./gradlew :app:assembleRelease --stacktrace
```

- `compileSdk` / `targetSdk` 35, `minSdk` 26 (Android 8.0+).
- Kotlin 2.0.20, AGP 8.6.1, Compose BOM 2024.09.02, Java 17.

Workflow GitHub Actions `.github/workflows/build-apk.yml` otomatis:
1. Build release APK.
2. Zipalign + sign dengan release keystore dari secrets (`RELEASE_KEYSTORE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`).
3. Upload artifact dan publish ke GitHub Releases sebagai `LIGHT-Repo-v<version>.apk`.

## Sumber data

- Katalog: `https://lightkrusher.github.io/light-krusher-shizuku-repo/modules.json`
- Statistik unduhan: `https://api.github.com/repos/LIGHTKRUSHER/<repo>/releases` (menjumlahkan `download_count` aset `.apk`).
