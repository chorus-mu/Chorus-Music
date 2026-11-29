package pushkar.chorus.music.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import timber.log.Timber

class ArtworkQualityInterceptor : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        if (data is String && data.isNotBlank()) {
            val isRemoteHttp = data.startsWith("http://", ignoreCase = true) ||
                data.startsWith("https://", ignoreCase = true)
            val upgradedUrl = upgradeArtworkQuality(data)

            if (isRemoteHttp) {
                val context = request.context
                val diskCache = runCatching { SingletonImageLoader.get(context).diskCache }.getOrNull()
                val candidates = buildFallbackCandidates(rawUrl = data, upgradedUrl = upgradedUrl)
                val isOnline = isNetworkConnected(context)

                if (!isOnline) {
                    val cachedHit = candidates.firstOrNull { candidate ->
                        hasDiskCacheEntry(diskCache, candidate)
                    }
                    val targetUrl = cachedHit ?: upgradedUrl
                    val offlineRequest = request.newBuilder()
                        .data(targetUrl)
                        .networkCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.READ_ONLY)
                        .build()
                    return chain.withRequest(offlineRequest).proceed()
                }

                // Online: try upgraded URL (if changed) and fall back to disk cache or smaller CDN variants on error
                val primaryRequest = if (upgradedUrl != data) {
                    Timber.d("ArtworkQualityInterceptor: Upgraded resolution for $data -> $upgradedUrl")
                    request.newBuilder().data(upgradedUrl).build()
                } else {
                    request
                }
                val primaryResult = chain.withRequest(primaryRequest).proceed()
                if (primaryResult is SuccessResult) {
                    return primaryResult
                }

                // First check disk cache across candidate resolutions (instant under slow/flaky network)
                val cachedFallback = candidates.firstOrNull { candidate ->
                    candidate != upgradedUrl && hasDiskCacheEntry(diskCache, candidate)
                }
                if (cachedFallback != null) {
                    val cacheResult = chain.withRequest(
                        request.newBuilder()
                            .data(cachedFallback)
                            .networkCachePolicy(CachePolicy.DISABLED)
                            .diskCachePolicy(CachePolicy.READ_ONLY)
                            .build()
                    ).proceed()
                    if (cacheResult is SuccessResult) {
                        return cacheResult
                    }
                }

                // Finally try lower-res network fallback if primary upgraded URL 404ed (e.g. maxresdefault.jpg)
                for (candidate in candidates) {
                    if (candidate == upgradedUrl || candidate == cachedFallback) continue
                    val fallbackResult = chain.withRequest(
                        request.newBuilder().data(candidate).build()
                    ).proceed()
                    if (fallbackResult is SuccessResult) {
                        return fallbackResult
                    }
                }

                return primaryResult
            }
        }
        return chain.proceed()
    }

    private fun hasDiskCacheEntry(diskCache: coil3.disk.DiskCache?, key: String): Boolean {
        if (diskCache == null) return false
        return try {
            diskCache.openSnapshot(key)?.use { true } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    companion object {
        fun buildFallbackCandidates(rawUrl: String, upgradedUrl: String = upgradeArtworkQuality(rawUrl)): List<String> {
            val candidates = LinkedHashSet<String>(8)
            candidates += upgradedUrl
            candidates += rawUrl

            if (rawUrl.contains("i.ytimg.com") || rawUrl.contains("img.youtube.com")) {
                candidates += upgradedUrl.replace("maxresdefault.jpg", "sddefault.jpg")
                candidates += upgradedUrl.replace("maxresdefault.jpg", "hqdefault.jpg")
                candidates += upgradedUrl.replace("maxresdefault.jpg", "mqdefault.jpg")
            } else if (rawUrl.contains("googleusercontent.com") || rawUrl.contains("yt3.ggpht.com")) {
                candidates += replaceGoogleArtSize(rawUrl, 1200)
                candidates += replaceGoogleArtSize(rawUrl, 544)
                candidates += replaceGoogleArtSize(rawUrl, 226)
                candidates += replaceGoogleArtSize(rawUrl, 120)
            } else if (rawUrl.contains("mzstatic.com")) {
                candidates += upgradedUrl.replace("1920x1920", "1200x1200")
                candidates += upgradedUrl.replace("1920x1920", "600x600")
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
                        .replace(Regex("([=\\-])w\\d+"), "$1w1920")
                        .replace(Regex("([=\\-])h\\d+"), "$1h1920")
                        .replace(Regex("([=\\-])s\\d+"), "$1s1920")
                } else if (updated.contains("=w") || updated.contains("=s")) {
                    updated = updated.replace(Regex("=w\\d+-h\\d+.*$"), "=w1920-h1920-l90-rj")
                }
                return updated
            }

            if (url.contains("i.ytimg.com") || url.contains("img.youtube.com")) {
                return url.replace(
                    Regex("(default|mqdefault|hqdefault|sddefault|maxresdefault)\\.jpg"),
                    "maxresdefault.jpg"
                )
            }

            if (url.contains("mzstatic.com")) {
                return url
                    .replace(Regex("/\\d+x\\d+bb"), "/1920x1920bb")
                    .replace(Regex("/\\d+x\\d+w"), "/1920x1920w")
                    .replace(Regex("/\\d+x\\d+bf"), "/1920x1920bf")
            }

            return url
        }
    }
}
