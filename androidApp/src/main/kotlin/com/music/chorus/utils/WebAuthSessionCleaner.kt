package pushkar.chorus.music.utils

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

fun clearPlaybackWebAuthSession(context: Context) {
    clearWebAuthStorage(context)
    val cookieManager = CookieManager.getInstance()
    cookieManager.removeSessionCookies(null)
    cookieManager.removeAllCookies(null)
    cookieManager.flush()
}

suspend fun clearWebAuthSession(context: Context) {
    withContext(Dispatchers.Main.immediate) {
        clearWebAuthStorage(context)
        val cookieManager = CookieManager.getInstance()
        suspendCancellableCoroutine<Unit> { continuation ->
            cookieManager.removeSessionCookies {
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
            }
        }
    }
}

fun resetAuthWebViewSession(
    context: Context,
    webView: WebView,
    clearCookies: Boolean = true,
    onReady: () -> Unit,
) {
    webView.stopLoading()
    webView.clearHistory()
    webView.clearFormData()
    webView.clearCache(true)
    clearWebAuthStorage(context)

    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(webView, true)
    if (!clearCookies) {
        onReady()
        return
    }

    cookieManager.removeSessionCookies {
        cookieManager.removeAllCookies {
            cookieManager.flush()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
            onReady()
        }
    }
}

/**
 * Clears cookies only for the specified domains so logging in to one service
 * (e.g. Spotify) never wipes WebView sessions for YouTube Music or Discord.
 */
fun clearCookiesForDomains(
    domains: List<String>,
    onComplete: () -> Unit = {},
) {
    val cookieManager = CookieManager.getInstance()
    domains.forEach { rawDomain ->
        val domain = rawDomain.trim().trimStart('.')
        if (domain.isBlank()) return@forEach
        val url = "https://$domain"
        val existing = cookieManager.getCookie(url).orEmpty()
        existing.split(";").forEach { entry ->
            val name = entry.substringBefore("=").trim()
            if (name.isNotEmpty()) {
                cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/")
                cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.$domain")
            }
        }
    }
    cookieManager.flush()
    onComplete()
}

private fun clearWebAuthStorage(context: Context) {
    val appContext = context.applicationContext
    WebStorage.getInstance().deleteAllData()
    WebViewDatabase.getInstance(appContext).clearHttpAuthUsernamePassword()
}
