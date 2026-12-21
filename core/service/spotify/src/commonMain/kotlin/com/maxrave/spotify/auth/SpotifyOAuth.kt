package com.maxrave.spotify.auth

import com.maxrave.ktorext.getEngine
import com.maxrave.spotify.spotifyBuildClientId
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.http.parseQueryString
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** One pending Spotify OAuth 2.0 PKCE authorization request kept in memory until callback arrives. */
data class SpotifyLoginRequest(
    val clientId: String,
    val redirectUri: String,
    val authorizeUrl: String,
    val state: String,
    val codeVerifier: String,
)

data class SpotifyTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val scope: String = "",
    val tokenType: String = "Bearer",
)

class SpotifyAuthException(
    val invalidGrant: Boolean = false,
    val invalidClient: Boolean = false,
    val rateLimited: Boolean = false,
    val retryAfterSeconds: Long? = null,
    message: String,
) : Exception(message)

/**
 * Spotify Developer Platform access tiers (updated for 2025/2026 Developer Policy).
 */
enum class SpotifyAccessTier {
    /** Default quota mode for new/individual Spotify Developer Dashboard apps (limited allowlisted test users). */
    PERSONAL_DEVELOPMENT_MODE,

    /** Approved Extended Quota / Business integration on Spotify Developer Platform. */
    EXTENDED_QUOTA_BUSINESS,
}

data class SpotifyCapabilityStatus(
    val feature: String,
    val supported: Boolean,
    val note: String,
)

/**
 * Official Spotify OAuth 2.0 Authorization Code Flow with PKCE (RFC 7636 S256).
 *
 * Public client flow: never embeds or requires a `client_secret`. Every authorization start creates
 * a high-entropy CSPRNG `code_verifier` and CSRF `state`, verified strictly upon redirect callback.
 */
object SpotifyOAuth {
    const val MOBILE_REDIRECT_URI = "prvnmusic://spotify-auth"
    const val DESKTOP_LOOPBACK_PORT = 43821
    const val DESKTOP_REDIRECT_URI = "http://127.0.0.1:$DESKTOP_LOOPBACK_PORT/spotify-callback"
    const val DEFAULT_SCOPES =
        "user-read-private user-read-email playlist-read-private playlist-read-collaborative"

    const val DEFAULT_AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
    const val DEFAULT_TOKEN_URL = "https://accounts.spotify.com/api/token"

    private const val MAX_429_RETRY_DELAY_MS = 5_000L
    private val VALID_CLIENT_ID_REGEX = Regex("^[A-Za-z0-9]{16,64}$")

    private val json = Json { ignoreUnknownKeys = true }

