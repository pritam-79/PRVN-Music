# PRVN Music 17.0 — Playback & Android 17 Background Audio Report

**Media Stack:** AndroidX Media3 (`MediaSessionService`, `ExoPlayer`, `MediaButtonReceiver`, `androidx.car.app` Car App Service), Equalizer + Audio Effects, and JVM Desktop `MpvPlayerAdapter` (`libmpv`)

---

## 1. Automated Playback Unit & Domain Tests

Executed post-final-edit in `task-15653`:
- `:media3:testDebugUnitTest`: **5 suites, 30 tests passed, 0 failures**
- `:media-jvm:test`: **2 suites, 11 tests passed, 0 failures**
- `:domain:jvmTest`: **13 suites, 100 tests passed, 0 failures** (`SimpleMediaState`, `ControlState`, queue & handler logic)
- `:data:jvmTest`: **10 suites, 83 tests passed, 0 failures** (`AudioAnalysisContributor`, formats, local tracking)

---

## 2. Android 17 (API 37) Live Device / Emulator Playback Verification

Tested on `emulator-5554` (`Medium_Phone_API_37.0`, Android `17`, API `37`, `x86_64`):
1. **Media3 Foreground Service (`SimpleMediaService`):**
   - Verified `android:foregroundServiceType="mediaPlayback"` and `android:stopWithTask="false"` in [AndroidManifest.xml](file:///D:/workspaces/PRVN-Music/androidApp/src/main/AndroidManifest.xml).
   - Confirmed live playback (`You (feat. Lil Wayne)`) with `SimpleMediaService` active (`isForeground=true foregroundId=200 types=0x00000002`).
2. **Android 17 Background Audio & Screen-Off Hardening:**
   - Verified continuous playback (`PLAYING(3) position=8953 speed=1.0`) while device display entered `mWakefulness=Asleep` on API 37.
3. **Hardware Media Button & Now Playing UI:**
   - Dispatched `KEYCODE_MEDIA_PAUSE` and verified clean transition to `PAUSED(2)` state via `MediaButtonReceiver` / `MediaSession`.
   - Verified Now Playing screen (`05c_now_playing.png`) and expanded 10-band Equalizer / AutoEq panel (`08_equalizer_expanded.png`).

---

## 3. Desktop Playback Honest Status

- **JVM Desktop Modules (`:media-jvm`):** Unit tests pass (`11/11`).
- **Windows Portable Bundle (`PRVN-Music-17.0-Windows.zip`):** Launches GUI cleanly (`WorkingSet64 = 237.2 MB`), while `MpvLibrary` logs `libmpv native library not found` unless `./gradlew :composeApp:mpvSetupAll` is executed prior to bundling or `libmpv-2.dll` is present on system `PATH`.
- **macOS / Linux / iOS (`IosAudioSessionManager.swift`, `NowPlayingManager.swift`):** Source-level support present; physical playback unverified on Windows host due to missing macOS/Linux/Xcode toolchains.
