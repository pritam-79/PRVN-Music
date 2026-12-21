# PRVN Music 17.0 — Project Audit Report

**Repository:** `https://github.com/pritam-79/PRVN-Music`  
**Active Branch:** `v17.0-staging` (`main` untouched at `5b66dc2`)  
**Application Identity:** `PRVN Music`, `com.prvn.music`, `versionName = "17.0"`, `versionCode = 23`  

---

## 1. Repository & Version Configuration Audit

| Configuration Target | Verified Value | Status |
| :--- | :--- | :--- |
| `gradle/libs.versions.toml` | `version.name` / `version.code` authoritative source | Aligned (`17.0` / `23`) |
| `androidApp/build.gradle.kts` | `applicationId = "com.prvn.music"`, `compileSdk 37.2`, `targetSdk = 37`, `minSdk = 26`, Java 21 | Verified via `aapt2 dump badging` |
| `desktopApp/build.gradle.kts` | `packageName` / `packageVersion = "17.0.0"`, `vendor = "Pritam"`, `circle_app_icon.ico` | Built (`PRVN Music.cfg` confirms `desktopApp-jvm-17.0-*.jar`) |
| `iosApp/iosApp/Info.plist` | `CFBundleDisplayName = PRVN Music`, `CFBundleIdentifier = com.prvn.music`, `CFBundleShortVersionString = 17.0`, `CFBundleVersion = 23` | Synced (requires macOS Xcode for `.ipa`) |
| `update.json` | `"versionName": "17.0"`, `"versionCode": 23`, ARM64 download URL & exact SHA-256 `3f973020...` | Matches `Builds/PRVN-Music-17.0-Android-ARM64.apk` byte-for-byte |
| In-App About & Updater | Displays `PRVN Music v17.0` / `Developed by Pritam` (`11b_about_credit.png`, `12b_updater_up_to_date.png`) | Verified on Android 17 emulator |

---

## 2. Module Topology Audit (`settings.gradle.kts`)

Active Gradle modules in `settings.gradle.kts`:
- **Applications:** `:androidApp`, `:desktopApp`
- **Shared UI / App:** `:composeApp`
- **Core Foundations:** `:common`, `:domain`, `:data`
- **Media Backends:** `:media-jvm`, `:media-jvm-ui`, `:media3`, `:media3-ui`
- **Feature & Service Modules:** `:ktorExt`, `:aiService`, `:autoEqService`, `:lyricsService`, `:kotlinYtmusicScraper`, `:spotify`, `:kizzy`, `:discord`, `:listenTogether`, `:loginSync`, `:listenbrainz`, `:librefm`, `:teal`, `:lanCast`, `:crashlytics`, `:crashlytics-empty`, `:cast`, `:cast-empty`, `:lastfm`, `:lastfm-empty`

*Note on Legacy Top-Level Directories:* Older unused folders on disk (`commonUi`, `dynamic-engine`, `player`, `projectCommon`, `remote-config`, etc.) are **not** included in `settings.gradle.kts` and are excluded from builds and test reporting.

---

## 3. Branding & Cleanliness Audit

- **Icons & Splash:** All 17 unique logo assets verified in `LOGO_ASSET_MANIFEST.json`, `assets/branding/logos/prvn_logo_01`..`17`, `androidApp/src/main/res/mipmap-*`, and `MainActivityAliasLogo01`..`17`. `V1 — Minimal Neon` (`MainActivityAliasLogo01`) is `android:enabled="true"` by default; `02..17` default `enabled="false"`. Duplicate `prvn_logo_18` directories and legacy mipmaps removed.
- **Popups:** Promotional star/donation dialogs remain suppressed; About page cleanly shows `PRVN Music v17.0` / `Developed by Pritam`.
- **Attribution:** GPL-3.0 `LICENSE` and `LICENSES_AND_ATTRIBUTION.md` remain intact alongside upstream `maxrave-dev` attribution.
