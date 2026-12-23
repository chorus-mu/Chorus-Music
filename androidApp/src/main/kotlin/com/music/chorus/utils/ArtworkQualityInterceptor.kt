package pushkar.chorus.music.utils

import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Dimension
import pushkar.chorus.music.playback.OfflineBundleManager
import java.util.concurrent.ConcurrentHashMap

/**
 * Size-aware artwork resolver with offline-pinned bundle fast path and 404 negative caching
 * (inspired by BitChord's `YouTubeThumbnailFallback` + `artworkAt`).
 *
 * - Pinned offline artwork (`filesDir/offline_art/<songId>.jpg`) short-circuits immediately
 *   with zero network calls for instant airplane-mode rendering.
 * - List rows and grid cards (`<= 600px`) keep compact thumbnail sizes (`<= 544px`
 *   / `hqdefault.jpg`) instead of forcing 1920x1920 / `maxresdefault.jpg` downloads.
 * - Large hero/player surfaces (`> 600px` or unconstrained) upgrade to high-res.
 * - Any URL that returns HTTP 404 is remembered in [missing404Urls] for the
 *   process lifetime so scrolling or recomposing never repeats dead 404 requests.
 */
class ArtworkQualityInterceptor : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data as? String ?: return chain.proceed()
        if (data.isBlank()) return chain.proceed()

        OfflineBundleManager.resolveOfflineArtworkByUrl(data)?.let { offlineFile ->
            return chain.withRequest(request.newBuilder().data(offlineFile).build()).proceed()
        }

        val isRemoteHttp = data.startsWith("http://", ignoreCase = true) ||
            data.startsWith("https://", ignoreCase = true)
        if (!isRemoteHttp) return chain.proceed()

        val targetW = (chain.size.width as? Dimension.Pixels)?.px ?: 0
        val targetH = (chain.size.height as? Dimension.Pixels)?.px ?: 0
        val maxTargetPx = maxOf(targetW, targetH)
        val isCardOrRow = maxTargetPx in 1..CARD_OR_ROW_MAX_PX

        val desiredUrl = if (isCardOrRow) {
            capForCard(data)
        } else {
            upgradeArtworkQuality(data)
        }

        val initialUrl = if (desiredUrl in missing404Urls) {
            singleFallback(desiredUrl, data) ?: desiredUrl
        } else {
            desiredUrl
        }

        val primaryRequest = if (initialUrl != data) {
            request.newBuilder().data(initialUrl).build()
        } else {
            request
        }

        val result = chain.withRequest(primaryRequest).proceed()
        if (result is SuccessResult) return result

        if (result is ErrorResult) {
            val code = (result.throwable as? HttpException)?.response?.code
            if (code == 404) {
                missing404Urls.add(initialUrl)
            }
            val fallbackUrl = singleFallback(initialUrl, data)
            if (fallbackUrl != null && fallbackUrl != initialUrl) {
                return chain.withRequest(request.newBuilder().data(fallbackUrl).build()).proceed()
            }
        }
        return result
    }

    companion object {
        private const val CARD_OR_ROW_MAX_PX = 600
        private const val CARD_SIZE_PX = 544
        private val missing404Urls: MutableSet<String> = ConcurrentHashMap.newKeySet()

        private fun capForCard(url: String): String {
            if (url.contains("i.ytimg.com") || url.contains("img.youtube.com")) {
                if (url.contains("maxresdefault.jpg") || url.contains("sddefault.jpg")) {
                    return url.replace(Regex("(maxresdefault|sddefault)\\.jpg"), "hqdefault.jpg")
                }
                return url
            }
            if (url.contains("googleusercontent.com") || url.contains("yt3.ggpht.com")) {
                return if (Regex("([=\\-])[whs]\\d+").containsMatchIn(url)) {
                    url
                } else {
                    url
                }
            }
            return url
        }

        private fun singleFallback(failedUrl: String, rawUrl: String): String? {
            if (failedUrl.contains("i.ytimg.com") || failedUrl.contains("img.youtube.com")) {
                val hq = failedUrl.replace(
                    Regex("(maxresdefault|sddefault)\\.jpg"),
                    "hqdefault.jpg",
                )
                if (hq != failedUrl) return hq
            }
            if (rawUrl != failedUrl) return rawUrl
            if (failedUrl.contains("googleusercontent.com") || failedUrl.contains("yt3.ggpht.com")) {
                val capped = replaceGoogleArtSize(failedUrl, CARD_SIZE_PX)
                if (capped != failedUrl) return capped
            }
            return null
        }

        fun buildFallbackCandidates(rawUrl: String, upgradedUrl: String = upgradeArtworkQuality(rawUrl)): List<String> {
            val candidates = LinkedHashSet<String>(4)
            candidates += upgradedUrl
            candidates += rawUrl
            if (rawUrl.contains("i.ytimg.com") || rawUrl.contains("img.youtube.com")) {
                candidates += upgradedUrl.replace(Regex("(maxresdefault|sddefault)\\.jpg"), "hqdefault.jpg")
            }
            return candidates.filter { it.isNotBlank() }
        }

        private fun replaceGoogleArtSize(url: String, size: Int): String {
            return if (Regex("([=\\-])[whs]\\d+").containsMatchIn(url)) {
                url
                    .replace(Regex("([=\\-])w\\d+"), "$1w$size")
                    .replace(Regex("([=\\-])h\\d+"), "$1h$size")
                    .replace(Regex("([=\\-])s\\d+"), "$1s$size")
            } else {
                url
            }
        }

        fun upgradeArtworkQuality(url: String): String {
            if (url.isBlank()) return url

            if (url.contains("googleusercontent.com") || url.contains("yt3.ggpht.com")) {
                var updated = url
                if (Regex("([=\\-])[whs]\\d+").containsMatchIn(updated)) {
                    updated = updated
                        .replace(Regex("([=\\-])w\\d+"), "$1w1200")
                        .replace(Regex("([=\\-])h\\d+"), "$1h1200")
                        .replace(Regex("([=\\-])s\\d+"), "$1s1200")
                } else if (updated.contains("=w") || updated.contains("=s")) {
                    updated = updated.replace(Regex("=w\\d+-h\\d+.*$"), "=w1200-h1200-l90-rj")
                }
                return updated
            }

            if (url.contains("i.ytimg.com") || url.contains("img.youtube.com")) {
                return url.replace(
                    Regex("(default|mqdefault|hqdefault|sddefault|maxresdefault)\\.jpg"),
                    "maxresdefault.jpg",
                )
            }

            if (url.contains("mzstatic.com")) {
                return url
                    .replace(Regex("/\\d+x\\d+bb"), "/1200x1200bb")
                    .replace(Regex("/\\d+x\\d+w"), "/1200x1200w")
                    .replace(Regex("/\\d+x\\d+bf"), "/1200x1200bf")
            }

            return url
        }
    }
}
