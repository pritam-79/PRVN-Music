package com.maxrave.spotify

/**
 * Stores the optional build-time Spotify application Client ID configured via `SPOTIFY_CLIENT_ID`
 * in `local.properties` or environment variables.
 *
 * No Client Secret is ever stored or embedded in PRVN Music; authentication uses OAuth 2.0 PKCE
 * (RFC 7636) for public clients, and end users may also supply their own Spotify Developer Client ID
 * in Personal Development Mode via Settings.
 */
private var buildClientId: String = ""

fun configSpotify(defaultClientId: String) {
    buildClientId = defaultClientId.trim()
}

fun spotifyBuildClientId(): String = buildClientId
