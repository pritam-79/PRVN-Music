package org.simpmusic.listentogether

expect class ListenTogetherHostServer(
    initialPort: Int = 0,
    serverVersion: String = "PRVN-17.0",
) {
    val port: Int
    val wsUrl: String

    fun start()

    fun stop()
}
