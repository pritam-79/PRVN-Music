# PRVN Music 17.0 — Security Audit Report

**Package:** `com.prvn.music` (`versionName = "17.0"`, `versionCode = 23`, `minSdk = 26`, `targetSdk = 37`)  
**Signing Continuity SHA-256:** `72283ba993b3916281a55a34cb07ae7180486155f54f55963be9595f21a14aef` (V3.0, matches `v0.16.2`)

---

## 1. Binary, Alignment & Cryptographic Verification

- **APK Signature Schemes (`androidApp/build.gradle.kts`):** `v1`, `v2`, `v3`, and `v4` signing enabled. Verified via `apksigner verify --print-certs` across all 4 APK targets (`ARM64`, `Universal`, `armeabi-v7a`, `x86_64`). Note: local/staging builds sign with the consistent repository fallback keystore when `PRVN_KEYSTORE_FILE` env vars are unset — keystores and passwords remain out of Git.
- **ZIP & 16 KB ELF Page-Size Compliance:**
  - `zipalign -c -P 16 4` passed (`EXIT 0`) on all 4 APKs.
  - `llvm-readelf -lW` confirmed **18/18** `arm64-v8a` `.so` libraries and **18/18** `x86_64` `.so` libraries have `0x4000` / `0x10000` `LOAD` alignment (`non16KB=0`).

---

## 2. Permissions (`aapt2 dump badging PRVN-Music-17.0-Android-ARM64.apk`)

Exact permissions declared in the compiled release APK:
- Network & Service: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_LOCAL_NETWORK` (LAN Cast / local pairing), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, `androidx.car.app.MEDIA_TEMPLATES`, `com.prvn.music.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- Media / Legacy Scoped: `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion='28'`), `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion='28'`).
- Feature-Gated Sensitive Permissions: `CAMERA` (Desktop Login Sync QR scanner via CameraX/ZXing), `RECORD_AUDIO` (song recognition / audio feature input), `REQUEST_INSTALL_PACKAGES` (native HTTPS in-app APK updater with SHA-256 + package + certificate checks).

---

## 3. Network, IPC, OAuth & Play Protect Posture

- **TLS & Network Security (`res/xml/network_security_config.xml`):** `cleartextTrafficPermitted="false"` globally; localhost `127.0.0.1` / `localhost` permitted solely for loopback callbacks / local streaming proxy.
- **`FileProvider` (`res/xml/provider_paths.xml`):** `android:exported="false"`, `grantUriPermissions="true"`, scoped to `files/updates/`, cache, and external cache.
- **Spotify PKCE (`SpotifyOAuth.kt`):** Zero embedded `client_secret`, CSPRNG `S256` `code_verifier`, strict `state` validation on callback (`prvnmusic://spotify-auth`, `http://127.0.0.1:43821/spotify-callback`).
- **Google Play Protect Honesty Note:** No anti-analysis or Play Protect evasion exists. Any APK sideloaded outside Google Play using a self-managed / local certificate may display Play Protect's standard unverified-developer warning ("Unrecognized app") until distributed with an enrolled Play Console / recognized production key.
- **Play Protect / Permission Risk Note:** Declaring `REQUEST_INSTALL_PACKAGES`, `CAMERA`, and `RECORD_AUDIO` alongside a development fallback key (when `PRVN_KEYSTORE_FILE` is not supplied) increases scrutiny by Play Protect and OEM scanners; production public distribution should use a dedicated secret release keystore via environment variables and, if distributing on Google Play, omit `REQUEST_INSTALL_PACKAGES` per Play policy.
