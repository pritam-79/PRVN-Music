# PRVN Music

<div align="center">
  <img src="assets/branding/prvn_music_logo.png" width="140" height="140" alt="PRVN Music Logo (Minimal Neon)" />
  <h2>PRVN Music 17.0</h2>
  <p><strong>Developed by Pritam — High-Fidelity Multiplatform Streaming, Synchronized Lyrics, Community Voting in Listen Together, Real Audio Analysis, Music Analytics Receipts &amp; Native In-App Updates</strong></p>

  <p>
    <a href="https://github.com/pritam-79/PRVN-Music/releases/tag/v17.0"><img src="https://img.shields.io/badge/Release-v17.0-A855F7?style=for-the-badge&logo=android&logoColor=white" alt="Release v17.0" /></a>
    <a href="https://github.com/pritam-79/PRVN-Music/releases/tag/v17.0"><img src="https://img.shields.io/badge/Build-23-06B6D4?style=for-the-badge" alt="Build 23" /></a>
    <a href="https://github.com/pritam-79/PRVN-Music/blob/main/LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge" alt="License GPL-3.0" /></a>
    <a href="https://github.com/pritam-79/PRVN-Music"><img src="https://img.shields.io/badge/Platform-Android%2017%20%7C%20Windows%20%7C%20KMP-purple?style=for-the-badge" alt="Multiplatform" /></a>
  </p>
</div>

---

## What's New in PRVN Music 17.0 (Build 23)

PRVN Music 17.0 integrates upstream SimpMusic 2.8.0–2.9.0 advancements atop the PRVN codebase while hardening Android 17 (API 37) background playback, community Listen Together rooms, official Spotify OAuth 2.0 PKCE, and all 17 exact reference logos:

- **Android 17 (API 37 / 16 KB ELF Page-Aligned) & Media3 1.11.1:** Full compileSdk `37.2` / targetSdk `37`, 16 KB page-size alignment verified across all 18 native `.so` libraries per ABI (`arm64-v8a` & `x86_64`), and foreground `MediaSessionService` background-audio hardening tested on Android 17.
- **Lyrics & Audio Engineering Upgrade:** Reorderable lyrics providers, word-by-word sources (`KuGou`, `NetEase`, `LRCLIB`, `BetterLyrics`, `SimpMusic Lyrics`), **Find Other Lyrics** per-track override, 8-language romanization, app-wide lyrics text-size scaling, real `AudioAnalysisBody` track analysis (BPM, key, loudness, duration, genre), 10-band EQ + AutoEq profiles, Chorus/Flanger/Distortion/Crossfeed, Night Mode, Mono/Balance, and song/duration sleep timers.
- **Listen Together Community Voting & Relay Compatibility:** Public & private room discovery, inline track search/nomination, server-authoritative community voting with deterministic tie-breaking, host playback permission modes (**Host Only**, **Everyone**, **Approved**), blocklists, automatic reconnect, and capability gating for compatibility with legacy upstream v2 relays.
- **Official Spotify Web API (OAuth 2.0 PKCE):** Removed unofficial TOTP/spclient workarounds; rebuilt around RFC 7636 PKCE (`prvnmusic://spotify-auth` and `http://127.0.0.1:43821/spotify-callback`) with transparent capability & Personal Dev Mode reporting.
- **Music Analytics & Listening Receipts:** Real listening history tracking, top genres/sessions/dates, and shareable **Listening Receipt** cards with toggleable personal privacy controls and zero fabricated telemetry.
- **Appearance, Reduce Motion & Accessibility:** Classic, Material 3 Expressive, and Apple Music-inspired players; Static, Liquid Glass, and AMOLED themes with cyber-neon accents (`#0B0E14`, `#A855F7`, `#06B6D4`); plus app-wide **Reduce Motion** support.
- **17 Exact PRVN Reference Logos:** Restored all 17 unique designs cleanly (`V1 — Minimal Neon` default, unique `V6 — Liquid Glass (Special)`, zero duplication) with live Android `Activity-Alias` launcher icon switching persisted across restarts and in-place upgrades.
- **Native In-App Updater & Play Protect Hardening:** Direct HTTPS downloads via `FileProvider`, SHA-256 + package + certificate validation before native installation, zero promotional popups, and consistent **PRVN Music — Developed by Pritam** branding alongside full GPL-3.0 upstream notices.

