package com.maxrave.simpmusic.expect

expect object SpotifyLoopback {
    fun supportsLoopback(): Boolean

    suspend fun awaitCallback(onServerReady: () -> Unit): Result<String>

    fun cancel()
}
