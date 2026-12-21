# PRVN Music 17.0 — Android Launcher Icon Switching Test Report

**Implementation:** [LauncherIcon.android.kt](file:///D:/workspaces/PRVN-Music/composeApp/src/androidMain/kotlin/com/maxrave/simpmusic/expect/LauncherIcon.android.kt) + `MainActivityAliasLogo01`..`17` in [AndroidManifest.xml](file:///D:/workspaces/PRVN-Music/androidApp/src/main/AndroidManifest.xml)  
**Test Device:** `emulator-5554` (`Medium_Phone_API_37.0`, Android 17 / API 37, Pixel Launcher)

---

## Executed Test Matrix

| Test Case | Verification Method & Evidence | Observed Outcome |
| :--- | :--- | :--- |
| **Default Icon on Clean Install** | Inspected `AndroidManifest.xml`: `MainActivityAliasLogo01` (`android:enabled="true"`), `02..17` (`android:enabled="false"`). Verified on emulator | **PASS** — Single `PRVN Music` (`V1 — Minimal Neon`) launcher entry |
| **Switch to Alternative Icon (`V6 — Equalizer`)** | Selected `prvn_logo_12` in App Icon selector; captured Pixel Launcher All Apps (`04a_launcher_alt_icon.png`) and inspected `cmd package query-activities` | **PASS** — Only `com.prvn.music/.MainActivityAliasLogo12` enabled; zero duplicate icons; launches app when tapped |
| **Upgrade Persistence (`v0.16.2` -> `17.0`)** | Ran `adb -s emulator-5554 install -r PRVN-Music-17.0-Android-Universal.apk` while `.MainActivityAliasLogo12` was active; queried launcher activities and launched splash (`cur_v2.png`) | **PASS** — `.MainActivityAliasLogo12` survived upgrade intact (`cur_v2.png` rendered V6 Equalizer splash and All Apps preserved V6 Equalizer) |
| **Restore Default (`Reset` button)** | Opened Settings -> App Icon (`03_app_icon_selector_v2.png`), tapped `Reset`, queried `cmd package query-activities` | **PASS** — Immediately switched to `com.prvn.music/.MainActivityAliasLogo01` only |
| **Persistence Across Cold Restart** | Ran `am force-stop com.prvn.music` -> `monkey -p com.prvn.music`, re-queried `cmd package query-activities`, opened Pixel Launcher All Apps (`04b_launcher_v1_neon_restored.png`) | **PASS** — Only `com.prvn.music/.MainActivityAliasLogo01` active; Pixel Launcher displays `V1 — Minimal Neon` without duplicating entries |

---

## Android Launcher Caching & Activity Behavior Notes

- `LauncherIcon.android.kt` enables the target `activity-alias` (`PackageManager.DONT_KILL_APP`) **before** disabling previously active aliases so the launcher shortcut is never temporarily removed from home screens.
- `MainActivity` itself remains in `COMPONENT_ENABLED_STATE_DEFAULT` (`exported="true"` with deep-link/media filters), preserving notification actions and playback services.
- When disabling the currently active root launcher alias, Android's `ActivityManager` may close the UI activity task after `setComponentEnabledSetting`; OEM launchers (Samsung One UI, Xiaomi HyperOS, OPPO/Realme/Vivo, Pixel Launcher) update `PackageManager` immediately, while visual icon redraw on home/drawer grids can take several seconds depending on launcher icon cache refresh intervals.
- **Physical OEM Hardware Caveat:** Non-Pixel OEM launchers (Samsung, Xiaomi/POCO, OnePlus, OPPO, Vivo, Motorola, Infinix/Tecno) were not physically available on this Windows host; Android-standard `PackageManager` `activity-alias` switching relies on AOSP platform behavior documented across Android 8–17.
