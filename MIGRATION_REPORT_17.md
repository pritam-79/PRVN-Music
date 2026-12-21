# PRVN Music 17.0 — Migration & Upgrade Report

**Upgrade Path:** PRVN Music `v0.16.2` (`versionCode = 22`) -> PRVN Music `17.0` (`versionCode = 23`)  
**Target SDK Progression:** Android `compileSdk 37.2` / `targetSdk 37` (`Android 17`), `minSdk 26`, Java `21`  

---

## 1. Platform & Stack Migrations

| Layer | v0.16.2 Baseline | v17.0 Migration Result |
| :--- | :--- | :--- |
| **Android SDK** | API 36 baseline | `compileSdk { version = release(37) { minorApiLevel = 2 } }`, `targetSdk = 37` |
| **Compose & UI** | Compose Multiplatform 1.12.x | Compose Multiplatform `1.13.0`, Haze `2.2.0`, Liquid Glass `backdrop 2.0.2` / `shapes 1.2.1`, Reduce Motion setting |
| **Networking** | Ktor & OkHttp | Ktor `3.6.2`, `okhttp3-dnsoverhttps`, unified proxy routing (`LanEngine`) |
| **Media Engine** | Media3 | Hardened Media3 `SimpleMediaService` (`mediaPlayback` foreground service) + Audio Focus + AudioDSP FX |
| **Lyrics** | LRCLIB / BetterLyrics | Added word-by-word KuGou/NetEase parsers, Find Other Lyrics override, 8-language romanization, text-size control |
| **Listen Together** | Basic client/room | Added `ListenTogetherHostServer` (JVM/Android), server-authoritative voting, room discovery, blocklists, `PRVN` extension capability gating |
| **Spotify** | Legacy partial config | Clean RFC 7636 PKCE (`SpotifyOAuth`) + `/v1` models + explicit Personal Dev Mode capability reporting |
| **Analytics & Scrobbling** | Local history + Last.fm | Added `:listenbrainz`, `:librefm`, `:teal`, sessions/genres/custom dates, Shareable Listening Receipts |
| **Desktop Packaging** | Conveyor / jpackage config | Verified `:desktopApp:createDistributable` Windows portable zip (`PRVN-Music-17.0-Windows.zip`) |

---

## 2. Signing & In-Place Upgrade Continuity

- Preserved identical V3.0 signing certificate SHA-256 (`72:28:3B:A9:93:B3:91:62:81:A5:5A:34:CB:07:AE:71:80:48:61:55:F5:4F:55:96:3B:E9:59:5F:21:A1:4A:EF`) across `v0.16.2` and `17.0`.
- Verified live in-place `adb install -r` from `PRVN-Music-0.16.2-universal-release.apk` (`versionCode=22`) -> `PRVN-Music-17.0-Android-Universal.apk` (`versionCode=23`) on `emulator-5554` (Android 17, API 37):
  - Zero uninstall required.
  - Data (`firstInstallTime`) preserved.
  - Selected custom launcher alias (`MainActivityAliasLogo12`) persisted across both the app upgrade and subsequent OS reboot.
