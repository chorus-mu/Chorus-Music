package pushkar.chorus.music.utils

import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import pushkar.chorus.music.utils.PlaybackLogManager
import pushkar.chorus.music.utils.PlaybackLogLevel
import androidx.media3.common.PlaybackException
import com.music.innertube.NewPipeExtractor
import com.music.innertube.SharedHttpClient
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.YouTubeClient.Companion.ANDROID_CREATOR
import com.music.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_43_32
import com.music.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_65_10
import com.music.innertube.models.YouTubeClient.Companion.IOS
import com.music.innertube.models.YouTubeClient.Companion.IPADOS
import com.music.innertube.models.YouTubeClient.Companion.MOBILE
import com.music.innertube.models.YouTubeClient.Companion.TVHTML5
import com.music.innertube.models.YouTubeClient.Companion.TVHTML5_SIMPLY_EMBEDDED_PLAYER
import com.music.innertube.models.YouTubeClient.Companion.VISIONOS
import com.music.innertube.models.YouTubeClient.Companion.WEB_CREATOR
import com.music.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.music.innertube.models.response.PlayerResponse
import pushkar.chorus.music.utils.reportException

import pushkar.chorus.music.constants.AudioQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pushkar.chorus.music.App
import pushkar.chorus.music.utils.cipher.CipherDeobfuscator
import pushkar.chorus.music.utils.potoken.PoTokenGenerator
import pushkar.chorus.music.utils.potoken.PoTokenResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class PlaybackEngine { POTOKEN, BRAVEPIPE, AUTO }

object YTPlayerUtils {
    private const val logTag = "YTPlayerUtils"
    private const val TAG = "YTPlayerUtils"

    @Volatile
    var playbackEngine: PlaybackEngine = PlaybackEngine.AUTO

