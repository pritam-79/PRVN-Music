package com.maxrave.spotify

import com.maxrave.ktorext.getEngine
import com.maxrave.logger.Logger
import com.maxrave.spotify.auth.SpotifyAuthException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

private const val TAG = "SpotifyWebApiClient"

/**
 * HTTP client for the official Spotify Web API (`/v1`) only.
 *
 * All Authorization headers are sanitized in logs. Rate-limit responses (`HTTP 429`) respect
 * Spotify's `Retry-After` header up to [MAX_RETRY_AFTER_SECONDS] seconds.
 */
class SpotifyClient(
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
) {
    private val jsonFormat =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

    internal val http: HttpClient by lazy {
        HttpClient(getEngine()) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
            }
            install(ContentNegotiation) {
                json(jsonFormat)
            }
            install(Logging) {
                level = LogLevel.INFO
                logger =
                    object : io.ktor.client.plugins.logging.Logger {
                        override fun log(message: String) {
                            Logger.d(TAG, message)
                        }
                    }
                sanitizeHeader { header ->
                    header.equals(HttpHeaders.Authorization, ignoreCase = true)
                }
            }
            expectSuccess = false
        }
    }

    suspend fun getMe(accessToken: String): HttpResponse =
        getWithRateLimit("${apiBaseUrl.trimEnd('/')}/me", accessToken)

    suspend fun searchTracks(
        query: String,
        accessToken: String,
        limit: Int = 10,
        market: String? = null,
    ): HttpResponse =
        getWithRateLimit("${apiBaseUrl.trimEnd('/')}/search", accessToken) {
            parameter("q", query)
            parameter("type", "track")
            parameter("limit", limit.coerceIn(1, 50))
            if (!market.isNullOrBlank()) parameter("market", market)
        }

    suspend fun getUserPlaylists(
        accessToken: String,
        limit: Int = 20,
        offset: Int = 0,
    ): HttpResponse =
        getWithRateLimit("${apiBaseUrl.trimEnd('/')}/me/playlists", accessToken) {
            parameter("limit", limit.coerceIn(1, 50))
            parameter("offset", offset.coerceAtLeast(0))
        }

    suspend fun getPlaylistItems(
        playlistId: String,
        accessToken: String,
        limit: Int = 50,
        offset: Int = 0,
    ): HttpResponse =
        getWithRateLimit("${apiBaseUrl.trimEnd('/')}/playlists/$playlistId/items", accessToken) {
            parameter("limit", limit.coerceIn(1, 100))
            parameter("offset", offset.coerceAtLeast(0))
        }

    suspend fun getPlaylistTracksLegacy(
        playlistId: String,
        accessToken: String,
        limit: Int = 50,
        offset: Int = 0,
    ): HttpResponse =
        getWithRateLimit("${apiBaseUrl.trimEnd('/')}/playlists/$playlistId/tracks", accessToken) {
            parameter("limit", limit.coerceIn(1, 100))
            parameter("offset", offset.coerceAtLeast(0))
        }

    private suspend fun getWithRateLimit(
        url: String,
        accessToken: String,
        configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        var attempt = 0
        while (true) {
            val response =
                http.get(url) {
                    userAgent("PRVN-Music/17.0 (SpotifyWebApi)")
                    contentType(ContentType.Application.Json)
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                    configure()
                }
            if (response.status.value == 429) {
                val retryAfterSec = response.headers["Retry-After"]?.toLongOrNull()?.coerceAtLeast(1L) ?: 2L
                if (attempt == 0 && retryAfterSec <= MAX_RETRY_AFTER_SECONDS) {
                    attempt++
                    Logger.w(TAG, "Spotify Web API HTTP 429; waiting ${retryAfterSec}s before retry")
                    delay(retryAfterSec * 1000L)
                    continue
                }
                throw SpotifyAuthException(
                    rateLimited = true,
                    retryAfterSeconds = retryAfterSec,
                    message = "Spotify Web API rate limited (HTTP 429). Retry after ${retryAfterSec}s.",
                )
            }
            return response
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.userAgent(agent: String) {
        header(HttpHeaders.UserAgent, agent)
    }

    companion object {
        const val DEFAULT_API_BASE_URL = "https://api.spotify.com/v1"
        private const val MAX_RETRY_AFTER_SECONDS = 5L
    }
}
