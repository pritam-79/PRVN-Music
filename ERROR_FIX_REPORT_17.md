# PRVN Music 17.0 — Error Fix Report

All code-level defects identified in [ERROR_AUDIT_17.md](file:///D:/workspaces/PRVN-Music/ERROR_AUDIT_17.md) were resolved and verified with rebuilt binaries, unit/integration suites, and Android 17 emulator re-testing.

---

## Verified Fixes

1. **`ERR-01` (`androidApp/proguard-rules.pro`):**
   - Added `-dontwarn java.lang.management.ManagementFactory` and `-dontwarn java.lang.management.RuntimeMXBean`.
   - Verified `:androidApp:bundleRelease` and `:androidApp:assembleRelease` R8 minification succeed (`EXIT 0`).

2. **`ERR-02` (`androidApp/build.gradle.kts:20`):**
   - Configured `compileSdk { version = release(37) { minorApiLevel = 2 } }`.
   - Verified full Android debug/release compilation and `aapt2 dump badging` (`platformBuildVersionCode='37'`).

3. **`ERR-03` & `ERR-05` (`ListenTogetherSession.kt`, `CommunityVotingIntegrationTest.kt`):**
   - Added `supportsPrvnExtensions()` (`serverVersion.startsWith("PRVN", ignoreCase = true)`) guarding `refreshPublicRooms`, `updateRoomVisibility`, `syncBlocklist`, `playWinningCandidate`, initial `LIST_PUBLIC_ROOMS`, and `unknown_message_type` handling for optional extensions.
   - Fixed `pump = launch(start = CoroutineStart.UNDISPATCHED) { client.events.collect(::onEvent) }` so `Connected` events are never dropped on fast connections.
   - Verified by `CommunityVotingIntegrationTest > legacyUpstreamV2RelayDoesNotEmitExtensionErrors` (JVM WebSocket test) and live emulator connection to `PRVN Community Relay · 2` (`07b_listen_together_connected.png`, `07c_listen_together_room.png` creating room `L7E8 R6GX` with zero red error banner).

4. **`ERR-04` (`ListenTogetherPlaybackBridge.kt` & `MessageCodec.kt`):**
   - Fixed `MERGING_DATA_TYPE` import and `SimpleMediaState.Ready` reference; added `LEAVE_ROOM` and `CLIENT_CAPABILITIES` branches to `decodePayload`.
   - Verified `:listenTogether:jvmTest` (`18` tests, `0` failures, `2` `@Ignore` skips) and `:composeApp:jvmTest` (`116` tests, `0` failures).

5. **`ERR-06` (`composeApp/src/commonMain/composeResources/values/strings.xml:219`):**
   - Replaced `"You\'re Up to Date"` with `"You're Up to Date"`.
   - Verified visually on rebuilt APK (`12b_updater_up_to_date.png`).

6. **`ERR-07` (`SpotifyLoginScreen.kt:261-276`):**
   - Configured explicit `ButtonDefaults.buttonColors(disabledContainerColor = surfaceVariant, disabledContentColor = onSurfaceVariant)` and removed hardcoded `color = onPrimary` on `Text`.
   - Verified visually on rebuilt APK (`10_spotify_oauth.png`).