    private val prober by lazy {
        SharedHttpClient.client.newBuilder()
            .callTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Result<PlaybackData>>>()
    private val refusedUrls = ConcurrentHashMap<String, Long>()
    private val refusedClientKeys = ConcurrentHashMap<String, Long>()
    private data class CachedPlayback(val data: PlaybackData, val expiresAtMs: Long)
    private val playbackCache = ConcurrentHashMap<String, CachedPlayback>()
    private val requiresAuthVideoIds = ConcurrentHashMap<String, Long>()
    @Volatile
    private var globalStsCache: Pair<SignatureTimestampResult, Long>? = null
    private val mainClientFailures = AtomicInteger(0)
    private val mainClientPausedUntilMs = AtomicLong(0L)

    private const val REFUSAL_TTL_MS = 30_000L
    private const val CLIENT_REFUSAL_TTL_MS = 60_000L
    private const val GLOBAL_STS_TTL_MS = 6 * 60 * 60_000L
    private const val REQUIRES_AUTH_TTL_MS = 6 * 60 * 60_000L
    private const val PLAYBACK_CACHE_SAFETY_MARGIN_S = 180
    private const val MAIN_CLIENT_FAILURE_LIMIT = 3
    private const val MAIN_CLIENT_PAUSE_MS = 30 * 60_000L
    private const val HEDGE_DELAY_MS = 1_500L
    private const val SESSION_READY_WAIT_MS = 1_500L
    private const val PROBE_TIMEOUT_SECONDS = 4L
    private const val AUTH_BOUNDARY_BYTES = 1024L * 1024
    private const val PROBE_READ_BYTES = 16L * 1024

    fun onSessionChanged() {
        mainClientFailures.set(0)
        mainClientPausedUntilMs.set(0L)
        refusedUrls.clear()
        refusedClientKeys.clear()
        playbackCache.clear()
        requiresAuthVideoIds.clear()
        globalStsCache = null
        Timber.tag(TAG).i("Session changed: reset circuit breaker, caches, and STS")
    }

    fun prewarmAuthSession() {
        val sessionId = YouTube.dataSyncId?.takeIf { it.isNotBlank() }
            ?: YouTube.visitorData?.takeIf { it.isNotBlank() }
            ?: return
        resolverScope.launch {
            try {
                CipherDeobfuscator.prewarm()
            } catch (_: Throwable) {
                // Best-effort prewarm.
            }
            try {
                poTokenGenerator.prewarm(sessionId)
            } catch (_: Throwable) {
                // Best-effort prewarm.
            }
        }
    }

    private fun isKnownAuthRequired(videoId: String): Boolean {
        val until = requiresAuthVideoIds[videoId] ?: return false
        if (System.currentTimeMillis() >= until) {
            requiresAuthVideoIds.remove(videoId)
            return false
        }
        return true
    }

    private fun markRequiresAuth(videoId: String) {
        requiresAuthVideoIds[videoId] = System.currentTimeMillis() + REQUIRES_AUTH_TTL_MS
    }

    private fun isAuthOrRestrictionStatus(response: PlayerResponse?): Boolean {
        val ps = response?.playabilityStatus ?: return false
        if (ps.status in listOf(
                "AGE_CHECK_REQUIRED",
                "AGE_VERIFICATION_REQUIRED",
                "LOGIN_REQUIRED",
                "CONTENT_CHECK_REQUIRED",
            )
        ) {
            return true
        }
        if (ps.status == "UNPLAYABLE") {
            val reason = ps.reason.orEmpty()
            return reason.contains("sign in", ignoreCase = true) ||
                reason.contains("log in", ignoreCase = true) ||
                reason.contains("age", ignoreCase = true) ||
                reason.contains("restricted", ignoreCase = true) ||
                reason.contains("confirm your age", ignoreCase = true)
        }
        return false
    }

    private fun isMainClientCircuitOpen(): Boolean {
        val pausedUntil = mainClientPausedUntilMs.get()
        if (pausedUntil <= 0L) return false
        if (System.currentTimeMillis() >= pausedUntil) {
            mainClientPausedUntilMs.set(0L)
            mainClientFailures.set(0)
            return false
        }
        return true
    }

    private fun recordMainClientSuccess() {
        mainClientFailures.set(0)
        mainClientPausedUntilMs.set(0L)
    }

    private fun recordMainClientFailure() {
        val count = mainClientFailures.incrementAndGet()
        if (count >= MAIN_CLIENT_FAILURE_LIMIT) {
            val until = System.currentTimeMillis() + MAIN_CLIENT_PAUSE_MS
            mainClientPausedUntilMs.set(until)
            Timber.tag(TAG).w("MAIN_CLIENT circuit breaker OPEN for 30m after $count consecutive failures")
        }
    }

    private enum class ProbeResult { OK, REFUSED, UNREACHABLE }

    private fun clientRefusalKey(videoId: String, client: YouTubeClient): String =
        "$videoId:${client.clientName}:${client.clientVersion}"

    private fun isClientRefused(videoId: String, client: YouTubeClient): Boolean {
        val key = clientRefusalKey(videoId, client)
        val until = refusedClientKeys[key] ?: return false
        if (System.currentTimeMillis() >= until) {
            refusedClientKeys.remove(key)
            return false
        }
        return true
    }

    private fun markClientRefused(videoId: String, client: YouTubeClient) {
        refusedClientKeys[clientRefusalKey(videoId, client)] = System.currentTimeMillis() + CLIENT_REFUSAL_TTL_MS
    }

    fun onPlaybackRefused(url: String, responseCode: Int) {
        onPlaybackRefused(videoId = null, url = url, clientKey = null, responseCode = responseCode)
    }

    fun onPlaybackRefused(videoId: String?, url: String, clientKey: String?, responseCode: Int) {
        if (responseCode == 403 || responseCode == 410 || responseCode == 401 || responseCode == 404) {
            refusedUrls[url] = System.currentTimeMillis() + REFUSAL_TTL_MS
            playbackCache.entries.removeIf { entry ->
                entry.value.data.streamUrl == url ||
                    (!videoId.isNullOrBlank() && entry.key.startsWith("${videoId}_"))
            }
            if (!videoId.isNullOrBlank() && !clientKey.isNullOrBlank()) {
                refusedClientKeys["$videoId:$clientKey"] = System.currentTimeMillis() + CLIENT_REFUSAL_TTL_MS
            }
            Timber.tag(TAG).w("Stream refused (HTTP $responseCode, videoId=$videoId, client=$clientKey); excluding for retry")
            if (responseCode == 403 || responseCode == 410) {
                globalStsCache = null
                resolverScope.launch {
                    val _ = runCatching { CipherDeobfuscator.onStreamRejected() }
                }
            }
        }
    }

    private fun isUrlRefused(url: String): Boolean {
        val until = refusedUrls[url] ?: return false
        if (System.currentTimeMillis() >= until) {
            refusedUrls.remove(url)
            return false
        }
        return true
    }

    private val poTokenGenerator = PoTokenGenerator()

    private fun describeStreamUrl(url: String): String =
        try {
            val uri = Uri.parse(url)
            val expire = uri.getQueryParameter("expire")?.toLongOrNull()
            val nowSec = System.currentTimeMillis() / 1000
            buildString {
                append("host=").append(uri.host ?: "?")
                append(" itag=").append(uri.getQueryParameter("itag") ?: "-")
                append(" mime=").append(uri.getQueryParameter("mime") ?: "-")
                append(" c=").append(uri.getQueryParameter("c") ?: "-")
                append(" expire=").append(expire ?: "-")
                if (expire != null) append("(in ").append(expire - nowSec).append("s)")
                append(" hasPot=").append(uri.getQueryParameter("pot") != null)
                append(" nLen=").append(uri.getQueryParameter("n")?.length ?: -1)
                append(" cpn=").append(uri.getQueryParameter("cpn") ?: "-")
                append(" lmt=").append(uri.getQueryParameter("lmt") ?: "-")
                append(" sabr=").append(uri.getQueryParameter("sabr") ?: "-")
                append(" clen=").append(uri.getQueryParameter("clen") ?: "-")
            }
        } catch (e: Exception) {
            "unparseable url (${e.javaClass.simpleName})"
        }

    private fun describeResponse(client: YouTubeClient, response: PlayerResponse?): String =
        try {
            if (response == null) {
                Fix403.kv("client" to client.clientName, "response" to "NULL(requestFailed)")
            } else {
                val adaptive = response.streamingData?.adaptiveFormats.orEmpty()
                val audio = adaptive.filter { it.isAudio }
                Fix403.kv(
                    "client" to client.clientName,
                    "clientVersion" to client.clientVersion,
                    "status" to response.playabilityStatus.status,
                    "reason" to response.playabilityStatus.reason,
                    "hasStreamingData" to (response.streamingData != null),
                    "expiresInSeconds" to response.streamingData?.expiresInSeconds,
                    "adaptiveFormats" to adaptive.size,
                    "audioFormats" to audio.size,
                    "urls" to adaptive.count { !it.url.isNullOrEmpty() },
                    "ciphers" to adaptive.count { !it.signatureCipher.isNullOrEmpty() || !it.cipher.isNullOrEmpty() },

                    "bare" to adaptive.count {
                        it.url.isNullOrEmpty() && it.signatureCipher.isNullOrEmpty() && it.cipher.isNullOrEmpty()
                    },
                    "audioItags" to audio.joinToString("/") { it.itag.toString() }.ifEmpty { "-" },
                    "musicVideoType" to response.videoDetails?.musicVideoType,
                    "title" to response.videoDetails?.title,
                )
            }
        } catch (e: Exception) {
            "describeResponse failed (${e.javaClass.simpleName}: ${e.message})"
        }

    private val MAIN_CLIENT: YouTubeClient = WEB_REMIX

    private val STREAM_FALLBACK_CLIENTS: Array<YouTubeClient> = arrayOf(
        VISIONOS,
        ANDROID_VR_1_65_10,
        TVHTML5,
        TVHTML5_SIMPLY_EMBEDDED_PLAYER,
        ANDROID_VR_1_43_32,
        IPADOS,
        IOS,
        WEB_CREATOR
    )
    private val NORMAL_CONTENT_STREAM_START_INDEX: Int = 0

    private val PRIVATE_TRACK_STREAM_START_INDEX: Int =
        STREAM_FALLBACK_CLIENTS.indexOf(TVHTML5).takeIf { it >= 0 } ?: 0

    data class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val clientName: String = "",
        val userAgent: String = YouTubeClient.USER_AGENT_WEB,
        val includeCookie: Boolean = false,
    )

    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> {
        val key = "${videoId}_${audioQuality.name}_${playlistId.orEmpty()}"
        playbackCache[key]?.let { cached ->
            if (System.currentTimeMillis() < cached.expiresAtMs && !isUrlRefused(cached.data.streamUrl)) {
                Timber.tag(TAG).d("Playback cache HIT for $videoId (${cached.data.clientName})")
                return Result.success(cached.data)
            } else {
                playbackCache.remove(key, cached)
            }
        }
        inFlight[key]?.let { return it.await() }
        val walk = resolverScope.async(start = CoroutineStart.LAZY) {
            resolvePlaybackUncached(videoId, playlistId, audioQuality, connectivityManager).also { result ->
                result.getOrNull()?.let { data ->
                    val ttlSeconds = (data.streamExpiresInSeconds - PLAYBACK_CACHE_SAFETY_MARGIN_S).coerceAtLeast(30)
                    playbackCache[key] = CachedPlayback(
                        data = data,
                        expiresAtMs = System.currentTimeMillis() + ttlSeconds * 1000L,
                    )
                }
            }
        }
        val running = inFlight.putIfAbsent(key, walk)
        if (running != null) {
            walk.cancel()
            return running.await()
        }
        walk.invokeOnCompletion { inFlight.remove(key, walk) }
        walk.start()
        return walk.await()
    }

