# PRVN Music 17.0 — Regression & Test Verification Report

**Execution Command (Post-Final-Edit, `--rerun-tasks`):**
```powershell
.\gradlew.bat :common:jvmTest :domain:jvmTest :ktorExt:compileKotlinJvm :lyricsService:jvmTest :listenbrainz:jvmTest :teal:jvmTest :kotlinYtmusicScraper:jvmTest :listenTogether:jvmTest :spotify:jvmTest :data:jvmTest :media-jvm:test :media3:testDebugUnitTest :composeApp:jvmTest :androidApp:testDebugUnitTest --rerun-tasks --max-workers=4 --console=plain
```
**Result:** `BUILD SUCCESSFUL in 29m 1s` (`368 actionable tasks: 368 executed`, `EXIT 0`)

---

## Exact XML Test Suite Breakdown (`settings.gradle.kts` Modules Only)

| Module | Test Suites | Executed Tests | Failures / Errors | Skipped |
| :--- | :---: | :---: | :---: | :---: |
| `core\common` | 0 | 0 | 0 | 0 |
| `core\domain` | 13 | 100 | 0 | 0 |
| `core\data` | 10 | 83 | 0 | 0 |
| `core\media\media-jvm` | 2 | 11 | 0 | 0 |
| `core\media\media3` | 5 | 30 | 0 | 0 |
| `core\service\kotlinYtmusicScraper` | 5 | 29 | 0 | 0 |
| `core\service\listenbrainz` | 1 | 5 | 0 | 0 |
| `core\service\lyricsService` | 5 | 60 | 0 | 0 |
| `core\service\listenTogether` | 7 | 18 | 0 | 2 (`@Ignore` live relay tests) |
| `core\service\spotify` | 2 | 5 | 0 | 0 |
| `core\service\teal` | 1 | 2 | 0 | 0 |
| `composeApp` | 18 | 116 | 0 | 0 |
| `androidApp` | 0 (`NO-SOURCE`) | 0 | 0 | 0 |
| **TOTAL** | **69** | **459** | **0** | **2** |

*Note:* The 2 skipped tests in `core\service\listenTogether` (`LiveRoomSyncTest`) carry `@Ignore` against external `wss://metroserverx.meowery.eu/ws` to avoid CI network flakiness; local integration over real WebSockets is covered by `CommunityVotingIntegrationTest`. `androidApp` had `testDebugUnitTest NO-SOURCE` (Android tests run in `:media3:testDebugUnitTest` and `:composeApp:jvmTest`). Unsupported host targets (`iosSimulatorArm64Test`) are disabled on `windows-x86_64`.

---

## Android 17 Emulator & Windows Regression Checks (Post-Rebuild)

1. **In-Place Upgrade (`v0.16.2` Build 22 -> `17.0` Build 23):** Passed via `adb install -r` on `emulator-5554` (Android 17, API 37). App data and custom active launcher alias (`.MainActivityAliasLogo12`) persisted across upgrade.
2. **Icon Reset & Persistence (`V1 — Minimal Neon`):** Resetting icon in App Icon screen restored **only** `com.prvn.music/.MainActivityAliasLogo01`, persisted across `am force-stop` + `monkey` cold relaunch, and rendered cleanly in Pixel Launcher All Apps (`04b_launcher_v1_neon_restored.png`).
3. **Post-Rebuild UI Verification:** Verified `12b_updater_up_to_date.png`, `10_spotify_oauth.png`, `07b_listen_together_connected.png`, and `07c_listen_together_room.png` against the rebuilt `17.0` APK.
4. **Windows Desktop Smoke Check:** `MainKt` launches cleanly from `PRVN Music` distributable (`WorkingSet64 = 237.2 MB`, issues GitHub `releases/latest` check) with expected `libmpv` external native library warning when `mpvSetupAll` is omitted.
