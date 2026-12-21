package com.maxrave.data.repository

import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.SpotifyPrefs
import com.maxrave.domain.repository.SpotifyCapabilityInfo
import com.maxrave.domain.repository.SpotifyPlaylistInfo
import com.maxrave.domain.repository.SpotifyRepository
import com.maxrave.domain.repository.SpotifySessionState
import com.maxrave.domain.repository.SpotifyTrackInfo
import com.maxrave.logger.Logger
import com.maxrave.spotify.Spotify
import com.maxrave.spotify.auth.SpotifyAuthException
import com.maxrave.spotify.auth.SpotifyLoginRequest
import com.maxrave.spotify.auth.SpotifyOAuth
import com.maxrave.spotify.spotifyBuildClientId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

private const val TAG = "SpotifyAuth"
private val REFRESH_MARGIN = 5.minutes

@OptIn(ExperimentalTime::class)
internal class SpotifyRepositoryImpl(
    private val dataStoreManager: DataStoreManager,
    private val spotify: Spotify,
) : SpotifyRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    @Volatile
    private var pendingLogin: SpotifyLoginRequest? = null

    private val _state = MutableStateFlow(SpotifySessionState())
    override val state: StateFlow<SpotifySessionState> = _state.asStateFlow()

    override val loggedIn: Flow<Boolean> = _state.map { it.loggedIn }.distinctUntilChanged()

    init {
        scope.launch {
            combine(
                dataStoreManager.getString(SpotifyPrefs.CLIENT_ID),
                dataStoreManager.getString(SpotifyPrefs.ACCESS_TOKEN),
                dataStoreManager.getString(SpotifyPrefs.REFRESH_TOKEN),
                dataStoreManager.getString(SpotifyPrefs.DISPLAY_NAME),
                dataStoreManager.getString(SpotifyPrefs.PRODUCT_TIER),
            ) { storedClientId, access, refresh, displayName, product ->
                val effective = SpotifyOAuth.effectiveClientId(storedClientId)
                val userId = dataStoreManager.getString(SpotifyPrefs.USER_ID).first().orEmpty()
                val expiresAt = dataStoreManager.getString(SpotifyPrefs.EXPIRES_AT_MS).first()?.toLongOrNull() ?: 0L
                SpotifySessionState(
                    loggedIn = !access.isNullOrBlank() || !refresh.isNullOrBlank(),
                    configuredClientId = effective,
                    buildClientIdPresent = spotifyBuildClientId().isNotBlank(),
                    userId = userId,
                    displayName = displayName.orEmpty(),
                    productTier = product.orEmpty(),
                    expiresAtMs = expiresAt,
                    isPersonalDevMode = true,
                )
            }.collect { next ->
                _state.value = next
            }
        }
    }

    override fun effectiveClientId(overrideClientId: String?): String =
        SpotifyOAuth.effectiveClientId(overrideClientId ?: _state.value.configuredClientId)

    override fun isClientIdConfigured(overrideClientId: String?): Boolean =
        SpotifyOAuth.isValidClientId(effectiveClientId(overrideClientId))

    override fun mobileRedirectUri(): String = SpotifyOAuth.MOBILE_REDIRECT_URI

    override fun desktopRedirectUri(): String = SpotifyOAuth.DESKTOP_REDIRECT_URI

    override fun capabilities(): List<SpotifyCapabilityInfo> =
        spotify.featureCapabilities().map { cap ->
            SpotifyCapabilityInfo(
                feature = cap.feature,
                supported = cap.supported,
                note = cap.note,
            )
        }

    override fun startLogin(
        clientIdInput: String?,
        redirectUri: String,
    ): Result<String> =
        runCatching {
            val clientId = effectiveClientId(clientIdInput)
            val request =
                SpotifyOAuth.newLogin(
                    clientId = clientId,
                    redirectUri = redirectUri,
                )
            pendingLogin = request
            if (!clientIdInput.isNullOrBlank()) {
                scope.launch {
                    dataStoreManager.putString(SpotifyPrefs.CLIENT_ID, clientId)
                }
            }
            request.authorizeUrl
        }

    override suspend fun completeLogin(callbackUrl: String): Result<SpotifySessionState> {
        val request = pendingLogin
            ?: return Result.failure(
                SpotifyAuthException(
                    invalidGrant = true,
                    message = "No Spotify login session is active. Tap Sign in with Spotify first.",
                ),
            )
        return try {
            val tokens = SpotifyOAuth.completeLogin(callbackUrl, request)
            pendingLogin = null
            persistTokens(request.clientId, tokens.accessToken, tokens.refreshToken, tokens.expiresInSeconds)
            val profile = spotify.getCurrentUser(tokens.accessToken).getOrNull()
            if (profile != null) {
                dataStoreManager.putString(SpotifyPrefs.USER_ID, profile.id)
                dataStoreManager.putString(SpotifyPrefs.DISPLAY_NAME, profile.displayName ?: profile.id)
                dataStoreManager.putString(SpotifyPrefs.PRODUCT_TIER, profile.product.orEmpty())
            }
            dataStoreManager.setSpotifyLyrics(false)
            dataStoreManager.setSpotifyCanvas(false)
            Logger.i(TAG, "Spotify: authenticated cleanly via OAuth 2.0 PKCE")
            Result.success(_state.value.copy(loggedIn = true, configuredClientId = request.clientId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "Spotify: OAuth completion failed: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun accessToken(forceRefresh: Boolean): String? =
        refreshMutex.withLock {
            val access = dataStoreManager.getString(SpotifyPrefs.ACCESS_TOKEN).first().orEmpty()
            val refresh = dataStoreManager.getString(SpotifyPrefs.REFRESH_TOKEN).first().orEmpty()
            val expiresAt = dataStoreManager.getString(SpotifyPrefs.EXPIRES_AT_MS).first()?.toLongOrNull() ?: 0L
            val storedClientId = dataStoreManager.getString(SpotifyPrefs.CLIENT_ID).first().orEmpty()
            val clientId = effectiveClientId(storedClientId)

            if (access.isEmpty() && refresh.isEmpty()) return@withLock null
            val now = Clock.System.now().toEpochMilliseconds()
            if (!forceRefresh && access.isNotEmpty() && expiresAt - now > REFRESH_MARGIN.inWholeMilliseconds) {
                return@withLock access
            }
            if (refresh.isEmpty() || !SpotifyOAuth.isValidClientId(clientId)) {
                return@withLock access.takeIf { it.isNotEmpty() && expiresAt > now }
            }
            try {
                val tokens = SpotifyOAuth.refresh(clientId = clientId, refreshToken = refresh)
                persistTokens(clientId, tokens.accessToken, tokens.refreshToken, tokens.expiresInSeconds)
                Logger.d(TAG, "Spotify: OAuth token refreshed")
                tokens.accessToken
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifyAuthException) {
                Logger.w(TAG, "Spotify: token refresh failed (${e.message})")
                if (e.invalidGrant || e.invalidClient) {
                    clearTokensOnly()
                }
                null
            } catch (e: Exception) {
                Logger.w(TAG, "Spotify: transient refresh error (${e.message})")
                null
            }
        }

    override suspend fun refreshProfile(): Result<SpotifySessionState> =
        runCatching {
            val token = accessToken(forceRefresh = false)
                ?: throw SpotifyAuthException(invalidGrant = true, message = "Not signed in to Spotify.")
            val profile = spotify.getCurrentUser(token).getOrThrow()
            dataStoreManager.putString(SpotifyPrefs.USER_ID, profile.id)
            dataStoreManager.putString(SpotifyPrefs.DISPLAY_NAME, profile.displayName ?: profile.id)
            dataStoreManager.putString(SpotifyPrefs.PRODUCT_TIER, profile.product.orEmpty())
            _state.value
        }

    override suspend fun searchTracks(
        query: String,
        limit: Int,
    ): Result<List<SpotifyTrackInfo>> =
        runCatching {
            val token = accessToken()
                ?: throw SpotifyAuthException(invalidGrant = true, message = "Sign in to Spotify to search.")
            val response = spotify.searchTracks(query = query, accessToken = token, limit = limit).getOrThrow()
            response.tracks?.items.orEmpty().map { track ->
                SpotifyTrackInfo(
                    id = track.id,
                    uri = track.uri,
                    title = track.name,
                    artists = track.artists.map { it.name },
                    album = track.album?.name.orEmpty(),
                    durationMs = track.durationMs,
                    artworkUrl = track.album?.images?.firstOrNull()?.url,
                )
            }
        }

    override suspend fun getUserPlaylists(limit: Int): Result<List<SpotifyPlaylistInfo>> =
        runCatching {
            val token = accessToken()
                ?: throw SpotifyAuthException(invalidGrant = true, message = "Sign in to Spotify to read playlists.")
            val page = spotify.getUserPlaylists(accessToken = token, limit = limit).getOrThrow()
            page.items.map { pl ->
                SpotifyPlaylistInfo(
                    id = pl.id,
                    name = pl.name,
                    ownerName = pl.owner?.displayName ?: pl.owner?.id.orEmpty(),
                    trackCount = pl.trackCount,
                    artworkUrl = pl.images.firstOrNull()?.url,
                )
            }
        }

    override suspend fun logout() {
        pendingLogin = null
        clearTokensOnly()
        dataStoreManager.putString(SpotifyPrefs.USER_ID, "")
        dataStoreManager.putString(SpotifyPrefs.DISPLAY_NAME, "")
        dataStoreManager.putString(SpotifyPrefs.PRODUCT_TIER, "")
        dataStoreManager.setSpdc("")
        dataStoreManager.setSpotifyLyrics(false)
        dataStoreManager.setSpotifyCanvas(false)
        dataStoreManager.setSpotifyClientToken("")
        dataStoreManager.setSpotifyClientTokenExpires(0L)
        dataStoreManager.setSpotifyPersonalToken("")
        dataStoreManager.setSpotifyPersonalTokenExpires(0L)
        Logger.i(TAG, "Spotify: signed out and cleared OAuth credentials")
    }

    private suspend fun persistTokens(
        clientId: String,
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
    ) {
        val expiresAtMs = Clock.System.now().toEpochMilliseconds() + expiresInSeconds.coerceAtLeast(60L) * 1000L
        dataStoreManager.putString(SpotifyPrefs.CLIENT_ID, clientId)
        dataStoreManager.putString(SpotifyPrefs.ACCESS_TOKEN, accessToken)
        dataStoreManager.putString(SpotifyPrefs.REFRESH_TOKEN, refreshToken)
        dataStoreManager.putString(SpotifyPrefs.EXPIRES_AT_MS, expiresAtMs.toString())
    }

    private suspend fun clearTokensOnly() {
        dataStoreManager.putString(SpotifyPrefs.ACCESS_TOKEN, "")
        dataStoreManager.putString(SpotifyPrefs.REFRESH_TOKEN, "")
        dataStoreManager.putString(SpotifyPrefs.EXPIRES_AT_MS, "0")
    }
}