    private suspend fun resolvePlaybackUncached(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> = runCatching {
        val fx = Fix403.nextId("res")
        Timber.tag(TAG).d("=== PLAYER RESPONSE FOR PLAYBACK ===")
        PlaybackLogManager.log(PlaybackLogLevel.INFO, "Fetching player response", "VideoId: $videoId")
        Timber.tag(TAG).d("videoId: $videoId")
        Timber.tag(TAG).d("playlistId: $playlistId")
        Timber.tag(TAG).d("audioQuality: $audioQuality")

        withTimeoutOrNull(SESSION_READY_WAIT_MS) { App.sessionReady.await() }

        val isUploadedTrack = playlistId == "MLPT" || playlistId?.contains("MLPT") == true
        Timber.tag(TAG).d("Content type detection (preliminary):")
        Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")

        val isLoggedIn = YouTube.cookie != null
        Timber.tag(TAG).d("Authentication status: ${if (isLoggedIn) "LOGGED_IN" else "ANONYMOUS"}")

        Fix403.i(
            fx, "resolve.begin",
            Fix403.kv(
                "videoId" to videoId,
                "playlistId" to playlistId,
                "quality" to audioQuality,
                "uploadedTrack" to isUploadedTrack,
                "loggedIn" to isLoggedIn,
                "thread" to Thread.currentThread().name,
            ),
        )
        Fix403.i(
            fx, "resolve.session",
            Fix403.kv(
                "cookie" to Fix403.redact(YouTube.cookie),
                "visitorData" to Fix403.redact(YouTube.visitorData),
                "dataSyncId" to Fix403.redact(YouTube.dataSyncId),
                "proxy" to (YouTube.proxy?.toString() ?: "none"),
                "locale" to "${YouTube.locale.hl}/${YouTube.locale.gl}",
            ),
        )

        var cachedSts: SignatureTimestampResult? = null
        fun ensureSignatureTimestamp(): SignatureTimestampResult {
            cachedSts?.let { return it }
            globalStsCache?.let { (sts, expiresAt) ->
                if (System.currentTimeMillis() < expiresAt && sts.timestamp != null) {
                    cachedSts = sts
                    Fix403.i(
                        fx, "resolve.sts",
                        Fix403.kv("sts" to sts.timestamp, "source" to "globalCache"),
                    )
                    return sts
                } else {
                    globalStsCache = null
                }
            }
            return getSignatureTimestampOrNull(videoId).also {
                cachedSts = it
                if (it.timestamp != null) {
                    globalStsCache = it to (System.currentTimeMillis() + GLOBAL_STS_TTL_MS)
                }
                Fix403.i(
                    fx, "resolve.sts",
                    Fix403.kv("sts" to it.timestamp, "source" to "NewPipeExtractor"),
                )
            }
        }

        var poTokenAttempted = false
        var poToken: PoTokenResult? = null
        val sessionId = if (isLoggedIn) YouTube.dataSyncId else YouTube.visitorData
        suspend fun ensurePoToken(): PoTokenResult? {
            if (poTokenAttempted) return poToken
            poTokenAttempted = true
            if (sessionId.isNullOrBlank()) {
                Fix403.w(fx, "potoken.skipped", Fix403.kv("reason" to "sessionIdNull"))
                return null
            }
            return try {
                Fix403.timed(fx, "potoken.generate") {
                    poTokenGenerator.getWebClientPoTokenAsync(videoId, sessionId, timeoutMs = 3_500L)
                }.also {
                    poToken = it
                    Fix403.i(
                        fx, "potoken.result",
                        Fix403.kv(
                            "obtained" to (it != null),
                            "playerRequestPoToken" to Fix403.redact(it?.playerRequestPoToken),
                            "streamingDataPoToken" to Fix403.redact(it?.streamingDataPoToken),
                        ),
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.tag(logTag).e(e, "PoToken generation failed: ${e.message}")
                Fix403.fail(fx, "potoken.generate.failed", e)
                null
            }
        }

        val knownAuthRequired = isLoggedIn && isKnownAuthRequired(videoId)
        val mainClientNeedsPoToken = MAIN_CLIENT.useWebPoTokens
        val skipMainClient = isMainClientCircuitOpen() ||
            isClientRefused(videoId, MAIN_CLIENT) ||
            (!isLoggedIn && !isUploadedTrack)

        val shouldParallelVisionOs = isLoggedIn &&
            !isUploadedTrack &&
            !knownAuthRequired &&
            !isClientRefused(videoId, VISIONOS)
        var hedgedVisionOsResponse: PlayerResponse? = null
        val visionOsDeferred: Deferred<PlayerResponse?>? = if (shouldParallelVisionOs) {
            resolverScope.async {
                runCatching {
                    YouTube.player(videoId, playlistId, VISIONOS, null, null).getOrNull()
                }.getOrNull()
            }
        } else {
            null
        }
        val mainPlayerDeferred: Deferred<PlayerResponse?>? = if (skipMainClient) {
            Fix403.w(
                fx, "mainClient.skipped",
                Fix403.kv(
                    "reason" to when {
                        isMainClientCircuitOpen() -> "circuitOpen"
                        isClientRefused(videoId, MAIN_CLIENT) -> "clientRefused"
                        else -> "anonymousFastPath"
                    },
                ),
            )
            null
        } else {
            resolverScope.async {
                val sts = if (MAIN_CLIENT.useSignatureTimestamp) ensureSignatureTimestamp().timestamp else null
                val pot = if (mainClientNeedsPoToken) ensurePoToken() else null
                if (mainClientNeedsPoToken && pot == null) {
                    Fix403.w(fx, "mainClient.skipped", Fix403.kv("reason" to "poTokenUnavailable"))
                    return@async null
                }
                runCatching {
                    Fix403.timed(fx, "mainClient.request") {
                        YouTube.player(
                            videoId,
                            playlistId,
                            MAIN_CLIENT,
                            sts,
                            pot?.playerRequestPoToken,
                        ).getOrThrow()
                    }
                }.onSuccess { recordMainClientSuccess() }
                    .onFailure { e ->
                        recordMainClientFailure()
                        Fix403.fail(fx, "mainClient.player.failed", e)
                    }
                    .getOrNull()
            }
        }

        var mainPlayerResponse: PlayerResponse? = if (visionOsDeferred != null) {
            val fastVision = visionOsDeferred.await()
            hedgedVisionOsResponse = fastVision
            if (fastVision?.playabilityStatus?.status == "OK") {
                mainPlayerDeferred?.cancel()
                null
            } else {
                if (isAuthOrRestrictionStatus(fastVision)) {
                    markRequiresAuth(videoId)
                }
                mainPlayerDeferred?.await()
            }
        } else if (mainPlayerDeferred != null) {
            val fastMain = withTimeoutOrNull(HEDGE_DELAY_MS) { mainPlayerDeferred.await() }
            if (fastMain != null) {
                fastMain
            } else {
                // Start anonymous VISIONOS hedge in parallel while WEB_REMIX finishes.
                if (!isUploadedTrack && !knownAuthRequired && !isClientRefused(videoId, VISIONOS)) {
                    Timber.tag(TAG).d("WEB_REMIX > ${HEDGE_DELAY_MS}ms; hedging anonymous VISIONOS for $videoId")
                    hedgedVisionOsResponse = runCatching {
                        YouTube.player(videoId, playlistId, VISIONOS, null, null).getOrNull()
                    }.getOrNull()
                }
                if (hedgedVisionOsResponse?.playabilityStatus?.status == "OK") {
                    mainPlayerDeferred.cancel()
                    null
                } else {
                    mainPlayerDeferred.await()
                }
            }
        } else {
            null
        }
        Fix403.i(fx, "mainClient.response", describeResponse(MAIN_CLIENT, mainPlayerResponse))

        if (isUploadedTrack || playlistId?.contains("MLPT") == true) {
            println("[PLAYBACK_DEBUG] Main player response status: ${mainPlayerResponse?.playabilityStatus?.status}")
            PlaybackLogManager.log(
                PlaybackLogLevel.DEBUG,
                "Status: ${mainPlayerResponse?.playabilityStatus?.status}",
                "Reason: ${mainPlayerResponse?.playabilityStatus?.reason}"
            )
            println("[PLAYBACK_DEBUG] Adaptive formats count: ${mainPlayerResponse?.streamingData?.adaptiveFormats?.size ?: 0}")
        }

        // Let the single unified auth-first cascade handle age-restricted/LOGIN_REQUIRED tracks
        // so WEB_CREATOR is never invoked twice with redundant WebView/PoToken waits.
        val usedAgeRestrictedClient: YouTubeClient? = null
        val wasOriginallyAgeRestricted: Boolean

        val isAgeRestrictedFromResponse = isAuthOrRestrictionStatus(mainPlayerResponse)
        wasOriginallyAgeRestricted = isAgeRestrictedFromResponse

        val audioConfig = mainPlayerResponse?.playerConfig?.audioConfig
        val videoDetails = mainPlayerResponse?.videoDetails ?: hedgedVisionOsResponse?.videoDetails
        val playbackTracking = mainPlayerResponse?.playbackTracking ?: hedgedVisionOsResponse?.playbackTracking
        var format: PlayerResponse.StreamingData.Format? = null
        var streamUrl: String? = null
        var streamExpiresInSeconds: Int? = null
        var streamPlayerResponse: PlayerResponse? = null
        var resolvedClient: YouTubeClient = MAIN_CLIENT
        // Keep the best unvalidated/unreachable candidate so a slow probe never kills playback on fresh install.
        var fallbackCandidate: PlaybackData? = null
        val retryMainPlayerResponse: PlayerResponse? = if (usedAgeRestrictedClient != null) mainPlayerResponse else null

        val currentStatus = mainPlayerResponse?.playabilityStatus?.status
        val isAgeRestricted = knownAuthRequired ||
            isAuthOrRestrictionStatus(mainPlayerResponse) ||
            isAuthOrRestrictionStatus(hedgedVisionOsResponse)
        if (isAuthOrRestrictionStatus(mainPlayerResponse) || isAuthOrRestrictionStatus(hedgedVisionOsResponse)) {
            markRequiresAuth(videoId)
        }

        if (isAgeRestricted) {
            Timber.tag(logTag).d("Content is still age-restricted (status: $currentStatus), will try fallback clients")
            Timber.tag(TAG)
                .i("Age-restricted content detected: videoId=$videoId, status=$currentStatus")
        }
        val isPrivateTrack = mainPlayerResponse?.videoDetails?.musicVideoType == "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK"
        val clientsToTry: List<YouTubeClient> = if (isLoggedIn && isAgeRestricted) {
            val authPriority = listOf(
                MOBILE,
                WEB_CREATOR,
                ANDROID_CREATOR,
                TVHTML5,
                TVHTML5_SIMPLY_EMBEDDED_PLAYER,
            )
            authPriority + STREAM_FALLBACK_CLIENTS.filter { it !in authPriority }
        } else {
            // Try anonymous-capable clients FIRST for normal songs, then login-required clients.
            val anonymousFirst = STREAM_FALLBACK_CLIENTS.filterNot { it.loginRequired }
            val loginFallback = STREAM_FALLBACK_CLIENTS.filter { it.loginRequired }
            anonymousFirst + loginFallback
        }
        val startIndex = when {
            isPrivateTrack -> PRIVATE_TRACK_STREAM_START_INDEX
            isAgeRestricted -> 0
            mainPlayerResponse?.playabilityStatus?.status == "OK" && !skipMainClient -> -1
            else -> NORMAL_CONTENT_STREAM_START_INDEX
        }

        val cascade = mutableListOf<String>()
        fun logCascade(outcome: String) {
            val line = Fix403.kv("videoId" to videoId, "tried" to cascade.size) + " :: " + cascade.joinToString(" | ")
            Fix403.i(fx, "cascade.$outcome", line)
            if (outcome == "exhausted") {
                println("[PLAYBACK_DEBUG] cascade.$outcome $line")
            }
        }

        for (clientIndex in (startIndex until clientsToTry.size)) {

            format = null
            streamUrl = null
            streamExpiresInSeconds = null
            val client: YouTubeClient
            if (clientIndex == -1) {
                client = MAIN_CLIENT
                streamPlayerResponse = retryMainPlayerResponse ?: mainPlayerResponse
                Timber.tag(logTag).d("Trying stream from MAIN_CLIENT: ${client.clientName}")
            } else {
                client = clientsToTry[clientIndex]
                Timber.tag(logTag)
                    .d("Trying fallback client ${clientIndex + 1}/${clientsToTry.size}: ${client.clientName}")
                if (client.loginRequired && !isLoggedIn && YouTube.cookie == null) {
                    Timber.tag(logTag)
                        .d("Skipping client ${client.clientName} - requires login but user is not logged in")
                    cascade += "${client.clientName}=SKIP(loginRequired)"
                    Fix403.w(
                        fx,
                        "client.skip",
                        Fix403.kv("client" to client.clientName, "reason" to "loginRequiredButAnonymous")
                    )
                    continue
                }
                Timber.tag(logTag).d("Fetching player response for fallback client: ${client.clientName} (${client.clientVersion})")
                if (isClientRefused(videoId, client)) {
                    cascade += "${client.clientName}:${client.clientVersion}=SKIP(clientRefused)"
                    continue
                }
                val clientPoToken = if (client.useWebPoTokens) ensurePoToken()?.playerRequestPoToken else null
                val clientSigTimestamp = if (client.useSignatureTimestamp) {
                    ensureSignatureTimestamp().timestamp
                } else {
                    null
                }
                Fix403.i(
                    fx, "client.request",
                    Fix403.kv(
                        "idx" to "${clientIndex + 1}/${clientsToTry.size}",
                        "client" to client.clientName,
                        "clientVersion" to client.clientVersion,
                        "loginSupported" to client.loginSupported,
                        "useWebPoTokens" to client.useWebPoTokens,
                        "sts" to clientSigTimestamp,
                        "poToken" to Fix403.redact(clientPoToken),
                    ),
                )
                streamPlayerResponse = if (client == VISIONOS && hedgedVisionOsResponse != null) {
                    hedgedVisionOsResponse.also { hedgedVisionOsResponse = null }
                } else {
                    Fix403.trap(fx, "client.request.${client.clientName}") {
                        Fix403.timed(fx, "client.http.${client.clientName}") {
                            YouTube.player(videoId, playlistId, client, clientSigTimestamp, clientPoToken)
                                .onFailure { Fix403.fail(fx, "client.player.failed.${client.clientName}", it) }
                                .getOrNull()
                        }
                    }
                }
                Fix403.i(fx, "client.response", describeResponse(client, streamPlayerResponse))
            }
            if (streamPlayerResponse?.playabilityStatus?.status == "OK") {
                Timber.tag(logTag)
                    .d("Player response status OK for client: ${if (clientIndex == -1) MAIN_CLIENT.clientName else clientsToTry[clientIndex].clientName}")
                var responseToUse = streamPlayerResponse
                format = findFormat(responseToUse, audioQuality, connectivityManager)
                if (format == null && !wasOriginallyAgeRestricted) {
                    val newPipeResponse = YouTube.newPipePlayer(videoId, streamPlayerResponse)
                    if (newPipeResponse != null) {
                        responseToUse = newPipeResponse
                        format = findFormat(responseToUse, audioQuality, connectivityManager)
                    }
                }
                if (format == null) {
                    Timber.tag(logTag)
                        .d("No suitable format found for client: ${if (clientIndex == -1) MAIN_CLIENT.clientName else clientsToTry[clientIndex].clientName}")
                    cascade += "${client.clientName}=NO_FORMAT"
                    Fix403.w(
                        fx, "client.noFormat",
                        Fix403.kv("client" to client.clientName, "quality" to audioQuality) + " " +
                                describeResponse(client, responseToUse),
                    )
                    continue
                }

                Timber.tag(logTag).d("Format found: ${format.mimeType}, bitrate: ${format.bitrate}")
                val urlSource = when {
                    !format.url.isNullOrEmpty() -> "FORMAT_URL"
                    !format.signatureCipher.isNullOrEmpty() || !format.cipher.isNullOrEmpty() -> "SIG_CIPHER"
                    else -> "NEWPIPE_OR_NONE"
                }
                streamUrl = Fix403.trap(fx, "findUrl.${client.clientName}") {
                    findUrlOrNull(format, videoId, responseToUse, skipNewPipe = wasOriginallyAgeRestricted)
                }
                Fix403.i(
                    fx, "client.url",
                    Fix403.kv(
                        "client" to client.clientName,
                        "itag" to format.itag,
                        "mime" to format.mimeType,
                        "bitrate" to format.bitrate,
                        "urlSource" to urlSource,
                        "resolved" to (streamUrl != null),
                    ) + if (streamUrl != null) " " + describeStreamUrl(streamUrl) else "",
                )
                if (streamUrl == null) {
                    Timber.tag(logTag).d("Stream URL not found for format")
                    cascade += "${client.clientName}=NO_URL($urlSource)"
                    Fix403.w(fx, "client.noUrl", Fix403.kv("client" to client.clientName, "urlSource" to urlSource))
                    continue
                }
                val currentClient = if (clientIndex == -1) {
                    usedAgeRestrictedClient ?: MAIN_CLIENT
                } else {
                    clientsToTry[clientIndex]
                }

                val isPrivatelyOwnedTrack =
                    streamPlayerResponse.videoDetails?.musicVideoType == "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK"
                val musicVideoType = streamPlayerResponse.videoDetails?.musicVideoType

                Timber.tag(TAG).d("=== N-TRANSFORM DECISION ===")
                Timber.tag(TAG).d("Content type analysis:")
                Timber.tag(TAG).d("  musicVideoType: $musicVideoType")
                Timber.tag(TAG).d("  isPrivatelyOwnedTrack: $isPrivatelyOwnedTrack")
                Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")
                Timber.tag(TAG).d("  wasOriginallyAgeRestricted: $wasOriginallyAgeRestricted")
                Timber.tag(TAG).d("Client analysis:")
                Timber.tag(TAG).d("  currentClient: ${currentClient.clientName}")
                Timber.tag(TAG).d("  useWebPoTokens: ${currentClient.useWebPoTokens}")
                val needsNTransform = currentClient.useWebPoTokens ||
                        currentClient.clientName in listOf(
                            "WEB",
                            "WEB_REMIX",
                            "WEB_CREATOR",
                            "TVHTML5",
                            "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                        ) ||
                        isPrivatelyOwnedTrack
                Timber.tag(TAG).d("N-transform decision:")
                Timber.tag(TAG).d("  needsNTransform: $needsNTransform")
                Timber.tag(TAG).d(
                    "  Reason: useWebPoTokens=${currentClient.useWebPoTokens}, " +
                            "clientInList=${
                                currentClient.clientName in listOf(
                                    "WEB",
                                    "WEB_REMIX",
                                    "WEB_CREATOR",
                                    "TVHTML5",
                                    "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                                )
                            }, " +
                            "isPrivatelyOwnedTrack=$isPrivatelyOwnedTrack"
                )
                if (needsNTransform) {
                    val nTransformOk = try {
                        Timber.tag(TAG).d("Applying n-transform to stream URL...")
                        val originalUrl = streamUrl
                        streamUrl = CipherDeobfuscator.transformNParamInUrl(streamUrl)
                        val urlChanged = originalUrl != streamUrl
                        Timber.tag(TAG).d("  N-transform done (changed=$urlChanged)")

                        val needsPoToken =
                            (currentClient.useWebPoTokens || isPrivatelyOwnedTrack) && poToken?.streamingDataPoToken != null
                        if (needsPoToken) {
                            val separator = if ("?" in streamUrl) "&" else "?"
                            streamUrl = "${streamUrl}${separator}pot=${Uri.encode(poToken!!.streamingDataPoToken)}"
                        }
                        true
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "N-transform or pot append failed for ${currentClient.clientName}: ${e.message}")
                        false
                    }
                    if (!nTransformOk) {
                        markClientRefused(videoId, currentClient)
                        cascade += "${currentClient.clientName}:${currentClient.clientVersion}=N_TRANSFORM_FAILED"
                        continue
                    }
                } else {
                    Timber.tag(TAG).d("Skipping n-transform (not required for this client/content)")
                }

                streamExpiresInSeconds = streamPlayerResponse.streamingData?.expiresInSeconds
                    ?: runCatching {
                        val expireSec = Uri.parse(streamUrl).getQueryParameter("expire")?.toLongOrNull()
                        if (expireSec != null) {
                            (expireSec - (System.currentTimeMillis() / 1000L)).toInt().coerceAtLeast(300)
                        } else {
                            null
                        }
                    }.getOrNull()
                    ?: 18_000

                Timber.tag(logTag).d("Stream expires in: $streamExpiresInSeconds seconds")

                val isPrivatelyOwned =
                    streamPlayerResponse.videoDetails?.musicVideoType == "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK"

                if (clientIndex == clientsToTry.size - 1 || isPrivatelyOwned) {
                    resolvedClient = currentClient
                    Timber.tag(TAG)
                        .i("Playback: client=${currentClient.clientName}, videoId=$videoId, private=$isPrivatelyOwned")
                    cascade += "${currentClient.clientName}=ACCEPTED(unvalidated)"
                    Fix403.i(
                        fx, "client.accepted",
                        Fix403.kv(
                            "client" to currentClient.clientName,
                            "validated" to false,
                            "why" to if (isPrivatelyOwned) "privatelyOwnedTrack" else "lastFallbackClient",
                            "expiresInSeconds" to streamExpiresInSeconds,
                        ) + " " + describeStreamUrl(streamUrl),
                    )
                    logCascade("resolved")
                    break
                }

                if (isUrlRefused(streamUrl)) {
                    Timber.tag(logTag).d("Skipping previously refused URL for client: ${currentClient.clientName}")
                    cascade += "${currentClient.clientName}=REJECTED(cachedRefusal)"
                    continue
                }

                val shouldAttachCookie = currentClient.loginSupported && isLoggedIn
                val probeResult = validateStatus(
                    url = streamUrl,
                    contentLength = format.contentLength,
                    userAgent = currentClient.userAgent,
                    includeCookie = shouldAttachCookie,
                    isWebClient = currentClient.clientName in setOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER"),
                    label = "videoId=$videoId client=${currentClient.clientName}:${currentClient.clientVersion}",
                )
                when (probeResult) {
                    ProbeResult.OK -> {
                        resolvedClient = currentClient
                        Timber.tag(TAG).i("Playback (probed OK): client=${currentClient.clientName}:${currentClient.clientVersion}, videoId=$videoId")
                        cascade += "${currentClient.clientName}:${currentClient.clientVersion}=ACCEPTED(probed)"
                        logCascade("resolved")
                        break
                    }
                    ProbeResult.UNREACHABLE -> {
                        // Do NOT refuse a client just because the probe timed out or network was slow.
                        if (fallbackCandidate == null) {
                            fallbackCandidate = PlaybackData(
                                audioConfig = audioConfig,
                                videoDetails = videoDetails ?: streamPlayerResponse.videoDetails,
                                playbackTracking = playbackTracking ?: streamPlayerResponse.playbackTracking,
                                format = format,
                                streamUrl = streamUrl,
                                streamExpiresInSeconds = streamExpiresInSeconds,
                                clientName = "${currentClient.clientName}:${currentClient.clientVersion}",
                                userAgent = currentClient.userAgent,
                                includeCookie = shouldAttachCookie,
                            )
                        }
                        cascade += "${currentClient.clientName}:${currentClient.clientVersion}=UNREACHABLE(keptAsFallback)"
                        Timber.tag(TAG).w("Probe unreachable for client=${currentClient.clientName}:${currentClient.clientVersion}; keeping as fallback and trying next")
                    }
                    ProbeResult.REFUSED -> {
                        // On dual-stack networks, try pinning YouTube traffic to IPv4 once and re-probing.
                        val retriedIpv4 = if (SharedHttpClient.tryBeginIpv4Trial()) {
                            Timber.tag(TAG).w("REFUSED for ${currentClient.clientName}; retrying probe over IPv4")
                            validateStatus(
                                url = streamUrl,
                                contentLength = format.contentLength,
                                userAgent = currentClient.userAgent,
                                includeCookie = shouldAttachCookie,
                                isWebClient = currentClient.clientName in setOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER"),
                                label = "videoId=$videoId client=${currentClient.clientName}:${currentClient.clientVersion} ipv4-trial",
                            ) == ProbeResult.OK
                        } else {
                            false
                        }
                        if (retriedIpv4) {
                            resolvedClient = currentClient
                            cascade += "${currentClient.clientName}:${currentClient.clientVersion}=ACCEPTED(ipv4Trial)"
                            logCascade("resolved-ipv4")
                            break
                        }
                        markClientRefused(videoId, currentClient)
                        refusedUrls[streamUrl] = System.currentTimeMillis() + REFUSAL_TTL_MS
                        cascade += "${currentClient.clientName}:${currentClient.clientVersion}=REJECTED(refused)"
                        Timber.tag(TAG).w("Probe REFUSED for client=${currentClient.clientName}:${currentClient.clientVersion}, trying next fallback")
                    }
                }
            } else {
                Timber.tag(logTag)
                    .d("Player response status not OK: ${streamPlayerResponse?.playabilityStatus?.status}, reason: ${streamPlayerResponse?.playabilityStatus?.reason}")
                cascade += "${client.clientName}=NOT_OK(${streamPlayerResponse?.playabilityStatus?.status ?: "null"})"
                Fix403.w(
                    fx, "client.notOk",
                    Fix403.kv(
                        "client" to client.clientName,
                        "status" to streamPlayerResponse?.playabilityStatus?.status,
                        "reason" to streamPlayerResponse?.playabilityStatus?.reason,
                    ),
                )
            }
        }
        if (streamUrl == null || format == null || streamExpiresInSeconds == null || streamPlayerResponse == null) {
            val newPipeFailsafe = runCatching {
                val streams = NewPipeExtractor.extractAudioStreams(videoId)
                val chosen = when (audioQuality) {
                    AudioQuality.LOW -> streams.minByOrNull { it.bitrate }
                    AudioQuality.HIGH -> streams.filter { it.mimeType.startsWith("audio/webm") }
                        .maxByOrNull { it.bitrate } ?: streams.maxByOrNull { it.bitrate }
                    AudioQuality.AUTO -> if (connectivityManager.isActiveNetworkMetered) {
                        streams.filter { it.mimeType.startsWith("audio/webm") && it.bitrate <= 140_000 }
                            .maxByOrNull { it.bitrate } ?: streams.minByOrNull { it.bitrate }
                    } else {
                        streams.filter { it.mimeType.startsWith("audio/webm") }
                            .maxByOrNull { it.bitrate } ?: streams.maxByOrNull { it.bitrate }
                    }
                }
                chosen?.let { s ->
                    val synthFormat = PlayerResponse.StreamingData.Format(
                        itag = s.itag,
                        url = s.url,
                        mimeType = s.mimeType,
                        bitrate = s.bitrate,
                        width = null,
                        height = null,
                        contentLength = s.contentLength.takeIf { it > 0L },
                        quality = "tiny",
                        fps = null,
                        qualityLabel = null,
                        averageBitrate = s.bitrate,
                        audioQuality = if (s.bitrate >= 120_000) "AUDIO_QUALITY_MEDIUM" else "AUDIO_QUALITY_LOW",
                        approxDurationMs = s.lengthSeconds?.let { "${it * 1000L}" },
                        audioSampleRate = 48_000,
                        audioChannels = 2,
                        loudnessDb = null,
                        lastModified = null,
                        signatureCipher = null,
                        cipher = null,
                        audioTrack = null,
                    )
                    PlaybackData(
                        audioConfig = audioConfig,
                        videoDetails = videoDetails,
                        playbackTracking = playbackTracking,
                        format = synthFormat,
                        streamUrl = s.url,
                        streamExpiresInSeconds = 18_000,
                        clientName = "NEWPIPE_FAILSAFE",
                        userAgent = YouTubeClient.USER_AGENT_WEB,
                        includeCookie = false,
                    )
                }
            }.getOrNull()
            if (newPipeFailsafe != null) {
                Timber.tag(TAG).i("Tier-2 NewPipeExtractor failsafe resolved $videoId (itag=${newPipeFailsafe.format.itag})")
                logCascade("resolved-newpipe-failsafe")
                return@runCatching newPipeFailsafe
            }

            fallbackCandidate?.let { candidate ->
                Timber.tag(TAG).w("All probes unreachable for $videoId; using fallback candidate ${candidate.clientName}")
                logCascade("resolved-fallback-candidate")
                return@runCatching candidate
            }
        }
        if (streamPlayerResponse == null) {
            Timber.tag(logTag).e("Bad stream player response - all clients failed")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: All clients failed for uploaded track videoId=$videoId")
            }
            logCascade("exhausted")
            Fix403.e(fx, "resolve.failed", Fix403.kv("videoId" to videoId, "why" to "badStreamPlayerResponse"))
            throw Exception("Bad stream player response")
        }
        if (streamPlayerResponse.playabilityStatus.status != "OK") {
            val errorReason = streamPlayerResponse.playabilityStatus.reason
            Timber.tag(logTag).e("Playability status not OK: $errorReason")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: Playability not OK for uploaded track - status=${streamPlayerResponse.playabilityStatus.status}, reason=$errorReason")
            }
            logCascade("exhausted")
            Fix403.e(
                fx, "resolve.failed",
                Fix403.kv(
                    "videoId" to videoId,
                    "why" to "playabilityNotOk",
                    "status" to streamPlayerResponse.playabilityStatus.status,
                    "reason" to errorReason,
                ),
            )
            throw PlaybackException(
                errorReason,
                null,
                PlaybackException.ERROR_CODE_REMOTE_ERROR
            )
        }

        if (streamExpiresInSeconds == null) {
            Timber.tag(logTag).e("Missing stream expire time")
            logCascade("exhausted")
            Fix403.e(fx, "resolve.failed", Fix403.kv("videoId" to videoId, "why" to "missingExpireTime"))
            throw Exception("Missing stream expire time")
        }

        if (format == null) {
            Timber.tag(logTag).e("Could not find format")
            logCascade("exhausted")
            Fix403.e(fx, "resolve.failed", Fix403.kv("videoId" to videoId, "why" to "noFormat"))
            throw Exception("Could not find format")
        }

        if (streamUrl == null) {
            Timber.tag(logTag).e("Could not find stream url")
            logCascade("exhausted")
            Fix403.e(fx, "resolve.failed", Fix403.kv("videoId" to videoId, "why" to "noStreamUrl"))
            throw Exception("Could not find stream url")
        }
        Fix403.i(
            fx, "resolve.success",
            Fix403.kv("videoId" to videoId, "itag" to format.itag, "expiresInSeconds" to streamExpiresInSeconds) +
                    " " + describeStreamUrl(streamUrl),
        )

        Timber.tag(logTag)
            .d("Successfully obtained playback data with format: ${format.mimeType}, bitrate: ${format.bitrate}")
        if (isUploadedTrack) {
            println(
                "[PLAYBACK_DEBUG] SUCCESS: Got playback data for uploaded track - format=${format.mimeType}, streamUrl=${
                    streamUrl.take(
                        100
                    )
                }..."
            )
        }
        PlaybackData(
            audioConfig = audioConfig,
            videoDetails = videoDetails,
            playbackTracking = playbackTracking,
            format = format,
            streamUrl = streamUrl,
            streamExpiresInSeconds = streamExpiresInSeconds,
            clientName = "${resolvedClient.clientName}:${resolvedClient.clientVersion}",
            userAgent = resolvedClient.userAgent,
            includeCookie = resolvedClient.loginSupported && isLoggedIn,
        )
    }.onFailure { e ->
        println("[PLAYBACK_DEBUG] EXCEPTION during playback for videoId=$videoId: ${e::class.simpleName}: ${e.message}")
        e.printStackTrace()
        Fix403.fail(
            Fix403.nextId("resolve-fail"), "resolve.exception", e,
            Fix403.kv("videoId" to videoId, "playlistId" to playlistId),
        )
    }

