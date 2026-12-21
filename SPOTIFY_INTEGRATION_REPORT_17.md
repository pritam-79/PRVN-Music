# PRVN Music 17.0 — Spotify Integration Report

**Module:** `core/service/spotify`  
**Screen:** [SpotifyLoginScreen.kt](file:///D:/workspaces/PRVN-Music/composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/ui/screen/login/SpotifyLoginScreen.kt)  
**Deep Links & Callbacks:** `prvnmusic://spotify-auth` (Android / Mobile), `http://127.0.0.1:43821/spotify-callback` (Desktop loopback)

---

## 1. Architecture & Policy Compliance (`SpotifyOAuth`, `SpotifyConfig`)

PRVN Music `17.0` replaces legacy/unofficial authentication helpers with an official OAuth 2.0 Authorization Code with PKCE (`S256`, RFC 7636) flow in `SpotifyOAuth`:
- **No Client Secret Embedded:** `SpotifyConfig` (`spotifyBuildClientId()`) accepts only an optional build-time public `SPOTIFY_CLIENT_ID` from `local.properties` or environment variables, plus user-supplied Client ID entry in Settings (`^[A-Za-z0-9]{16,64}$`).
- **CSPRNG Security:** Generates fresh `code_verifier` (`S256` challenge) and CSRF `state` per session; rejects state mismatches cleanly with `SpotifyAuthException`.
- **Token Lifecycle & Retry:** Supports RFC 6749 `refresh_token` grants and bounded HTTP 429 backoff (`MAX_429_RETRY_DELAY_MS = 5_000L`).
- **Scopes:** `user-read-private user-read-email playlist-read-private playlist-read-collaborative`.

---

## 2. Capability & Tier Transparency Matrix

`SpotifyOAuth.capabilityMatrix()` and `SpotifyLoginScreen.kt` explicitly inform the user of current Spotify Developer Platform limits:

| Capability | Status in 17.0 | Technical & Policy Basis |
| :--- | :---: | :--- |
| OAuth 2.0 PKCE Sign-In & Refresh | **Supported** | Official `accounts.spotify.com` PKCE with Personal Dev Mode Client ID (`5`-user allowlist unless Extended Quota/Business approved) |
| Profile, Track Search & Playlist Metadata (`/v1`) | **Supported** | Official `api.spotify.com/v1` endpoints (`WebApiModels.kt`) |
| Spotify Canvas & Color Lyrics | **Unsupported** | Restricted to private `spclient` endpoints; PRVN uses LRCLIB, BetterLyrics, SimpMusic Lyrics, and Animated Artwork |
| Direct DRM Audio Streaming | **Unsupported** | Spotify Web API does not expose raw DRM audio streams to third-party clients |

---

## 3. Verification Status

- **Unit Tests:** `:spotify:jvmTest` passed (`2` suites, `5` tests, `0` failures, executed in `task-15653`).
- **UI Verification:** Verified rebuilt `PRVN-Music-17.0-Android-Universal.apk` on `emulator-5554` (`10_spotify_oauth.png`), confirming high-contrast disabled state for `"Sign in with Spotify (PKCE)"` when Client ID is empty and clear disclosure text.
- **Live Spotify OAuth Account Exchange:** **Pending / Blocked by External Developer Credentials** — no production Spotify Developer `SPOTIFY_CLIENT_ID` is bundled into public source code. End users or the repository owner can configure a personal Client ID directly in **Log in to Spotify** (`Settings`) or via `SPOTIFY_CLIENT_ID`.
