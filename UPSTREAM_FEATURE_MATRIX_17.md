# PRVN Music 17.0 — Upstream Feature Classification Matrix

Classification key:
- **IMPLEMENT**: Implemented or upgraded directly in PRVN Music `17.0` (`v17.0-staging`).
- **ALREADY IMPLEMENTED**: Present in prior PRVN Music releases (`v0.14`–`v0.16.2`) and retained/verified in `17.0`.
- **NEEDS ADAPTATION**: Adapted specifically for PRVN Music branding, multi-relay compatibility, or API constraints.
- **NOT LEGALLY OR TECHNICALLY AVAILABLE**: Restricted by external platform policy or API terms.
- **DEFERRED**: Source present / multiplatform target prepared, awaiting dedicated hardware build host or external credentials.

| Feature / Subsystem | Upstream Source | Classification | PRVN Music 17.0 Status & Notes |
| :--- | :--- | :--- | :--- |
| Compose `1.13.0`, Kotlin `2.5.0`, Ktor `3.6.2` stack | `693fff1a` | **IMPLEMENT** | Upgraded in `gradle/libs.versions.toml` across Android, KMP, and Desktop modules |
| Reorderable lyrics providers & Find Other Lyrics | `9b3944c8` | **IMPLEMENT** | `:lyricsService` (`LyricsSourceSearch.kt`, `KuGouLyricsParser.kt`, `NetEaseLyricsParser.kt`) + UI controls |
| 8-language lyrics romanization & word-by-word timing | `9b3944c8`, `e7c3e381` | **IMPLEMENT** | `AlphabetRomanizers.kt`, `BrahmicRomanizer.kt`, `WordTimedSourcesTest.kt` |
| Real audio analysis contribution (BPM, key, loudness, genre) | `49c12a23` | **IMPLEMENT** | `AudioAnalysisContributor.kt` + `AudioAnalysisBody.kt`, strictly factual on-device metadata |
| 10-band EQ, AutoEq profiles, Chorus/Flanger/Distortion/Crossfeed, Night Mode, Mono/Balance | `0659635a` | **IMPLEMENT** | Wired in audio pipeline + EQ settings (`08_equalizer_expanded.png`) |
| Block list, skip disliked, pause when muted, resume long tracks, sleep timer by song count | `0f3dc8cc` | **IMPLEMENT** | Integrated into queue and playback handlers |
| Secure DNS (`okhttp3-dnsoverhttps`), unified proxy, Downloaded only mode, Pause all / Retry | `ec775420` | **IMPLEMENT** | `:ktorExt` (`LanEngine`, `network`), Media quality settings |
| Analytics: top genres, listening sessions, custom date ranges, Shareable Listening Receipt | `e7c3e381` | **NEEDS ADAPTATION** | Adapted with PRVN identity & personal privacy hide toggles (`09_analytics.png`) |
| LAN cast, ListenBrainz, Libre.fm, teal.fm scrobbling, Skip AI artists in radio | `72c5a098`, `241135d9`, `15b28272` | **IMPLEMENT** | Modules `:lanCast`, `:listenbrainz`, `:librefm`, `:teal` integrated in `settings.gradle.kts` |
| Listen Together public/private discovery, search nomination & server-authoritative voting | PRVN v17.0 extension | **NEEDS ADAPTATION** | Added host relay server (`ListenTogetherHostServer`), deterministic tie-breaking, and `PRVN` capability gating for upstream v2 relays (`ListenTogetherSession.supportsPrvnExtensions()`) |
| PRVN 17 Unique Logos & Android Activity-Alias Switcher | PRVN `v0.14`–`v0.16` | **ALREADY IMPLEMENTED** | Preserved 17 exact logos (`V1 — Minimal Neon` default), `MainActivityAliasLogo01..17` verified on API 37 |
| Reduce Motion Accessibility Setting | `v17.0-staging` | **IMPLEMENT** | App-wide Reduce Motion toggle in Settings (`06b_reduce_motion.png`) |
| Spotify OAuth 2.0 PKCE & Web API `/v1` | `SpotifyOAuth.kt` | **NEEDS ADAPTATION** | Rebuilt strictly with RFC 7636 PKCE & Personal Dev Mode disclosure (`10_spotify_oauth.png`) |
| Spotify Canvas, Color Lyrics & raw DRM audio via Spotify API | `spclient` private API | **NOT LEGALLY OR TECHNICALLY AVAILABLE** | Disabled honestly in `SpotifyOAuth.capabilityMatrix()`; replaced with LRCLIB/BetterLyrics/Animated Artwork |
| Promotional star / donation / upstream footer dialogs | Upstream / Template | **NEEDS ADAPTATION** | Suppressed unwanted promotional dialogs while retaining required GPL-3.0 upstream credit |
| Native macOS / Linux / iOS binary releases | Desktop / `iosApp` | **DEFERRED** | Windows portable bundle built & verified; macOS, Linux, and iOS binaries require native macOS/Linux/Xcode runners (`Info.plist` synced to `17.0` / `23`) |
| Bundled Windows `libmpv-2.dll` inside zip | `:composeApp:mpvSetupAll` | **DEFERRED** | Windows GUI launches cleanly; audio playback requires external/pre-fetched `libmpv-2.dll` |
