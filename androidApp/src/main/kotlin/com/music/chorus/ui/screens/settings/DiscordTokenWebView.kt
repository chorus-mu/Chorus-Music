package pushkar.chorus.music.ui.screens.settings

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DiscordTokenWebView(
    onTokenExtracted: (String) -> Unit,
    onProgressChanged: (Int) -> Unit = {},
    onError: (String) -> Unit = {},
    onWebViewReady: (WebView) -> Unit = {},
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.userAgentString =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                addJavascriptInterface(
                    object : Any() {
                        @JavascriptInterface
                        fun onToken(token: String?) {
                            post {
                                val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()
                                if (host != "discord.com" && host?.endsWith(".discord.com") != true) return@post
                                if (!token.isNullOrBlank() && token != "null") {
                                    val cleanToken = token.replace("\"", "")
                                    if (cleanToken.isNotBlank()) {
                                        onTokenExtracted(cleanToken)
                                    }
                                }
                            }
                        }
                    },
                    "DiscordInterface",
                )

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val target = request.url
                        val host = target.host?.lowercase().orEmpty()
                        val allowed = target.scheme == "https" &&
                            (host == "discord.com" || host.endsWith(".discord.com"))
                        return !allowed
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (request.isForMainFrame) {
                            onError(
                                error.description?.toString()?.takeIf { it.isNotBlank() }
                                    ?: "Could not load Discord login page.",
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()
                        if (host != "discord.com") return
                        if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                            view.evaluateJavascript(
                                """
                                (function() {
                                    try {
                                        var iframe = document.createElement('iframe');
                                        document.head.append(iframe);
                                        var pd = Object.getOwnPropertyDescriptor(iframe.contentWindow, 'localStorage');
                                        iframe.remove();
                                        Object.defineProperty(window, 'localStorage', pd);
                                        var t = window.localStorage.getItem('token');
                                        if (t) {
                                            DiscordInterface.onToken(t);
                                        }
                                    } catch(e) {
                                        DiscordInterface.onToken(null);
                                    }
                                })();
                                """.trimIndent(),
                                null,
                            )
                        }
                    }
                }
                webViewRef = this
                onWebViewReady(this)
                loadUrl("https://discord.com/login")
            }
        },
        update = { view -> webViewRef = view },
    )
}
