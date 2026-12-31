package pushkar.chorus.music
import pushkar.chorus.music.R
import pushkar.chorus.music.BuildConfig

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.crossfade
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.music.innertube.YouTube
import com.music.innertube.models.IpVersion
import com.music.innertube.models.YouTubeLocale
import com.music.kugou.KuGou
import pushkar.chorus.music.constants.*
import pushkar.chorus.music.di.ApplicationScope
import pushkar.chorus.music.lyrics.LyricsUtils
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.extensions.toInetSocketAddress
import pushkar.chorus.music.utils.CrashHandler
import pushkar.chorus.music.utils.SeasonalIconWorker
import pushkar.chorus.music.utils.cipher.CipherDeobfuscator
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.reportException
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import android.content.Intent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import timber.log.Timber
import java.net.Authenticator
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.Locale
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), SingletonImageLoader.Factory {

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in App")
                null
            } else {
                throw e
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            pushkar.chorus.music.ui.utils.FailsafeCacheHandler.trimMemory()
        }
        try {
            val memoryCache = SingletonImageLoader.get(this).memoryCache
            when {
                level > android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level == 15 -> {
                    memoryCache?.clear()
                }
                level == android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                    level == android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                    memoryCache?.trimToSize((memoryCache.maxSize / 4L).coerceAtLeast(0L))
                }
            }
        } catch (_: Throwable) {
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val processName = getProcessName()
            if (processName != packageName || processName.endsWith(":crash")) {
                return
            }
        }

        LyricsUtils.romanizationCacheDir = cacheDir

        CrashHandler.install(this)

        pushkar.chorus.music.ui.utils.RenderQualityController.install(this)

        CipherDeobfuscator.initialize(this)

        SeasonalIconWorker.schedule(this)

        applicationScope.launch(Dispatchers.IO) {
            cachedCoilCacheSize = dataStore.data.map { it[MaxImageCacheSizeKey] ?: 256 }.first()
            getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_COIL_CACHE_SIZE_MB, cachedCoilCacheSize ?: 256)
                .apply()
            cacheDir.listFiles()?.forEach { file ->
                val n = file.name
                if (file.isFile && (n.startsWith("export_source_") || n.startsWith("export_cover_") || n.startsWith("export_result_"))) {
                    file.delete()
                }
            }
        }

        applicationScope.launch {
            initializeSettings()

            launch(Dispatchers.IO) {
                CipherDeobfuscator.prewarm()
            }

            observeSettingsChanges()
        }
    }

    private suspend fun initializeSettings() {
        val settings = dataStore.data.first()
        val locale = Locale.getDefault()
        val languageTag = locale.language

        val currentAudioQuality = settings[AudioQualityKey]?.toEnum(defaultValue = AudioQuality.AUTO) ?: AudioQuality.AUTO
        val currentDownloadQuality = settings[DownloadQualityKey]?.toEnum(defaultValue = DownloadQuality.AUTO) ?: DownloadQuality.AUTO
        YouTube.locale = YouTubeLocale(
            gl = settings[ContentCountryKey]?.takeIf { it != SYSTEM_DEFAULT }
                ?: locale.country.takeIf { it in CountryCodeToName }
                ?: "US",
            hl = settings[ContentLanguageKey]?.takeIf { it != SYSTEM_DEFAULT }
                ?: locale.language.takeIf { it in LanguageCodeToName }
                ?: languageTag.takeIf { it in LanguageCodeToName }
                ?: "en"
        )

        if (languageTag == "zh-TW") {
            KuGou.useTraditionalChinese = true
        }

        if (settings[ProxyEnabledKey] == true) {
            val username = settings[ProxyUsernameKey].orEmpty()
            val password = settings[ProxyPasswordKey].orEmpty()
            val type = settings[ProxyTypeKey].toEnum(defaultValue = Proxy.Type.HTTP)

            if (username.isNotEmpty() || password.isNotEmpty()) {
                if (type == Proxy.Type.HTTP) {
                    YouTube.proxyAuth = Credentials.basic(username, password)
                } else {
                    Authenticator.setDefault(object : Authenticator() {
                        override fun getPasswordAuthentication(): PasswordAuthentication =
                            PasswordAuthentication(username, password.toCharArray())
                    })
                }
            }
            try {
                settings[ProxyUrlKey]?.let {
                    YouTube.proxy = Proxy(type, it.toInetSocketAddress())
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@App, getString(R.string.failed_to_parse_proxy), Toast.LENGTH_SHORT).show()
                }
                reportException(e)
            }
        }

        YouTube.useLoginForBrowse = settings[UseLoginForBrowse] ?: true
        YouTube.ipVersion = settings[IpVersionKey]?.toEnum(defaultValue = IpVersion.IPV4) ?: IpVersion.IPV4

        val rawCookie = settings[InnerTubeCookieKey]
        try {
            YouTube.cookie = rawCookie
        } catch (e: Exception) {
            Timber.e(e, "Could not parse cookie during startup. Clearing existing cookie.")
            forgetAccount(this@App)
        }
        YouTube.dataSyncId = settings[DataSyncIdKey]?.let {
            it.takeIf { !it.contains("||") }
                ?: it.takeIf { it.endsWith("||") }?.substringBefore("||")
                ?: it.substringAfter("||")
        }
        val persistedVisitor = settings[VisitorDataKey]?.takeIf { it.isNotBlank() && it != "null" }
        val prefs = getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
        val fetchedAt = prefs.getLong(KEY_VISITOR_DATA_FETCHED_AT, 0L)
        val visitorStale = YouTube.cookie == null &&
            (fetchedAt <= 0L || System.currentTimeMillis() - fetchedAt > VISITOR_DATA_TTL_MS)
        if (persistedVisitor != null) {
            YouTube.visitorData = persistedVisitor
        }
        sessionReady.complete(Unit)

        if (persistedVisitor == null || visitorStale) {
            applicationScope.launch(Dispatchers.IO) {
                refreshVisitorData(this@App)
            }
        }

        val channel = NotificationChannel(
            "updates",
            getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.update_channel_desc)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun observeSettingsChanges() {
        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[VisitorDataKey] }
                .distinctUntilChanged()
                .collect { visitorData ->
                    val cleaned = visitorData?.takeIf { it.isNotBlank() && it != "null" }
                    if (cleaned != null) {
                        YouTube.visitorData = cleaned
                    } else if (YouTube.visitorData.isNullOrBlank()) {
                        refreshVisitorData(this@App)
                    }
                }
        }

        com.music.chorus.utils.lastfm.LastFM.initialize(
            apiKey = BuildConfig.LASTFM_API_KEY.takeIf { it.isNotEmpty() } ?: "",
            secret = BuildConfig.LASTFM_SECRET.takeIf { it.isNotEmpty() } ?: "",
        )

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[DataSyncIdKey] }
                .distinctUntilChanged()
                .collect { dataSyncId ->
                    YouTube.dataSyncId = dataSyncId?.let {
                        it.takeIf { !it.contains("||") }
                            ?: it.takeIf { it.endsWith("||") }?.substringBefore("||")
                            ?: it.substringAfter("||")
                    }
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            var lastCookie: String? = YouTube.cookie
            dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .collect { cookie ->
                    try {
                        YouTube.cookie = cookie
                        if (cookie != lastCookie) {
                            lastCookie = cookie
                            pushkar.chorus.music.utils.YTPlayerUtils.onSessionChanged()
                            if (cookie.isNullOrBlank()) {
                                refreshVisitorData(this@App)
                            }
                        }
                    } catch (e: Exception) {
                        Timber.e(e, "Could not parse cookie. Clearing existing cookie.")
                        forgetAccount(this@App)
                    }
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { Triple(it[ContentCountryKey], it[ContentLanguageKey], it[AppLanguageKey]) }
                .distinctUntilChanged()
                .collect { (contentCountry, contentLanguage, appLanguage) ->
                    val systemLocale = Locale.getDefault()
                    val effectiveAppLocale = appLanguage
                        ?.takeUnless { it == SYSTEM_DEFAULT }
                        ?.let { Locale.forLanguageTag(it) }
                        ?: systemLocale

                    YouTube.locale = YouTubeLocale(
                        gl = contentCountry?.takeIf { it != SYSTEM_DEFAULT }
                            ?: effectiveAppLocale.country.takeIf { it in CountryCodeToName }
                            ?: systemLocale.country.takeIf { it in CountryCodeToName }
                            ?: "US",
                        hl = contentLanguage?.takeIf { it != SYSTEM_DEFAULT }
                            ?: effectiveAppLocale.toLanguageTag().takeIf { it in LanguageCodeToName }
                            ?: effectiveAppLocale.language.takeIf { it in LanguageCodeToName }
                            ?: "en"
                    )
                }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[IpVersionKey] }
                .distinctUntilChanged()
                .collect { ipVersion ->
                    YouTube.ipVersion = ipVersion?.toEnum(defaultValue = IpVersion.IPV4) ?: IpVersion.IPV4
                }
        }
    }

    @Volatile
    private var cachedCoilCacheSize: Int? = null

    private val coilHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 24 })
            .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val cacheSize = cachedCoilCacheSize
            ?: getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_COIL_CACHE_SIZE_MB, 256)
                .also { cachedCoilCacheSize = it }
        return ImageLoader.Builder(this).apply {
            components {
                add(pushkar.chorus.music.utils.ArtworkQualityInterceptor())
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            crossfade(80)
            allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)

            memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            if (cacheSize == 0) {
                diskCachePolicy(CachePolicy.DISABLED)
            } else {
                diskCache(
                    DiskCache.Builder()
                        .directory(cacheDir.resolve("coil"))
                        .maxSizeBytes(cacheSize * 1024 * 1024L)
                        .build()
                )
            }
        }.build()
    }

    companion object {
        private const val SESSION_PREFS = "chorus_session_hygiene"
        private const val KEY_VISITOR_DATA_FETCHED_AT = "visitor_data_fetched_at_ms"
        private const val KEY_COIL_CACHE_SIZE_MB = "coil_cache_size_mb"
        private const val VISITOR_DATA_TTL_MS = 24L * 60 * 60 * 1000L

        val sessionReady = CompletableDeferred<Unit>()

        @Volatile
        private var lastVisitorRefreshMs = 0L

        suspend fun refreshVisitorData(context: Context): String? {
            val now = System.currentTimeMillis()
            if (now - lastVisitorRefreshMs < 15_000L && !YouTube.visitorData.isNullOrBlank()) {
                return YouTube.visitorData
            }
            lastVisitorRefreshMs = now
            val fresh = runCatching { YouTube.visitorData().getOrNull() }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != "null" }
                ?: return YouTube.visitorData
            YouTube.visitorData = fresh
            val _ = runCatching {
                context.dataStore.edit { settings ->
                    settings[VisitorDataKey] = fresh
                }
                context.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_VISITOR_DATA_FETCHED_AT, System.currentTimeMillis())
                    .apply()
            }
            Timber.d("refreshVisitorData: rotated visitorData (${fresh.take(16)}...)")
            return fresh
        }

        suspend fun forgetAccount(context: Context) {
            Timber.d("forgetAccount: Starting logout process")

            Timber.d("forgetAccount: Clearing DataStore preferences")
            context.dataStore.edit { settings ->
                settings.remove(InnerTubeCookieKey)
                settings.remove(VisitorDataKey)
                settings.remove(DataSyncIdKey)
                settings.remove(AccountNameKey)
                settings.remove(AccountEmailKey)
                settings.remove(AccountChannelHandleKey)
            }
            context.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_VISITOR_DATA_FETCHED_AT)
                .apply()
            Timber.d("forgetAccount: DataStore preferences cleared")

            Timber.d("forgetAccount: Clearing YouTube object auth state")
            YouTube.cookie = null
            YouTube.visitorData = null
            YouTube.dataSyncId = null
            pushkar.chorus.music.utils.YTPlayerUtils.onSessionChanged()
            Timber.d("forgetAccount: YouTube auth state cleared")

            Timber.d("forgetAccount: Clearing WebView CookieManager")
            withContext(Dispatchers.Main) {
                android.webkit.CookieManager.getInstance().apply {
                    removeAllCookies { removed ->
                        Timber.d("forgetAccount: CookieManager.removeAllCookies callback: removed=$removed")
                    }
                    flush()
                }
            }
            Timber.d("forgetAccount: Logout process complete")
        }
    }
}
