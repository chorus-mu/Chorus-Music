package pushkar.chorus.music.sync

import io.ktor.client.HttpClient

/**
 * Platform WebSocket HTTP client factory.
 * Implemented with OkHttp in `jvmSharedMain` (Android/JVM/TUI) and ready for `Darwin` in `iosMain`.
 */
expect fun createSyncHttpClient(): HttpClient

expect fun currentEpochMillis(): Long
