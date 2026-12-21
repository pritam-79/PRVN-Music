package com.maxrave.spotify

import com.maxrave.spotify.auth.SpotifyAuthException
import com.maxrave.spotify.auth.SpotifyCapabilityStatus
import com.maxrave.spotify.auth.SpotifyOAuth
import com.maxrave.spotify.model.response.spotify.SpotifyPlaylistItemsPage
import com.maxrave.spotify.model.response.spotify.SpotifyPlaylistsPage
import com.maxrave.spotify.model.response.spotify.SpotifyUserProfile
import com.maxrave.spotify.model.response.spotify.SpotifyWebSearchResponse
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

class UnsupportedSpotifyFeatureException(
    val feature: String,
    message: String,
) : UnsupportedOperationException(message)

/**
 * Facade over the official Spotify Web API (`/v1`) and OAuth 2.0 PKCE.
 */
class Spotify(
    private val client: SpotifyClient = SpotifyClient(),
) {
    fun featureCapabilities(): List<SpotifyCapabilityStatus> = SpotifyOAuth.capabilityMatrix()

    suspend fun getCurrentUser(accessToken: String): Result<SpotifyUserProfile> =
        runCatching {
            val response = client.getMe(accessToken)
            if (!response.status.isSuccess()) {
                val errBody = response.bodyAsText().take(200)
                throw SpotifyAuthException(
                    invalidGrant = response.status.value == 401,
                    message = "Spotify /v1/me failed (HTTP ${response.status.value}): $errBody",
                )
            }
            response.body<SpotifyUserProfile>()
        }

    suspend fun searchTracks(
        query: String,
        accessToken: String,
        limit: Int = 10,
        market: String? = null,
    ): Result<SpotifyWebSearchResponse> =
        runCatching {
            val response = client.searchTracks(query = query, accessToken = accessToken, limit = limit, market = market)
            if (!response.status.isSuccess()) {
                val errBody = response.bodyAsText().take(200)
                throw SpotifyAuthException(
                    invalidGrant = response.status.value == 401,
                    message = "Spotify /v1/search failed (HTTP ${response.status.value}): $errBody",
                )
            }
            response.body<SpotifyWebSearchResponse>()
        }

    suspend fun getUserPlaylists(
        accessToken: String,
        limit: Int = 20,
        offset: Int = 0,
    ): Result<SpotifyPlaylistsPage> =
        runCatching {
            val response = client.getUserPlaylists(accessToken = accessToken, limit = limit, offset = offset)
            if (!response.status.isSuccess()) {
                val errBody = response.bodyAsText().take(200)
                throw SpotifyAuthException(
                    invalidGrant = response.status.value == 401,
                    message = "Spotify /v1/me/playlists failed (HTTP ${response.status.value}): $errBody",
                )
            }
            response.body<SpotifyPlaylistsPage>()
        }

    suspend fun getPlaylistTracks(
        playlistId: String,
        accessToken: String,
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPlaylistItemsPage> =
        runCatching {
            val response = client.getPlaylistItems(playlistId, accessToken, limit, offset)
            val effective =
                if (response.status.value == 404) {
                    client.getPlaylistTracksLegacy(playlistId, accessToken, limit, offset)
                } else {
                    response
                }
            if (!effective.status.isSuccess()) {
                val errBody = effective.bodyAsText().take(200)
                throw SpotifyAuthException(
                    invalidGrant = effective.status.value == 401,
                    message = "Spotify playlist tracks failed (HTTP ${effective.status.value}): $errBody",
                )
            }
            effective.body<SpotifyPlaylistItemsPage>()
        }
}
