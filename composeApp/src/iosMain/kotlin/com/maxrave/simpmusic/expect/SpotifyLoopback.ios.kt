package com.maxrave.simpmusic.expect

actual object SpotifyLoopback {
    actual fun supportsLoopback(): Boolean = false

    actual suspend fun awaitCallback(onServerReady: () -> Unit): Result<String> {
        onServerReady()
        return Result.failure(UnsupportedOperationException("Use prvnmusic://spotify-auth redirect on iOS"))
    }

    actual fun cancel() = Unit
}
