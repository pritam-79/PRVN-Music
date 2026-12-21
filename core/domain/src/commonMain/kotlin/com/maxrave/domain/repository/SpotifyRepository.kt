package com.maxrave.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class SpotifyCapabilityInfo(
    val feature: String,
    val supported: Boolean,
    val note: String,
)

data class SpotifySessionState(
    val loggedIn: Boolean = false,
    val configuredClientId: String = "",
    val buildClientIdPresent: Boolean = false,
    val userId: String = "",
    val displayName: String = "",
    val productTier: String = "",
    val expiresAtMs: Long = 0L,
    val isPersonalDevMode: Boolean = true,
)

data class SpotifyTrackInfo(
    val id: String,
    val uri: String,
    val title: String,
    val artists: List<String>,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
)

data class SpotifyPlaylistInfo(
    val id: String,
    val name: String,
    val ownerName: String,
    val trackCount: Int,
    val artworkUrl: String?,
)

interface SpotifyRepository {
    val state: StateFlow<SpotifySessionState>
    val loggedIn: Flow<Boolean>

    fun effectiveClientId(overrideClientId: String? = null): String

    fun isClientIdConfigured(overrideClientId: String? = null): Boolean

    fun mobileRedirectUri(): String

    fun desktopRedirectUri(): String

    fun capabilities(): List<SpotifyCapabilityInfo>

    fun startLogin(
        clientIdInput: String?,
        redirectUri: String,
    ): Result<String>

    suspend fun completeLogin(callbackUrl: String): Result<SpotifySessionState>

    suspend fun accessToken(forceRefresh: Boolean = false): String?

    suspend fun refreshProfile(): Result<SpotifySessionState>

    suspend fun searchTracks(
        query: String,
        limit: Int = 10,
    ): Result<List<SpotifyTrackInfo>>

    suspend fun getUserPlaylists(limit: Int = 20): Result<List<SpotifyPlaylistInfo>>

    suspend fun logout()
}
