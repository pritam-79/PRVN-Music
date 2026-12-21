package com.maxrave.domain.manager

/** DataStore preference keys for official Spotify OAuth 2.0 PKCE session persistence. */
object SpotifyPrefs {
    const val CLIENT_ID = "spotify_oauth_client_id"
    const val ACCESS_TOKEN = "spotify_oauth_access_token"
    const val REFRESH_TOKEN = "spotify_oauth_refresh_token"
    const val EXPIRES_AT_MS = "spotify_oauth_expires_at_ms"
    const val USER_ID = "spotify_oauth_user_id"
    const val DISPLAY_NAME = "spotify_oauth_display_name"
    const val PRODUCT_TIER = "spotify_oauth_product_tier"
    const val ACCESS_MODE = "spotify_oauth_access_mode"
}
