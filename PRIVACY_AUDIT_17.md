# PRVN Music 17.0 — Privacy Audit Report

**Scope:** Telemetry, listening history, analytics, OAuth credentials, Listen Together data exposure, and user controls.

---

## 1. Telemetry & Crash Reporting

- **FOSS Variant Isolation (`androidApp/build.gradle.kts`):** `if (isFullBuild)` links `:crashlytics` (Sentry), whereas FOSS builds swap in `:crashlytics-empty`.
- **Auto-Init Disabled (`AndroidManifest.xml:571`):** `io.sentry.auto-init` is set to `false` so initialization stays under application control in [SimpMusicApplication.kt](file:///D:/workspaces/PRVN-Music/androidApp/src/main/java/com/maxrave/simpmusic/SimpMusicApplication.kt) rather than running unguarded at process startup.
- **No Unwanted Third-Party Promotional Popups:** Upstream donation/star prompts and promotional dialogs are removed; About page and GitHub links remain user-initiated in Settings.

---

## 2. Analytics, Audio Analysis & User-Controlled Privacy

- **Real Local History Tracking:** Local listening statistics and Listening Receipts (`09_analytics.png`, `cur_s_v2.png`) derive exclusively from user-controlled `Local tracking listening history` stored on device; zero fabricated counts or financial/payment mock data appear on shareable receipts.
- **Audio Analysis Contribution (`AudioAnalysisContributor.kt`):**
  - Strictly gated behind user setting `dataStoreManager.helpBuildLyricsDatabase` (`== TRUE`) and bypassed automatically when `AppNetwork.current.offlineOnly` is true.
  - Sends only track-level acoustic attributes (`videoId`, `hl`, `loudnessDb`, `lengthSeconds`, `bpm`, `musicKey`, `keyScale`, `genres`), never user identifiers.

---

## 3. OAuth, Deep Links & Listen Together Data Hygienes

- **Spotify PKCE (`SpotifyOAuth.kt`):** No Client Secret embedded; `code_verifier` and CSRF `state` live only in-memory during active authorization.
- **Listen Together Blocklists & Rooms:** Room display name is explicitly entered/visible in UI (`Display name — The name everyone in the room sees`), and optional blocklist / PRVN extension frames are only transmitted when connected to a `PRVN` server (`supportsPrvnExtensions()`).
- **Redacted HTTP Curl Logs:** Verified in desktop startup log (`X-Goog-Authuser: <redacted>`), avoiding header credential leakage in logger output.