    private val defaultHttpClient by lazy {
        HttpClient(getEngine()) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
            }
            expectSuccess = false
        }
    }

    fun capabilityMatrix(): List<SpotifyCapabilityStatus> =
        listOf(
            SpotifyCapabilityStatus(
                feature = "OAuth 2.0 PKCE Sign-In & Refresh",
                supported = true,
                note = "Uses official accounts.spotify.com PKCE (S256) with user or build Client ID.",
            ),
            SpotifyCapabilityStatus(
                feature = "User Profile, Track Search & Playlist Metadata (/v1)",
                supported = true,
                note = "Uses official api.spotify.com/v1 endpoints subject to your app quota tier.",
            ),
            SpotifyCapabilityStatus(
                feature = "Spotify Canvas & Color Lyrics",
                supported = false,
                note = "Private spclient endpoints only; PRVN uses LRCLIB, BetterLyrics, SimpMusic Lyrics, and Animated Artwork instead.",
            ),
            SpotifyCapabilityStatus(
                feature = "Direct DRM Audio Streaming",
                supported = false,
                note = "Web API does not provide raw playable DRM streams to third-party apps.",
            ),
        )

    fun effectiveClientId(overrideClientId: String? = null): String {
        val candidate = overrideClientId?.trim()?.takeIf { it.isNotEmpty() } ?: spotifyBuildClientId().trim()
        return candidate
    }

    fun isValidClientId(clientId: String): Boolean = VALID_CLIENT_ID_REGEX.matches(clientId.trim())

    fun newLogin(
        clientId: String,
        redirectUri: String = MOBILE_REDIRECT_URI,
        scopes: String = DEFAULT_SCOPES,
        authorizeEndpoint: String = DEFAULT_AUTHORIZE_URL,
    ): SpotifyLoginRequest {
        val cleanClientId = clientId.trim()
        require(isValidClientId(cleanClientId)) {
            "A valid Spotify Developer Client ID (16-64 alphanumeric characters) is required."
        }
        val verifier = randomToken()
        val state = randomToken()
        val challenge = codeChallenge(verifier)
        val url =
            URLBuilder(authorizeEndpoint)
                .apply {
                    parameters.append("client_id", cleanClientId)
                    parameters.append("response_type", "code")
                    parameters.append("redirect_uri", redirectUri)
                    parameters.append("scope", scopes)
                    parameters.append("state", state)
                    parameters.append("code_challenge_method", "S256")
                    parameters.append("code_challenge", challenge)
                    parameters.append("show_dialog", "true")
                }.buildString()
        return SpotifyLoginRequest(
            clientId = cleanClientId,
            redirectUri = redirectUri,
            authorizeUrl = url,
            state = state,
            codeVerifier = verifier,
        )
    }

    /**
     * Validates [callbackUrl] against [request] (`state` + `code` or `error`) and exchanges the
     * authorization code for OAuth tokens at [tokenEndpoint].
     */
    suspend fun completeLogin(
        callbackUrl: String,
        request: SpotifyLoginRequest,
        tokenEndpoint: String = DEFAULT_TOKEN_URL,
        httpClient: HttpClient = defaultHttpClient,
    ): SpotifyTokens {
        val raw = callbackUrl.trim()
        val queryString =
            when {
                '?' in raw -> raw.substringAfter('?').substringBefore('#')
                "code=" in raw || "error=" in raw -> raw
                else -> ""
            }
        val query = parseQueryString(queryString)
        val incomingState = query["state"]
        if (incomingState != request.state) {
            throw SpotifyAuthException(
                invalidGrant = true,
                message = "Authorization state mismatch (possible CSRF or stale login session). Please start Spotify login again.",
            )
        }
        query["error"]?.let { err ->
            val desc = query["error_description"]?.let { ": $it" }.orEmpty()
            throw SpotifyAuthException(
                invalidGrant = true,
                message = "Spotify authorization declined ($err$desc)",
            )
        }
        val code = query["code"]?.trim()
        if (code.isNullOrEmpty()) {
            throw SpotifyAuthException(
                invalidGrant = true,
                message = "Spotify callback URL did not include an authorization code.",
            )
        }
        return requestTokens(
            clientId = request.clientId,
            tokenEndpoint = tokenEndpoint,
            httpClient = httpClient,
            grant =
                parameters {
                    append("grant_type", "authorization_code")
                    append("code", code)
                    append("redirect_uri", request.redirectUri)
                    append("code_verifier", request.codeVerifier)
                },
            fallbackRefreshToken = "",
        )
    }

    /** Refreshes an expired access token using RFC 6749 refresh_token grant for a public PKCE client. */
    suspend fun refresh(
        clientId: String,
        refreshToken: String,
        tokenEndpoint: String = DEFAULT_TOKEN_URL,
        httpClient: HttpClient = defaultHttpClient,
    ): SpotifyTokens {
        val cleanClientId = clientId.trim()
        if (!isValidClientId(cleanClientId)) {
            throw SpotifyAuthException(
                invalidClient = true,
                message = "Cannot refresh Spotify session without a configured Client ID.",
            )
        }
        if (refreshToken.isBlank()) {
            throw SpotifyAuthException(
                invalidGrant = true,
                message = "Missing Spotify refresh token. Please sign in again.",
            )
        }
        return requestTokens(
            clientId = cleanClientId,
            tokenEndpoint = tokenEndpoint,
            httpClient = httpClient,
            grant =
                parameters {
                    append("grant_type", "refresh_token")
                    append("refresh_token", refreshToken)
                },
            fallbackRefreshToken = refreshToken,
        )
    }

    private suspend fun requestTokens(
        clientId: String,
        tokenEndpoint: String,
        httpClient: HttpClient,
        grant: Parameters,
        fallbackRefreshToken: String,
    ): SpotifyTokens {
        var attempt = 0
        while (true) {
            val response =
                httpClient.submitForm(
                    url = tokenEndpoint,
                    formParameters =
                        parameters {
                            append("client_id", clientId)
                            appendAll(grant)
                        },
                )
            val body = response.bodyAsText()
            if (response.status.isSuccess()) {
                val parsed = json.decodeFromString<TokenResponse>(body)
                return SpotifyTokens(
                    accessToken = parsed.accessToken,
                    refreshToken = parsed.refreshToken?.takeIf { it.isNotBlank() } ?: fallbackRefreshToken,
                    expiresInSeconds = parsed.expiresIn,
                    scope = parsed.scope.orEmpty(),
                    tokenType = parsed.tokenType ?: "Bearer",
                )
            }
            if (response.status.value == 429) {
                val retryAfterSec = response.headers["Retry-After"]?.toLongOrNull()?.coerceAtLeast(1L) ?: 2L
                if (attempt == 0 && retryAfterSec * 1000L <= MAX_429_RETRY_DELAY_MS) {
                    attempt++
                    delay(retryAfterSec * 1000L)
                    continue
                }
                throw SpotifyAuthException(
                    rateLimited = true,
                    retryAfterSeconds = retryAfterSec,
                    message = "Spotify OAuth rate limited (HTTP 429). Retry after ${retryAfterSec}s.",
                )
            }
            val parsedErr = runCatching { json.decodeFromString<OAuthErrorResponse>(body) }.getOrNull()
            val errorCode = parsedErr?.error.orEmpty()
            val desc = parsedErr?.errorDescription ?: body.take(180)
            throw SpotifyAuthException(
                invalidGrant = errorCode == "invalid_grant",
                invalidClient = errorCode == "invalid_client",
                message = "Spotify token error (HTTP ${response.status.value} $errorCode): $desc",
            )
        }
    }

    /** RFC 7636 S256: BASE64URL(SHA256(ASCII(code_verifier))), unpadded. */
    fun codeChallenge(verifier: String): String =
        verifier.encodeUtf8().sha256().base64Url().trimEnd('=')

    @OptIn(ExperimentalUuidApi::class)
    private fun randomToken(): String =
        (Uuid.random().toByteArray() + Uuid.random().toByteArray())
            .toByteString()
            .base64Url()
            .trimEnd('=')

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long = 3600L,
        val scope: String? = null,
        @SerialName("token_type") val tokenType: String? = null,
    )

    @Serializable
    private data class OAuthErrorResponse(
        val error: String? = null,
        @SerialName("error_description") val errorDescription: String? = null,
    )
}
