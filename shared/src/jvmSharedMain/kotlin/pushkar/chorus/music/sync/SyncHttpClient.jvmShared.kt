package pushkar.chorus.music.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets

actual fun createSyncHttpClient(): HttpClient = HttpClient(OkHttp) {
    install(WebSockets) {
        pingIntervalMillis = 25_000L
    }
}

actual fun currentEpochMillis(): Long = System.currentTimeMillis()
