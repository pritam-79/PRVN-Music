# PRVN Music 17.0 (Build 23) — Release Notes

**Application:** PRVN Music (`com.prvn.music`)  
**Developer:** Pritam (`pritam-79`)  
**Version:** `17.0` (Android `versionCode 23`, upgraded cleanly above `v0.16.2` Build `22`)  
**Targets:** Android `8.0+` through **Android 17 (API 37, 16 KB ELF page-aligned)** & Windows (`x86_64` Portable UI Bundle)

---

## Highlights in PRVN Music 17.0

### Android 17 & Playback Hardening
- Updated Android `compileSdk` (`37.2`) and `targetSdk` (`37`) with full 16 KB native library ELF alignment (`18/18` `arm64-v8a` and `18/18` `x86_64` `.so` libraries).
- Hardened foreground `MediaSessionService` background audio (`SimpleMediaService`) verified during screen-off playback (`mWakefulness=Asleep`) and hardware media-key transitions on Android 17.

### Lyrics, Audio Engineering & Playback Intelligence
- Added reorderable lyrics sources, word-by-word KuGou/NetEase timing parsers, **Find Other Lyrics** per-track overrides, 8-language romanization, and app-wide lyrics text-size scaling.
- Integrated `AudioAnalysisContributor` for factual BPM, key, loudness, duration, and genre metadata.
- Expanded DSP controls: 10-band EQ presets, per-output profiles, AutoEq headphone curves, Chorus, Flanger, Distortion, Crossfeed, Night Mode, Mono/Balance, block lists, skip disliked, pause when muted, long-track resume, and sleep timer by duration or song count.

### Listen Together & Community Voting
- Upgraded with public/private room discovery, inline track nomination search, server-authoritative community voting & deterministic tie-breaking, host playback permission modes (**Host Only**, **Everyone**, **Approved**), blocklists, automatic reconnect, and capability gating so upstream v2 community relays connect with zero error banners.

### Official Spotify Web API (OAuth 2.0 PKCE)
- Replaced deprecated/unofficial login paths with standards-compliant OAuth 2.0 PKCE (`S256`) using user or build `SPOTIFY_CLIENT_ID`, zero embedded client secret, and transparent Personal Development Mode & API capability reporting.

### Analytics, Listening Receipts & Accessibility
- Real local listening history analytics (top songs, artists, albums, genres, listening sessions, custom date ranges) with shareable PRVN **Listening Receipts** and privacy toggles.
- Added **Reduce Motion** toggle alongside Classic, Material 3 Expressive, and Apple Music-inspired players plus Dark, Light, Static, Liquid Glass, and AMOLED themes.

### Exact PRVN Logo Collection & Updater Polish
- Preserved all 17 unique official reference logos with **V1 — Minimal Neon** as default, single **V6 — Liquid Glass (Special)** entry, live `Activity-Alias` launcher icon switching surviving restarts and in-place upgrades, fixed `"You're Up to Date"` dialog copy, and restored high-contrast OAuth button styling.

---

## Upgrade & Checksums

Upgrading from `v0.16.2` installs cleanly in place (`PRVN-Music-17.0-Android-ARM64.apk` / `PRVN-Music-17.0-Android-Universal.apk`) preserving all libraries, playlists, downloads, and selected launcher icons. Full SHA-256 verification sums are recorded in `Builds/CHECKSUMS.txt` and `update.json`.
