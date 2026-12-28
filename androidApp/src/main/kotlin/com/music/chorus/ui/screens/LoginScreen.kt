package pushkar.chorus.music.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.music.innertube.utils.parseCookieString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AccountChannelHandleKey
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.AccountNameKey
import pushkar.chorus.music.constants.DataSyncIdKey
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.VisitorDataKey
import pushkar.chorus.music.constants.YtmLinkedToChorusKey
import pushkar.chorus.music.ui.screens.auth.AuthUiState
import pushkar.chorus.music.ui.screens.auth.AuthWebViewShell
import pushkar.chorus.music.utils.YTPlayerUtils
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.utils.reportException
import timber.log.Timber

private const val YTM_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

private fun isAllowedYtmAuthHost(uri: Uri?): Boolean {
    if (uri == null || uri.scheme?.lowercase() != "https") return false
    val host = uri.host?.lowercase().orEmpty()
    return host == "accounts.google.com" ||
        host.endsWith(".google.com") ||
        host == "music.youtube.com" ||
        host.endsWith(".youtube.com") ||
        host == "consent.youtube.com"
}

private fun unquoteJsString(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return ""
    return raw.trim().removeSurrounding("\"").replace("\\\"", "\"")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    navController: NavController,
) {
    val coroutineScope = rememberCoroutineScope()
    var visitorData by rememberPreference(VisitorDataKey, "")
    var dataSyncId by rememberPreference(DataSyncIdKey, "")
    var innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    var accountName by rememberPreference(AccountNameKey, "")
    var accountEmail by rememberPreference(AccountEmailKey, "")
    var accountChannelHandle by rememberPreference(AccountChannelHandleKey, "")
    var ytmLinkedToChorus by rememberPreference(YtmLinkedToChorusKey, false)

    var uiState by remember { mutableStateOf<AuthUiState>(AuthUiState.Loading(0)) }
    var hasCompletedLogin by remember { mutableStateOf(false) }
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

    val closeScreen: () -> Unit = {
        navController.navigateUp()
    }

    BackHandler {
        val current = webViewRef
        if (current != null && current.canGoBack() && !hasCompletedLogin) {
            current.goBack()
        } else {
            closeScreen()
        }
    }

    AuthWebViewShell(
        title = stringResource(R.string.login),
        subtitle = "YouTube Music",
        serviceIcon = painterResource(R.drawable.login),
        uiState = uiState,
        onClose = closeScreen,
        onReload = {
            hasCompletedLogin = false
            uiState = AuthUiState.Loading(0)
            webViewRef?.reload()
        },
        onRetry = {
            hasCompletedLogin = false
            uiState = AuthUiState.Loading(0)
            webViewRef?.loadUrl(YTM_LOGIN_URL)
        },
        modifier = Modifier.safeDrawingPadding(),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { webViewContext ->
                WebView(webViewContext).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            if (hasCompletedLogin || uiState is AuthUiState.Validating || uiState is AuthUiState.Success) {
                                return
                            }
                            uiState = if (newProgress < 100) {
                                AuthUiState.Loading(newProgress)
                            } else {
                                AuthUiState.Idle
                            }
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val allowed = isAllowedYtmAuthHost(request.url)
                            return !allowed
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            if (request.isForMainFrame && !hasCompletedLogin) {
                                uiState = AuthUiState.Error(
                                    message = error.description?.toString()?.takeIf { it.isNotBlank() }
                                        ?: "Check your internet connection and try again.",
                                )
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            val parsed = url?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            if (parsed?.host?.lowercase() != "music.youtube.com" || hasCompletedLogin) {
                                return
                            }

                            val cookie = CookieManager.getInstance().getCookie(url).orEmpty()
                            val cookieMap = parseCookieString(cookie)
                            val hasSessionCookie =
                                "SAPISID" in cookieMap ||
                                    "__Secure-3PAPISID" in cookieMap ||
                                    "__Secure-1PAPISID" in cookieMap
                            if (!hasSessionCookie) {
                                return
                            }

                            hasCompletedLogin = true
                            uiState = AuthUiState.Validating

                            // Read YouTube config strictly via evaluateJavascript (no exposed JS bridge).
                            view.evaluateJavascript(
                                "(function(){return window.yt && window.yt.config_ ? window.yt.config_.VISITOR_DATA || '' : '';})()"
                            ) { rawVisitor ->
                                val cleanVisitor = unquoteJsString(rawVisitor)
                                view.evaluateJavascript(
                                    "(function(){return window.yt && window.yt.config_ ? window.yt.config_.DATASYNC_ID || '' : '';})()"
                                ) { rawDataSync ->
                                    val cleanDataSync = unquoteJsString(rawDataSync).substringBefore("||")
                                    coroutineScope.launch {
                                        innerTubeCookie = cookie
                                        if (cleanVisitor.isNotBlank()) visitorData = cleanVisitor
                                        if (cleanDataSync.isNotBlank()) dataSyncId = cleanDataSync

                                        YouTube.cookie = cookie
                                        YouTube.dataSyncId = dataSyncId.takeIf { it.isNotBlank() }
                                        YouTube.visitorData = visitorData.takeIf { it.isNotBlank() }
                                        YouTube.useLoginForBrowse = true

                                        Timber.d("Login: validating YouTube Music session")
                                        YouTube.accountInfo()
                                            .onSuccess { info ->
                                                accountName = info.name
                                                accountEmail = info.email.orEmpty()
                                                accountChannelHandle = info.channelHandle.orEmpty()
                                                ytmLinkedToChorus = true
                                                YouTube.useLoginForBrowse = true
                                                YTPlayerUtils.onSessionChanged()
                                                YTPlayerUtils.prewarmAuthSession()
                                                uiState = AuthUiState.Success(info.name)
                                                delay(750)
                                                navController.navigateUp()
                                            }
                                            .onFailure { err ->
                                                Timber.e(err, "Login: account validation failed")
                                                hasCompletedLogin = false
                                                uiState = AuthUiState.Error(
                                                    message = "We couldn't verify your YouTube Music account. Please try again.",
                                                )
                                                reportException(err)
                                            }
                                    }
                                }
                            }
                        }
                    }
                    webViewRef = this
                    loadUrl(YTM_LOGIN_URL)
                }
            },
            update = { view -> webViewRef = view },
        )
    }
}
