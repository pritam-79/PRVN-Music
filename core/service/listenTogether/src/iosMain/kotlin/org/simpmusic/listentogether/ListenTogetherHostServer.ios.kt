package org.simpmusic.listentogether

actual class ListenTogetherHostServer actual constructor(
    private val initialPort: Int,
    private val serverVersion: String,
) {
    actual val port: Int = 0
    actual val wsUrl: String = ""

    actual fun start() {
        throw UnsupportedOperationException("Local Listen Together hosting runs on Android and Desktop JVM")
    }

    actual fun stop() = Unit
}
