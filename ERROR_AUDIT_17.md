# PRVN Music 17.0 — Error Audit Report

**Scope:** Compile-time, ProGuard/R8, protocol/unit tests, runtime emulator logcat, UI contrast/strings, and desktop JVM launch diagnostics discovered during the PRVN Music `17.0` upgrade.

---

## Summary of Audited Issues

| ID | Subsystem | Symptom Observed | Severity | Outcome |
| :--- | :--- | :--- | :--- | :--- |
| **ERR-01** | `androidApp` R8 Minification | R8 release task failed referencing JVM MXBean classes (`java.lang.management.ManagementFactory`, `RuntimeMXBean`) pulled from shared KMP/Desktop deps | Critical | **Fixed** (`proguard-rules.pro` `-dontwarn` rules) |
| **ERR-02** | `androidApp` SDK Target | `compileSdk` mismatch prevented compilation against `android-37.2` artifacts used by Compose `1.13.0` / Coil `3.7.0` / `:lanCast` | Critical | **Fixed** (`compileSdk` minorApiLevel `2`) |
| **ERR-03** | Listen Together Client (`ListenTogetherSession`) | Connecting to upstream legacy `v2` community relay (`metroserverx.meowery.eu`) emitted `"Unknown message type: update_blocklist"` banner (`07f_lt_voting_queue.png`) and sent PRVN-only frames unconditionally | High | **Fixed** (`supportsPrvnExtensions()` capability gate) |
| **ERR-04** | Listen Together Protocol / Bridge | `ListenTogetherPlaybackBridge.kt` duplicate `MERGING_DATA_TYPE` import + `SimpleMediaState.Ready` reference mismatch; `MessageCodec.decodePayload` missing `LEAVE_ROOM` and `CLIENT_CAPABILITIES` | Critical | **Fixed** |
| **ERR-05** | Listen Together Concurrency | `ListenTogetherSession.connect()` launched `client.events.collect` on default dispatcher without `CoroutineStart.UNDISPATCHED`, creating a race where fast localhost handshakes could emit `Connected` before collection started (`CommunityVotingIntegrationTest`) | High | **Fixed** |
| **ERR-06** | Updater UI String | `"You're Up to Date"` rendered literal backslash `You\'re Up to Date` from `values/strings.xml:219` | Medium | **Fixed** |
| **ERR-07** | Spotify OAuth UI Contrast | `"Sign in with Spotify (PKCE)"` disabled button rendered faint text when Client ID field was empty in `SpotifyLoginScreen.kt` | Medium | **Fixed** (`disabledContainerColor` / `disabledContentColor`) |
| **ERR-08** | Windows Desktop `MpvPlayerAdapter` | Launching `PRVN Music.exe` / `MainKt` from `PRVN-Music-17.0-Windows.zip` logs `Error: (MpvLibrary) libmpv native library not found` and notification warning without installer shortcut | Known / Open | **Documented honestly** (requires pre-bundling `:composeApp:mpvSetupAll` or system `libmpv-2.dll`) |
| **ERR-09** | Legacy Upstream Attribution Footer in Settings | Settings bottom footer still renders `@2026 PRVN Music v17.0 / maxrave-dev` | Info | **Preserved intentionally** as upstream attribution |
