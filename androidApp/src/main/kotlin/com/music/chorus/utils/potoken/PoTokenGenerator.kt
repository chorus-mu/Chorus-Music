package pushkar.chorus.music.utils.potoken

import android.webkit.CookieManager
import pushkar.chorus.music.utils.cipher.CipherDeobfuscator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber

class PoTokenGenerator {
    private val TAG = "PoTokenGenerator"

    private val webViewSupported by lazy { runCatching { CookieManager.getInstance() }.isSuccess }
    @Volatile
    private var consecutiveInitFailures = 0

    private val webPoTokenGenLock = Mutex()
    private var webPoTokenSessionId: String? = null
    private var webPoTokenStreamingPot: String? = null
    private var webPoTokenGenerator: PoTokenWebView? = null

    fun getWebClientPoToken(videoId: String, sessionId: String): PoTokenResult? {
        if (!webViewSupported) {
            Timber.tag(TAG).d("WebView not supported on this device")
            return null
        }

        return runBlocking {
            getWebClientPoTokenAsync(videoId, sessionId)
        }
    }

    suspend fun getWebClientPoTokenAsync(
        videoId: String,
        sessionId: String,
        timeoutMs: Long = DEFAULT_POTOKEN_TIMEOUT_MS,
    ): PoTokenResult? {
        if (!webViewSupported || sessionId.isBlank()) {
            return null
        }

        return try {
            withTimeout(timeoutMs) {
                getWebClientPoToken(videoId, sessionId, forceRecreate = false)
            }
        } catch (e: TimeoutCancellationException) {
            Timber.tag(TAG).w("poToken generation timed out after ${timeoutMs}ms for $videoId")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            consecutiveInitFailures++
            Timber.tag(TAG).e(
                e,
                "poToken generation failed (consecutive=$consecutiveInitFailures): ${e.javaClass.simpleName}: ${e.message}",
            )
            val _ = runCatching {
                webPoTokenGenLock.withLock {
                    withContext(Dispatchers.Main) { webPoTokenGenerator?.close() }
                    webPoTokenGenerator = null
                    webPoTokenStreamingPot = null
                    webPoTokenSessionId = null
                }
            }
            null
        }
    }

    suspend fun prewarm(sessionId: String) {
        if (!webViewSupported || sessionId.isBlank()) return
        runCatching {
            withTimeout(PREWARM_TIMEOUT_MS) {
                getWebClientPoToken(videoId = PREWARM_VIDEO_ID, sessionId = sessionId, forceRecreate = false)
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Timber.tag(TAG).w("PoToken prewarm failed: ${e.message}")
        }
    }

    private suspend fun getWebClientPoToken(videoId: String, sessionId: String, forceRecreate: Boolean): PoTokenResult {
        Timber.tag(TAG).d("Web poToken requested: videoId=$videoId, sessionId=${sessionId.take(20)}...")

        val (poTokenGenerator, streamingPot, hasBeenRecreated) =
            webPoTokenGenLock.withLock {
                val shouldRecreate =
                    forceRecreate || webPoTokenGenerator == null || webPoTokenGenerator!!.isExpired ||
                        webPoTokenGenerator!!.isDead ||
                        webPoTokenSessionId != sessionId

                if (shouldRecreate) {
                    Timber.tag(TAG).d("Creating new PoTokenWebView (forceRecreate=$forceRecreate)")

                    withContext(Dispatchers.Main) {
                        webPoTokenGenerator?.close()
                    }
                    webPoTokenGenerator = null

                    val newGenerator = PoTokenWebView.getNewPoTokenGenerator(CipherDeobfuscator.appContext)

                    val newStreamingPot = try {
                        newGenerator.generatePoToken(sessionId)
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) { newGenerator.close() }
                        throw e
                    }

                    webPoTokenSessionId = sessionId
                    webPoTokenGenerator = newGenerator
                    webPoTokenStreamingPot = newStreamingPot
                    consecutiveInitFailures = 0
                    Timber.tag(TAG).d("Streaming poToken generated for sessionId=${webPoTokenSessionId?.take(20)}...")
                }

                Triple(webPoTokenGenerator!!, webPoTokenStreamingPot!!, shouldRecreate)
            }

        val playerPot = try {
            poTokenGenerator.generatePoToken(videoId)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            if (hasBeenRecreated) {
                throw throwable
            } else {
                Timber.tag(TAG).w(throwable, "Failed to obtain poToken from existing minter, recreating WebView once")
                return getWebClientPoToken(videoId = videoId, sessionId = sessionId, forceRecreate = true)
            }
        }

        consecutiveInitFailures = 0
        Timber.tag(TAG).d("poToken generated successfully: player=${playerPot.take(20)}..., streaming=${streamingPot.take(20)}...")

        return PoTokenResult(playerPot, streamingPot)
    }

    companion object {
        const val DEFAULT_POTOKEN_TIMEOUT_MS = 6_000L
        private const val PREWARM_TIMEOUT_MS = 12_000L
        private const val PREWARM_VIDEO_ID = "dQw4w9WgXcQ"
    }
}