    suspend fun playerResponseForMetadata(
        videoId: String,
        playlistId: String? = null,
    ): Result<PlayerResponse> {
        Timber.tag(logTag)
            .d("Fetching metadata-only player response for videoId: $videoId using MAIN_CLIENT: ${MAIN_CLIENT.clientName}")
        return YouTube.player(videoId, playlistId, client = WEB_REMIX)
            .onSuccess { Timber.tag(logTag).d("Successfully fetched metadata") }
            .onFailure { Timber.tag(logTag).e(it, "Failed to fetch metadata") }
    }

    private fun findFormat(
        playerResponse: PlayerResponse,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): PlayerResponse.StreamingData.Format? {
        Timber.tag(logTag)
            .d("Finding format with audioQuality: $audioQuality, network metered: ${connectivityManager.isActiveNetworkMetered}")
        val allAudioFormats = playerResponse.streamingData?.adaptiveFormats
            ?.filter { it.isAudio && it.isOriginal } ?: emptyList()
        val formats = allAudioFormats.filter {
            !it.url.isNullOrEmpty() || !it.signatureCipher.isNullOrEmpty() || !it.cipher.isNullOrEmpty()
        }.ifEmpty { allAudioFormats }

        if (formats.isEmpty()) return null

        val format = when (audioQuality) {
            AudioQuality.AUTO -> {
                if (connectivityManager.isActiveNetworkMetered) {
                    formats.filter { it.mimeType.startsWith("audio/webm") && it.bitrate <= 140_000 }
                        .maxByOrNull { it.bitrate }
                        ?: formats.minByOrNull { it.bitrate }
                } else {
                    formats.filter { it.mimeType.startsWith("audio/webm") }
                        .maxByOrNull { it.bitrate }
                        ?: formats.maxByOrNull { it.bitrate }
                }
            }
            AudioQuality.HIGH -> {
                formats.filter { it.mimeType.startsWith("audio/webm") }
                    .maxByOrNull { it.bitrate }
                    ?: formats.maxByOrNull { it.bitrate }
            }
            AudioQuality.LOW -> {
                formats.minByOrNull { it.bitrate }
            }
        }

        if (format != null) {
            Timber.tag(logTag).d("Selected format: ${format.mimeType}, bitrate: ${format.bitrate}, audioQuality: ${format.audioQuality}")
        } else {
            Timber.tag(logTag).d("No suitable audio format found")
        }

        return format
    }

