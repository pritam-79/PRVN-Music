# PRVN Music 17.0 — Final Build & Artifact Verification Report

**Version Name:** `17.0` (`versionCode = 23`, incremented above `v0.16.2` Build `22`)  
**Application ID:** `com.prvn.music`  
**Build Commands Executed Separately (so ABI splits remain enabled):**
1. `.\gradlew.bat :androidApp:bundleRelease :desktopApp:createDistributable --max-workers=4 --console=plain` (`EXIT 0`, 25m 21s)
2. `.\gradlew.bat :androidApp:assembleRelease --max-workers=4 --console=plain` (`EXIT 0`, 19m 26s)

---

## 1. Verified Release Artifacts in `Builds/`

| Artifact Filename | Platform / ABI | Exact Size (bytes) | SHA-256 Checksum (`Builds/CHECKSUMS.txt`) |
| :--- | :--- | :---: | :--- |
| `PRVN-Music-17.0-Android-ARM64.apk` | Android (`arm64-v8a`, recommended) | `41,646,557` | `3f973020be18307eb69b86a5198f46515413dbf4fad1c8d42b10cd45b4ace120` |
| `PRVN-Music-17.0-Android-Universal.apk` | Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | `69,524,944` | `4c7a84c0ecf6fc6fbfdf9b86a5198f46515413bacf2e4e5aa8d4d1b6544d9f24abd5a5a1` |
| `PRVN-Music-17.0-Android-armeabi-v7a.apk` | Android (`armeabi-v7a`) | `41,611,673` | `eeb2d470770e18a27b8f859b9399b9b278f20473a2787ad669b01ed812bf5314` |
| `PRVN-Music-17.0-Android-x86_64.apk` | Android (`x86_64`) | `43,145,142` | `c8581b36dd8553532da0589918df5b2d0cc9080c69621723b1392c84ab06e786` |
| `PRVN-Music-17.0-Android.aab` | Android App Bundle (multi-ABI) | `91,764,813` | `51522b3d4ce46b065a142cb3f493798f069bb61ce34cadb84630bfcaf4b31fe9` |
| `PRVN-Music-17.0-Windows.zip` | Windows `x86_64` portable `jpackage` image | `194,016,606` | `95fae777149796eac988ad51528b71d84c241d1abde27685ddf2b7ab4af7eb4b` |

*(See [update.json](file:///D:/workspaces/PRVN-Music/update.json) and [CHECKSUMS.txt](file:///D:/workspaces/PRVN-Music/Builds/CHECKSUMS.txt) for exact ARM64 OTA hash `3f973020be18307eb69b86a5198f46515413dbf4fad1c8d42b10cd45b4ace120`.)*

---

## 2. Binary & Signing Checks Executed

- **`aapt2 dump badging` (`ARM64` & `Universal`):** `package: name='com.prvn.music' versionCode='23' versionName='17.0' platformBuildVersionName='17' platformBuildVersionCode='37' compileSdkVersion='37' compileSdkVersionCodename='17'`, `application: label='PRVN Music'`, native ABIs `'arm64-v8a'` (`ARM64`) and `'arm64-v8a' 'armeabi-v7a' 'x86_64'` (`Universal`).
- **`zipalign -c -P 16 4`:** Passed (`EXIT 0`) on all 4 release APKs.
- **`apksigner verify --print-certs`:** Passed on all 4 APKs with identical V3.0 Signer SHA-256 `72283ba993b3916281a55a34cb07ae7180486155f54f55963be9595f21a14aef` (preserving upgrade continuity from `v0.16.2`).
- **`llvm-readelf -lW` 16 KB ELF Page Check:** `18/18` `arm64-v8a` `.so` libraries and `18/18` `x86_64` `.so` libraries aligned (`non16KB=0`).
- **Windows Launch Smoke Check:** Running `com.maxrave.simpmusic.MainKt` with the bundled classpath from `PRVN Music\app\*` started cleanly (`HasExited=False`, `WorkingSet64=237.2 MB`) and queried GitHub releases; audio playback requires bundled or system `libmpv-2.dll` (`./gradlew :composeApp:mpvSetupAll` was not bundled inside this zip).

---

## 3. Unsupported / Blocked Platform Toolchains on Windows Host

- **macOS (`dmg` / `.app`) & iOS (`.ipa`):** Cannot compile or codesign on `windows-x86_64` host (`iosSimulatorArm64Test` disabled cleanly in Gradle; `iosApp/iosApp/Info.plist` synced to `17.0` / `23`).
- **Linux (`AppImage` / `.deb`):** Not built on Windows host; source configuration in `desktopApp/build.gradle.kts` remains intact (`packagedeps`).