---

## Core Feature Highlights

### 1. Three Immersive Player Styles
- **Classic Player:** Minimalist, clean controls with smooth gestures and waveform seekbar.
- **Material 3 Expressive Player:** Google's expressive fluid motion system with responsive color extraction.
- **Apple Music-Inspired Player:** Elegant frosted liquid-glass backdrop, floating capsule controls, and synchronized lyrics overlay.

### 2. Audio Engineering & DSP
- **10-Band Graphic Equalizer:** Precision frequency manipulation with custom user presets.
- **AutoEq Headphone Profiles:** Integrated correction profiles for hundreds of audiophile headphone models.
- **AutoMix & Gapless Playback:** Seamless transitions with BPM matching and key detection.
- **Volume Normalization (ReplayGain):** Consistent loudness across diverse music catalogs.

### 3. Advanced Synced Lyrics
- Word-by-word synchronized karaoke lyrics.
- Real-time lyrics romanization (Japanese Furigana/Romaji, Korean Romaja, Chinese Pinyin, Cyrillic).
- Dual-engine lyrics translation and user timing offsets (±100ms adjustments).
- Shareable lyrics quote cards.

### 4. Group Listening (Listen Together)
- **Real-Time Synchronized Playback:** Join or host listening rooms using intuitive 4-digit room codes or custom WebSocket servers (`wss://`).
- **Low-Latency Sub-500ms Synchronization:** Real-time drift correction, monotonic clock calibration, and network latency compensation across all connected devices.
- **Collaborative Queue Management:** Listeners can suggest songs and upvote queued tracks, letting the room collectively decide upcoming music.
- **Full Host Governance:** Automatic join approvals or manual approval prompts, member kicking, host transfer, and persistent user blocklisting.
- **Cross-Platform Support:** Effortlessly synchronize music across Android phones, tablets, and Desktop computers.

---

## Downloads & Distribution

| Package | Target Platform | Architecture | Status |
| :--- | :--- | :--- | :--- |
| `PRVN-Music-17.0-Android-ARM64.apk` | Android 8.0+ (API 26–37) | `arm64-v8a` | **Recommended** |
| `PRVN-Music-17.0-Android-Universal.apk` | Android 8.0+ (API 26–37) | Universal (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | Verified on API 37 |
| `PRVN-Music-17.0-Android-armeabi-v7a.apk` | Android 8.0+ | `armeabi-v7a` | Available |
| `PRVN-Music-17.0-Android-x86_64.apk` | Android 8.0+ / Emulators | `x86_64` | Available |
| `PRVN-Music-17.0-Android.aab` | Google Play App Bundle | Multi-ABI | Release |
| `PRVN-Music-17.0-Windows.zip` | Windows 10/11 | `x86_64` | Portable GUI Bundle (`libmpv` external/optional setup) |
| `PRVN Music` macOS / Linux / iOS (`Info.plist` `17.0`) | macOS / Linux / iOS | KMP targets | Source ready (requires native macOS/Linux/Xcode build host) |

### Installation, Windows Desktop & Launcher Icon Notes
- **Launcher Caching:** Switching the app icon in **Settings → Theme / Interface → App icon** updates Android `PackageManager` (`ActivityAlias`) immediately. Some OEM launchers take a few seconds to refresh icon bitmaps from their cache.
- **Upgrade Continuity:** Upgrading in place from v0.16.2 (`versionCode 22`) to PRVN Music 17.0 (`versionCode 23`) preserves playlists, downloads, settings, active launcher icon alias, and user data.
- **Windows Portable Bundle:** `PRVN-Music-17.0-Windows.zip` launches the full Compose Desktop UI and GitHub update checker out of the box; desktop audio playback via `libmpv` requires running `./gradlew :composeApp:mpvSetupAll` prior to bundling or having `libmpv-2.dll` on the system path.

---

## Architecture & Open Source Attribution
PRVN Music is built using **Kotlin Multiplatform** and **Compose Multiplatform**. It builds upon the open-source foundation of [SimpMusic](https://github.com/maxrave-dev/SimpMusic) by Tuan Minh Nguyen Duc (maxrave-dev) licensed under **GNU General Public License v3.0 (GPL-3.0)**.
