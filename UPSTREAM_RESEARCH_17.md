# PRVN Music 17.0 — Upstream Research Report

**Product:** PRVN Music (`17.0`, Build `23`, `com.prvn.music`)  
**Repository:** https://github.com/pritam-79/PRVN-Music (`v17.0-staging` branch)  
**Upstream Reference:** https://github.com/maxrave-dev/SimpMusic (inspected through commit `72c5a098`, 2026-12-20, SimpMusic `2.9.0` line)  

---

## 1. Upstream Release & Commit Scope Observed

Inspection of the upstream commit log (`simpmusic_commits_100.txt`) through commit `72c5a098` (`2026-12-20`) covered SimpMusic `2.6.0` -> `2.7.0` -> `2.8.0` -> `2.9.0`:

| Commit | Date (UTC) | Upstream Area | Summary |
| :--- | :--- | :--- | :--- |
| `72c5a098` | 2026-12-20 | `batch-6-7` | LAN cast (`:lanCast`), Android Auto pins & car lights, Libre.fm (`:librefm`) and teal.fm (`:teal`) scrobbling, feature tips |
| `36a4e3b4` / `a48c6881` | 2026-12-18..19 | `2.9.0` Release | Release bump to `2.9.0`, Help & feedback settings section |
| `04b39c5f` | 2026-12-16 | Desktop ProGuard | Rebuilt stack maps after ProGuard 7.7/7.8 Java 25 bytecode updates |
| `49c12a23` | 2026-12-16 | Audio Analysis | `AudioAnalysisBody` transmission to SimpMusic Lyrics server |
| `e7c3e381` | 2026-12-15 | Analytics & Lyrics | Top genres, listening sessions, custom date range, Share as image, endless queue fixes, NetEase & KuGou word timing |
| `ec775420` | 2026-12-14 | Network & Downloads | Secure DNS (`okhttp3-dnsoverhttps`), unified proxy routing, Downloaded music only, Media quality page, Pause all / Retry, pause when muted |
| `0659635a` | 2026-12-13 | Audio DSP | Saved EQ presets, per-output curves, Chorus, Flanger, Distortion, Crossfeed, Night Mode, Mono/Balance |
| `826c5d9d` | 2026-12-13 | Player Perf | Stopped unnecessary Now Playing frame redraws, single-pass backdrop blur, Desktop narrow-window fix |
| `0f3dc8cc` | 2026-12-13 | Playback Intelligence | Block list, skip disliked, pause when muted, resume long tracks, sleep timer by songs, recognition history |
| `9b3944c8` | 2026-12-12 | Lyrics Engine | Lyrics sources sheet (reorderable), Find Other Lyrics per-song override, 3 additional word-timed sources, 8-language romanization, app-wide lyrics text size |
| `693fff1a` / `2c8fe970` | 2026-12-11 | Core Stack | Kotlin `2.5.0`, Compose Multiplatform `1.13.0`, KSP `2.3.15`, `kotaml 0.114.0`, `haze 2.2.0`, `backdrop 2.0.2` |
| `be0b1980` | 2026-12-10 | UI / Liquid Glass | Liquid Glass slider & look controls |
| `241135d9` / `15b28272` | 2026-12-08 | Scrobbling & Calendar | ListenBrainz (`:listenbrainz`), keyless lyrics translation, listening calendar & milestones, skip AI artists |
| `eab06398` / `a6ab3051` | 2026-11..12 | Listen Together | Missing display name guidance, room QR codes and links |
| `02c0f663` | 2026-11-26 | Launcher & Theme | Selectable Android icon support and AMOLED theme restoration |

---

## 2. Platform, Media3 & Spotify Research

1. **Android 17 (`compileSdk 37.2` / `targetSdk 37`) & 16 KB ELF Page Alignment:**
   - Required aligning `androidApp/build.gradle.kts` (`compileSdk { version = release(37) { minorApiLevel = 2 } }`) with `androidx.compose` / Compose `1.13.0` / Coil `3.7.0` SDK expectations.
   - Android 15+/17 16 KB page-size requirements verified directly across all 18 `arm64-v8a` and 18 `x86_64` native libraries bundled in the universal APK via `llvm-readelf`.
   - Foreground `SimpleMediaService` (`mediaPlayback` foreground service type) and Android 17 background-audio restrictions verified on Android 17 emulator (`API 37`), confirming uninterrupted playback with `mWakefulness=Asleep` and clean hardware media button handling.
2. **Spotify Developer Platform Restrictions:**
   - Official Spotify Web API enforces OAuth 2.0 Authorization Code with PKCE (RFC 7636) for public clients without embedded `client_secret`.
   - Personal Development Mode caps allowlisted users (5 users) until Extended Quota / Business approval is granted by Spotify.
   - Private `spclient` Canvas and Color Lyrics endpoints as well as raw DRM audio streams are not available to third-party Web API clients and are clearly reported as unsupported in UI and code (`SpotifyOAuth.capabilityMatrix()`).
3. **GPL-3.0 & Attribution Obligations:**
   - All GPL-3.0 notices (`LICENSE`, `LICENSES_AND_ATTRIBUTION.md`, Metrolist/SimpMusic/NewPipe/PipePipe/YMusic attribution, and the Settings attribution footer) are retained intact while user-facing product identity, package ID (`com.prvn.music`), and promotional dialog suppression are enforced for PRVN Music.
