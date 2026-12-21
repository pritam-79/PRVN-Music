package com.maxrave.simpmusic.expect

import com.maxrave.logger.Logger
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.InetSocketAddress

private const val TAG = "SpotifyLoopback"
private const val LOOPBACK_PORT = 43821
private const val CALLBACK_PATH = "/spotify-callback"
private const val WAIT_TIMEOUT_MS = 180_000L

actual object SpotifyLoopback {
    @Volatile
    private var activeServer: HttpServer? = null

    @Volatile
    private var pendingCallback: CompletableDeferred<String>? = null

    actual fun supportsLoopback(): Boolean = true

    actual suspend fun awaitCallback(onServerReady: () -> Unit): Result<String> =
        withContext(Dispatchers.IO) {
            cancel()
            val deferred = CompletableDeferred<String>()
            pendingCallback = deferred
            val server =
                try {
                    HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), LOOPBACK_PORT), 0)
                } catch (e: Exception) {
                    Logger.w(TAG, "Loopback listener unavailable on 127.0.0.1:$LOOPBACK_PORT: ${e.message}")
                    pendingCallback = null
                    onServerReady()
                    return@withContext Result.failure(e)
                }
            activeServer = server
            server.createContext(CALLBACK_PATH) { exchange ->
                val rawQuery = exchange.requestURI.rawQuery.orEmpty()
                val callbackUrl = "http://127.0.0.1:$LOOPBACK_PORT$CALLBACK_PATH?$rawQuery"
                val hasError = rawQuery.contains("error=")
                val html =
                    """
                    <!doctype html>
                    <html><head><meta charset="utf-8"><title>PRVN Music — Spotify</title></head>
                    <body style="background:#0B0E14;color:#F8FAFC;font-family:system-ui,sans-serif;display:flex;align-items:center;justify-content:center;height:100vh;margin:0;">
                    <div style="text-align:center;max-width:420px;padding:32px;border:1px solid #334155;border-radius:16px;">
                      <h2 style="color:#A855F7;margin-top:0;">${if (hasError) "Spotify Authorization Cancelled" else "Spotify Authorization Received"}</h2>
                      <p style="color:#CBD5E1;">You may close this browser tab and return to PRVN Music.</p>
                    </div>
                    </body></html>
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
                deferred.complete(callbackUrl)
            }
            server.start()
            Logger.i(TAG, "Listening for Spotify OAuth callback on 127.0.0.1:$LOOPBACK_PORT$CALLBACK_PATH")
            try {
                withContext(Dispatchers.Main) {
                    onServerReady()
                }
                val callbackUrl = withTimeoutOrNull(WAIT_TIMEOUT_MS) { deferred.await() }
                if (callbackUrl != null) {
                    Result.success(callbackUrl)
                } else {
                    Result.failure(IllegalStateException("Timed out waiting for browser callback. Paste the redirect URL manually."))
                }
            } finally {
                runCatching { server.stop(0) }
                if (activeServer === server) activeServer = null
                if (pendingCallback === deferred) pendingCallback = null
            }
        }

    actual fun cancel() {
        runCatching { pendingCallback?.cancel() }
        pendingCallback = null
        runCatching { activeServer?.stop(0) }
        activeServer = null
    }
}
