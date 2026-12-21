package com.maxrave.spotify

import com.maxrave.spotify.auth.SpotifyAuthException
import com.maxrave.spotify.auth.SpotifyOAuth
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpotifyWebApiLoopbackTest {
    @Test
    fun oauthCodeExchangeRefreshAndRateLimitBackoffWorkEndToEnd(): Unit = runBlocking {
        val clientId = "0123456789abcdef0123456789abcdef"
        val tokenCalls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.createContext("/api/token") { exchange ->
            val body = exchange.requestBody.bufferedReader().readText()
            val count = tokenCalls.incrementAndGet()
            when {
                count == 1 -> {
                    // Simulate transient HTTP 429 with 1s Retry-After on first code exchange
                    exchange.responseHeaders.add("Retry-After", "1")
                    val bytes = """{"error":"rate_limited"}""".toByteArray()
                    exchange.sendResponseHeaders(429, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "grant_type=authorization_code" in body -> {
                    assertTrue("client_id=$clientId" in body)
                    assertTrue("code=auth_code_123" in body)
                    val bytes = """{"access_token":"acc_1","refresh_token":"ref_1","expires_in":3600,"token_type":"Bearer","scope":"user-read-private"}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "grant_type=refresh_token" in body -> {
                    assertTrue("refresh_token=ref_1" in body)
                    val bytes = """{"access_token":"acc_2","expires_in":3600,"token_type":"Bearer"}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                else -> {
                    val bytes = """{"error":"invalid_grant"}""".toByteArray()
                    exchange.sendResponseHeaders(400, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
            }
        }
        server.createContext("/v1/me") { exchange ->
            assertEquals("Bearer acc_2", exchange.requestHeaders.getFirst("Authorization"))
            val bytes = """{"id":"prvn_user","display_name":"Pritam","product":"free","country":"IN"}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/v1/search") { exchange ->
            assertEquals("Bearer acc_2", exchange.requestHeaders.getFirst("Authorization"))
            val bytes = """{"tracks":{"limit":1,"offset":0,"total":1,"items":[{"id":"t1","uri":"spotify:track:t1","name":"Test Song","duration_ms":200000,"artists":[{"id":"a1","name":"PRVN"}]}]}}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val req = SpotifyOAuth.newLogin(clientId = clientId, authorizeEndpoint = "$base/authorize")
            val tokens =
                SpotifyOAuth.completeLogin(
                    callbackUrl = "${req.redirectUri}?code=auth_code_123&state=${req.state}",
                    request = req,
                    tokenEndpoint = "$base/api/token",
                )
            assertEquals("acc_1", tokens.accessToken)
            assertEquals("ref_1", tokens.refreshToken)

            val refreshed =
                SpotifyOAuth.refresh(
                    clientId = clientId,
                    refreshToken = tokens.refreshToken,
                    tokenEndpoint = "$base/api/token",
                )
            assertEquals("acc_2", refreshed.accessToken)
            assertEquals("ref_1", refreshed.refreshToken)

            val api = Spotify(SpotifyClient(apiBaseUrl = "$base/v1"))
            val profile = api.getCurrentUser(refreshed.accessToken).getOrThrow()
            assertEquals("Pritam", profile.displayName)
            assertEquals("free", profile.product)

            val search = api.searchTracks("Test Song", refreshed.accessToken).getOrThrow()
            assertEquals("t1", search.tracks?.items?.firstOrNull()?.id)

            assertFailsWith<SpotifyAuthException> {
                SpotifyOAuth.refresh(clientId = clientId, refreshToken = "", tokenEndpoint = "$base/api/token")
            }
        } finally {
            server.stop(0)
        }
    }
}
