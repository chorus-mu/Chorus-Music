package com.music.innertube

import com.music.innertube.SharedHttpClient
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse
import io.ktor.http.URLBuilder
import io.ktor.http.parseQueryString
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

private const val NEXT_ENDPOINT = "/youtubei/v1/next"
private const val EMPTY_NEXT_RESPONSE =
    """{"responseContext":{},"contents":{},"currentVideoEndpoint":{},"trackingParams":""}"""
private const val EXTRACTOR_TIMEOUT_SECONDS = 5L

class NewPipeDownloaderImpl(
    proxy: Proxy?,
    proxyAuth: String? = null,
) : Downloader() {
    private val client: OkHttpClient by lazy {
        SharedHttpClient.client.newBuilder()
            // Dedicated pool prevents inheriting stale keep-alive sockets from Innertube POSTs.
            .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
            .callTimeout(EXTRACTOR_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        if (NEXT_ENDPOINT in url) {
            return Response(200, "OK", emptyMap(), EMPTY_NEXT_RESPONSE, url)
        }
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder =
            okhttp3.Request
                .Builder()
                .method(httpMethod, dataToSend?.toRequestBody())
                .url(url)
                .addHeader("User-Agent", YouTubeClient.USER_AGENT_WEB)
                .also { builder -> YouTube.cookie?.let { builder.addHeader("Cookie", it) } }

        headers.forEach { (headerName, headerValueList) ->
            if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                headerValueList.forEach { headerValue ->
                    requestBuilder.addHeader(headerName, headerValue)
                }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }

        val response = client.newCall(requestBuilder.build()).execute()

        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val responseBodyToReturn = response.body.string()
        val latestUrl = response.request.url.toString()
        return Response(response.code, response.message, response.headers.toMultimap(), responseBodyToReturn, latestUrl)
    }
}

class NewPipeUtils(
    downloader: Downloader,
) {
    init {
        NewPipe.init(downloader)
    }

    fun getSignatureTimestamp(videoId: String): Result<Int> =
        runCatching {
            YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
        }

    fun getStreamUrl(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
    ): String? =
        try {
            val url =
                format.url ?: format.signatureCipher?.let { signatureCipher ->
                    val params = parseQueryString(signatureCipher)
                    val obfuscatedSignature =
                        params["s"]
                            ?: throw ParsingException("Could not parse cipher signature")
                    val signatureParam =
                        params["sp"]
                            ?: throw ParsingException("Could not parse cipher signature parameter")
                    val url =
                        params["url"]?.let { URLBuilder(it) }
                            ?: throw ParsingException("Could not parse cipher url")
                    url.parameters[signatureParam] =
                        YoutubeJavaScriptPlayerManager.deobfuscateSignature(
                            videoId,
                            obfuscatedSignature,
                        )
                    url.toString()
                } ?: throw ParsingException("Could not find format url")

            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(
                videoId,
                url,
            )
        } catch (e: Exception) {
            println("[PLAYBACK_DEBUG] NewPipeUtils.getStreamUrl failed for $videoId: ${e::class.simpleName}: ${e.message}")
            null
        }
}

object NewPipeExtractor {
    private var newPipeDownloader: NewPipeDownloaderImpl? = null
    private var newPipeUtils: NewPipeUtils? = null
    private var isInitialized = false

    fun init() {
        if (!isInitialized) {
            newPipeDownloader = NewPipeDownloaderImpl(
                proxy = YouTube.proxy,
                proxyAuth = YouTube.proxyAuth
            )
            newPipeUtils = NewPipeUtils(newPipeDownloader!!)
            isInitialized = true
        }
    }

    fun getSignatureTimestamp(videoId: String): Result<Int> {
        init()
        return newPipeUtils?.getSignatureTimestamp(videoId)
            ?: Result.failure(Exception("NewPipeUtils not initialized"))
    }

    fun getStreamUrl(
        format: PlayerResponse.StreamingData.Format,
        videoId: String
    ): String? {
        init()
        return newPipeUtils?.getStreamUrl(format, videoId)
    }

    private val extractionLock = Any()

    data class ExtractedAudioStream(
        val url: String,
        val itag: Int,
        val mimeType: String,
        val bitrate: Int,
        val contentLength: Long,
        val title: String? = null,
        val lengthSeconds: Long? = null,
    )

    fun extractAudioStreams(videoId: String): List<ExtractedAudioStream> = synchronized(extractionLock) {
        init()
        return try {
            val extractor = NewPipe.getService(0)
                .getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val title = runCatching { extractor.name }.getOrNull()
            val lengthSec = runCatching { extractor.length }.getOrNull()
            extractor.audioStreams.mapNotNull { stream ->
                val url = stream.content.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val itag = stream.itagItem?.id ?: return@mapNotNull null
                val mime = stream.format?.mimeType ?: "audio/webm"
                val bitrate = (stream.averageBitrate.takeIf { it > 0 } ?: stream.bitrate.takeIf { it > 0 } ?: 128) * 1000
                val clen = stream.itagItem?.contentLength ?: 0L
                ExtractedAudioStream(
                    url = url,
                    itag = itag,
                    mimeType = mime,
                    bitrate = bitrate,
                    contentLength = clen,
                    title = title,
                    lengthSeconds = lengthSec,
                )
            }
        } catch (e: LinkageError) {
            throw IOException("NewPipe extractor linkage error: ${e.message}", e)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun newPipePlayer(videoId: String): List<Pair<Int, String>> =
        extractAudioStreams(videoId).map { it.itag to it.url }
}
