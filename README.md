# Nemotron TV

Aplikasi IPTV/live TV native Android (Kotlin + View/XML, tanpa framework hybrid) untuk HP dan Android TV.

## Identitas

| Properti | Nilai |
|---|---|
| Nama tampilan | Nemotron TV |
| applicationId | com.nemotron.tv |
| versionName | 1.0.0 |
| versionCode | 1 |
| minSdk | 23 (Android 6.0) |
| targetSdk / compileSdk | 35 (Android 15) |

## Cara build release

```bash
./gradlew --no-daemon assembleRelease
```

Keluaran 5 APK di `app/build/outputs/apk/release/`:

- `NemotronTV-v1.0.0-universal-vc1.apk`
- `NemotronTV-v1.0.0-arm64-v8a-vc1.apk`
- `NemotronTV-v1.0.0-armeabi-v7a-vc1.apk`
- `NemotronTV-v1.0.0-x86-vc1.apk`
- `NemotronTV-v1.0.0-x86_64-vc1.apk`

### Signing (PKCS12, alias nemotrontv)

Keystore repo: `keystore/nemotron-tv-release.keystore`
Password default: `nemotrontv2026`

Keystore baru:

```bash
keytool -genkeypair -v -keystore keystore/nemotron-tv-release.keystore \
  -storetype PKCS12 -alias nemotrontv -keyalg RSA -keysize 2048 -validity 10950 \
  -storepass nemotrontv2026 -keypass nemotrontv2026 \
  -dname "CN=Nemotron TV, OU=Nemotron, O=Nemotron, L=Jakarta, ST=Jakarta, C=ID"
```

Di CI, isi secret:

- `SIGNING_KEYSTORE_B64` (base64 dari file keystore)
- `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`

Build gradle membaca env `SIGNING_KEYSTORE_FILE` bila ada; kalau tidak, memakai keystore lokal di folder `keystore/`.

## Deploy CI

1. Push project ke repo `dugongyete-ui/nemotron-tv` branch `main`.
2. Workflow `.github/workflows/build-apk.yml` jalan otomatis saat push (dan manual via workflow_dispatch).
3. Workflow mem-build `assembleRelease`, upload artifact `nemotron-tv-apk`, publish GitHub Release berisi 5 APK, lalu memperbarui `update.json` dan commit.

## Ganti sumber tanpa menyentuh kode

Semua endpoint ada sebagai `BuildConfig` di `app/build.gradle.kts` (blok `defaultConfig`):

- `SOURCE_MASTER`, `SOURCE_MASTER_EVENTS`, `SOURCE_MASTER_VOD`, `SOURCE_MASTER_ADULT`
- `SOURCE_DRAMA`, `SOURCE_AUTOLIVE1`, `SOURCE_AUTOLIVE2`
- `NEMOTRON_UPDATE_URL` (kill switch / update)
- `STANDBY_VIDEO_PRIMARY`, `STANDBY_VIDEO_FALLBACK`
- `EPG_DEFAULT_URL`
- `LOGO_CDN_BASE`
- `YT_INNERTUBE`

Ubah nilai, build ulang, selesai.

## update.json (kill switch)

File `update.json` di root siap di-push ke repo `dugongyete-ui/nemotron-tv` branch `main`.
Skema: `version_code`, `version_name`, `download_url`, `forceUpdate`, `message`,
`show_notice`, `notice_title`, `notice_message`, `show_maintenance`, `maintenance_title`, `maintenance_message`.

- `show_maintenance=true` -> layar maintenance penuh.
- `version_code` lebih tinggi dari build -> dialog update (unduh via DownloadManager + install).
- `show_notice=true` -> dialog informasi sekali per version_code.

## Logo

- Playlist `tvg-logo` dipakai lebih dulu.
- Tanpa `tvg-logo` -> lookup `app/src/main/assets/logo_index.json` (88 entri terverifikasi dari `luthpunk/aura-tv-assets`, pola `logos/{kategori}/{nama}.png`).
- Tanpa match -> placeholder monochrome huruf pertama nama.

## Struktur penting

```
app/src/main/java/com/nemotron/tv/
  MainActivity.kt            # single activity, orientasi runtime, PIP
  App.kt                     # WorkManager update (12 jam) + EPG (6 jam), preload standby
  data/repo/SourceManager.kt # rantai sumber + fallback + dedup + filter promo
  data/repo/M3uParser.kt     # parser M3U extended (EXTVLCOPT, EXTHTTP, KODIPROP)
  player/PlayerManager.kt    # ExoPlayer, header per-channel, DRM, retry, standby
  player/DrmHelper.kt        # ClearKey (kid:key) + Widevine (URL lisensi)
  player/StandbyManager.kt   # video standby looping + preload cache
  update/UpdateChecker.kt    # maintenance / update / notice
  security/Guard.kt          # deteksi root/debugger/Frida/Xposed
  ui/                        # Splash, Home, Player, Event, Search, Settings, Xtream
```

## Keamanan

- `allowBackup=false`, `debuggable=false` pada release.
- R8 `minifyEnabled=true` + `shrinkResources=true`.
- Anti-tamper ringan di `security/Guard.kt` (tidak crash, hanya dialog + matikan adult).
