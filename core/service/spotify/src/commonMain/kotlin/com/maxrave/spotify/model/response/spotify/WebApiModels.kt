package com.maxrave.spotify.model.response.spotify

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Official Spotify Web API `/v1/me` profile response. */
@Serializable
data class SpotifyUserProfile(
    val id: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val email: String? = null,
    val country: String? = null,
    val product: String? = null,
    val images: List<SpotifyWebImage> = emptyList(),
)

@Serializable
data class SpotifyWebImage(
    val url: String = "",
    val width: Int? = null,
    val height: Int? = null,
)

/** Official Spotify Web API `/v1/search?type=track` response. */
@Serializable
data class SpotifyWebSearchResponse(
    val tracks: SpotifyWebTrackPage? = null,
)

@Serializable
data class SpotifyWebTrackPage(
    val items: List<SpotifyWebTrack> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0,
)

@Serializable
data class SpotifyWebTrack(
    val id: String = "",
    val uri: String = "",
    val name: String = "",
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val explicit: Boolean = false,
    val artists: List<SpotifyWebArtist> = emptyList(),
    val album: SpotifyWebAlbum? = null,
)

@Serializable
data class SpotifyWebArtist(
    val id: String = "",
    val name: String = "",
)

@Serializable
data class SpotifyWebAlbum(
    val id: String = "",
    val name: String = "",
    val images: List<SpotifyWebImage> = emptyList(),
)

/** Official Spotify Web API `/v1/me/playlists` response. */
@Serializable
data class SpotifyPlaylistsPage(
    val items: List<SpotifyWebPlaylist> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0,
)

@Serializable
data class SpotifyWebPlaylist(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    val public: Boolean? = null,
    val images: List<SpotifyWebImage> = emptyList(),
    val owner: SpotifyWebOwner? = null,
    val tracks: SpotifyWebTrackCount? = null,
    val items: SpotifyWebTrackCount? = null,
) {
    val trackCount: Int get() = items?.total ?: tracks?.total ?: 0
}

@Serializable
data class SpotifyWebOwner(
    val id: String = "",
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
data class SpotifyWebTrackCount(
    val total: Int = 0,
)

/** Official Spotify Web API playlist items page (`/v1/playlists/{id}/items` or `/tracks`). */
@Serializable
data class SpotifyPlaylistItemsPage(
    val items: List<SpotifyPlaylistTrackEntry> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0,
)

@Serializable
data class SpotifyPlaylistTrackEntry(
    val item: SpotifyWebTrack? = null,
    val track: SpotifyWebTrack? = null,
) {
    val resolvedTrack: SpotifyWebTrack? get() = item ?: track
}