    private fun validateStatus(
        url: String,
        contentLength: Long? = null,
        userAgent: String = YouTubeClient.USER_AGENT_WEB,
        includeCookie: Boolean = false,
        isWebClient: Boolean = false,
        label: String = "",
    ): ProbeResult {
        Timber.tag(logTag).d("Validating stream URL status $label")
        return try {
            val length = contentLength ?: url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull()
            val start = if (length != null && length > AUTH_BOUNDARY_BYTES + PROBE_READ_BYTES) {
                AUTH_BOUNDARY_BYTES
            } else {
                0L
            }
            val range = if (length != null && length > start) {
                "bytes=$start-${minOf(start + PROBE_READ_BYTES, length) - 1}"
            } else {
                "bytes=$start-${start + PROBE_READ_BYTES - 1}"
            }
            val requestBuilder = okhttp3.Request.Builder()
                .url(url)
                .addHeader("Range", range)
                .addHeader("User-Agent", userAgent)

            if (isWebClient) {
                requestBuilder.addHeader("Origin", "https://music.youtube.com")
                requestBuilder.addHeader("Referer", "https://music.youtube.com/")
            }
            if (includeCookie) {
                YouTube.cookie?.let { cookie ->
                    requestBuilder.addHeader("Cookie", cookie)
                }
            }
            prober.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code
                val contentType = response.header("Content-Type")
                when {
                    code == 401 || code == 403 || code == 404 || code == 410 -> {
                        Timber.tag(logTag)
                            .w("Stream URL REFUSED: code=$code type=$contentType range=$range $label ${describeStreamUrl(url)}")
                        ProbeResult.REFUSED
                    }
                    (code in 200..299 || code == 416) &&
                        (contentType == null || contentType.startsWith("audio/") || contentType.startsWith("application/octet-stream")) -> {
                        Timber.tag(logTag).d("Stream URL validation: code=$code range=$range accepted $label")
                        ProbeResult.OK
                    }
                    code in 200..299 -> {
                        Timber.tag(logTag)
                            .w("Stream URL REFUSED (non-audio): code=$code type=$contentType $label ${describeStreamUrl(url)}")
                        ProbeResult.REFUSED
                    }
                    else -> {
                        Timber.tag(logTag).w("Stream URL probe UNREACHABLE: code=$code $label")
                        ProbeResult.UNREACHABLE
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag(logTag).w(e, "Stream URL probe unreachable $label")
            ProbeResult.UNREACHABLE
        }
    }

    data class SignatureTimestampResult(
        val timestamp: Int?,
        val isAgeRestricted: Boolean
    )

    private fun getSignatureTimestampOrNull(videoId: String): SignatureTimestampResult {
        Timber.tag(logTag).d("Getting signature timestamp for videoId: $videoId")
        val result = NewPipeExtractor.getSignatureTimestamp(videoId)
        return result.fold(
            onSuccess = { timestamp ->
                Timber.tag(logTag).d("Signature timestamp obtained: $timestamp")
                SignatureTimestampResult(timestamp, isAgeRestricted = false)
            },
            onFailure = { error ->
                val isAgeRestricted = error.message?.contains("age-restricted", ignoreCase = true) == true ||
                        error.cause?.message?.contains("age-restricted", ignoreCase = true) == true
                if (isAgeRestricted) {
                    Timber.tag(logTag).d("Age-restricted content detected from NewPipe")
                    Timber.tag(TAG).i("Age-restricted detected early via NewPipe: videoId=$videoId")
                } else {
                    Timber.tag(logTag).e(error, "Failed to get signature timestamp")
                    reportException(error)
                }
                SignatureTimestampResult(null, isAgeRestricted)
            }
        )
    }

    private suspend fun findUrlOrNull(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        playerResponse: PlayerResponse,
        skipNewPipe: Boolean = false,
        videoOnly: Boolean = false,
    ): String? {
        val engine = playbackEngine
        Timber.tag(logTag)
            .d("Finding stream URL for format: ${format.mimeType}, videoId: $videoId, engine: $engine, skipNewPipe: $skipNewPipe")
        if (!format.url.isNullOrEmpty()) {
            Timber.tag(logTag).d("Using URL from format directly")
            return format.url
        }
        val useCipher = engine == PlaybackEngine.POTOKEN || engine == PlaybackEngine.AUTO
        if (useCipher) {
            val signatureCipher = format.signatureCipher ?: format.cipher
            if (!signatureCipher.isNullOrEmpty()) {
                Timber.tag(logTag).d("Format has signatureCipher, using custom deobfuscation (engine=$engine)")
                try {
                    val customDeobfuscatedUrl = CipherDeobfuscator.deobfuscateStreamUrl(signatureCipher, videoId)
                    if (customDeobfuscatedUrl != null) {
                        Timber.tag(logTag).d("Stream URL obtained via custom cipher deobfuscation")
                        return customDeobfuscatedUrl
                    }
                } catch (e: Exception) {
                    Timber.tag(logTag).e(e, "Custom cipher deobfuscation failed")
                }
                Timber.tag(logTag).d("Custom cipher deobfuscation failed or returned null")
            }
        }

        val useBravePipe = engine == PlaybackEngine.BRAVEPIPE || engine == PlaybackEngine.AUTO
        if (useBravePipe) {
            // Always allow NewPipe's local signature deobfuscator on the already-fetched format
            // (crucial when authenticated WEB_CREATOR returns a signatureCipher and CipherWebView misses).
            try {
                val deobfuscatedUrl = NewPipeExtractor.getStreamUrl(format, videoId)
                if (deobfuscatedUrl != null) {
                    Timber.tag(logTag).d("Stream URL obtained via NewPipe deobfuscation")
                    return deobfuscatedUrl
                }
            } catch (e: Exception) {
                Timber.tag(logTag).e(e, "NewPipe deobfuscation failed")
                println("[PLAYBACK_DEBUG] NewPipe local deobfuscation failed for $videoId: ${e::class.simpleName}: ${e.message}")
            }
            if (skipNewPipe) {
                Timber.tag(logTag).d("Skipping anonymous StreamInfo fallback for age-restricted content")
            } else {
                Timber.tag(logTag).d("Trying StreamInfo fallback for URL")
                try {
                    val streamUrls = YouTube.getNewPipeStreamUrls(videoId)
                    if (streamUrls.isNotEmpty()) {
                        val streamUrl = streamUrls.find { it.first == format.itag }?.second
                        if (streamUrl != null) {
                            Timber.tag(logTag).d("Stream URL obtained from StreamInfo")
                            return streamUrl
                        }
                        val fallbackStream = streamUrls.find { urlPair ->
                            playerResponse.streamingData?.adaptiveFormats?.any {
                                it.itag == urlPair.first && if (videoOnly) (!it.isAudio && it.mimeType.startsWith("video/")) else it.isAudio
                            } == true
                        }?.second

                        if (fallbackStream != null) {
                            Timber.tag(logTag).d("Stream URL obtained from StreamInfo (different itag, videoOnly=$videoOnly)")
                            return fallbackStream
                        }
                    }
                } catch (e: Exception) {
                    Timber.tag(logTag).e(e, "StreamInfo fallback failed")
                }
            }
        }

        Timber.tag(logTag).e("Failed to get stream URL")
        return null
    }

    fun forceRefreshForVideo(videoId: String) {
        Timber.tag(logTag).d("Force refreshing for videoId: $videoId (keeping active client refusals so retry moves to next client)")
        refusedUrls.clear()
    }

    data class VideoStream(
        val url: String,
        val userAgent: String,
        val height: Int,
        val availableHeights: List<Int>,
        val aspect: Float,
        val clientName: String,
    )

    internal const val MIN_VIDEO_ASPECT = 1.15f

    internal fun selectVideoFormat(
        formats: List<PlayerResponse.StreamingData.Format>,
        maxHeight: Int,
    ): PlayerResponse.StreamingData.Format? {
        val videoOnly = formats.filter { format ->
            val width = format.width ?: return@filter false
            val height = format.height ?: return@filter false
            !format.isAudio &&
                format.mimeType.startsWith("video/") &&
                height >= 240 &&
                width.toFloat() / height >= MIN_VIDEO_ASPECT
        }
        if (videoOnly.isEmpty()) return null
        val withinCap = videoOnly.filter { (it.height ?: Int.MAX_VALUE) <= maxHeight }.ifEmpty { videoOnly }
        val mp4Preferred = withinCap.filter { it.mimeType.startsWith("video/mp4") }.ifEmpty { withinCap }
        return mp4Preferred.maxWithOrNull(compareBy<PlayerResponse.StreamingData.Format> { it.height ?: 0 }.thenBy { it.bitrate })
    }

    suspend fun resolveVideoStream(
        videoId: String,
        maxHeight: Int = 480,
        skipClients: Set<String> = emptySet(),
    ): VideoStream? {
        val allClients = STREAM_FALLBACK_CLIENTS.toList() + MAIN_CLIENT
        val clients = (allClients.filterNot { it.useWebPoTokens } + allClients.filter { it.useWebPoTokens })
            .distinctBy { it.clientName }
            .filterNot { it.clientName in skipClients }

        val sessionId = if (YouTube.cookie != null) YouTube.dataSyncId else YouTube.visitorData
        var cachedPoToken: PoTokenResult? = null
        var attemptedPoToken = false

        for (client in clients) {
            val sigTimestamp = if (client.useSignatureTimestamp) getSignatureTimestampOrNull(videoId).timestamp else null
            if (client.useWebPoTokens && !attemptedPoToken && sessionId != null) {
                attemptedPoToken = true
                cachedPoToken = runCatching {
                    poTokenGenerator.getWebClientPoToken(videoId, sessionId)
                }.getOrNull()
            }
            val playerPoToken = if (client.useWebPoTokens) cachedPoToken?.playerRequestPoToken else null
            val response = YouTube.player(videoId, null, client, sigTimestamp, playerPoToken).getOrNull() ?: continue
            if (response.playabilityStatus.status != "OK") continue
            val resolvedResponse = YouTube.newPipePlayer(videoId, response) ?: response
            val adaptive = resolvedResponse.streamingData?.adaptiveFormats.orEmpty()
            val format = selectVideoFormat(adaptive, maxHeight) ?: continue
            val width = format.width ?: 0
            val height = format.height ?: 0
            if (width <= 0 || height <= 0) continue
            val aspect = width.toFloat() / height.toFloat()
            if (aspect < MIN_VIDEO_ASPECT) continue
            val rawUrl = findUrlOrNull(format, videoId, resolvedResponse, skipNewPipe = false, videoOnly = true) ?: continue
            val url = if (client.useWebPoTokens && cachedPoToken?.streamingDataPoToken != null && !rawUrl.contains("pot=")) {
                val sep = if ('?' in rawUrl) '&' else '?'
                "$rawUrl${sep}pot=${cachedPoToken.streamingDataPoToken}"
            } else {
                rawUrl
            }
            val heights = adaptive
                .filter { !it.isAudio && it.mimeType.startsWith("video/") && (it.height ?: 0) >= 240 }
                .mapNotNull { it.height }
                .distinct()
                .sortedDescending()
            return VideoStream(
                url = url,
                userAgent = client.userAgent,
                height = height,
                availableHeights = heights,
                aspect = aspect,
                clientName = client.clientName,
            )
        }
        return null
    }
}
