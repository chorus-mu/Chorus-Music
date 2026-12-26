package com.music.innertube

import com.music.innertube.models.IpVersion
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.util.concurrent.TimeUnit

object SharedHttpClient {

    @Volatile
    private var ipv4PinnedUntilMs: Long = 0L

    @Volatile
    private var lastIpv4TrialCooldownUntilMs: Long = 0L

    fun tryBeginIpv4Trial(): Boolean {
        if (YouTube.ipVersion == IpVersion.IPV4) return false
        val now = System.currentTimeMillis()
        if (now < ipv4PinnedUntilMs) return false
        if (now < lastIpv4TrialCooldownUntilMs) return false
        ipv4PinnedUntilMs = now + IPV4_TRIAL_DURATION_MS
        lastIpv4TrialCooldownUntilMs = now + IPV4_TRIAL_COOLDOWN_MS
        evictConnections()
        return true
    }

    fun evictConnections() {
        val _ = runCatching { client.connectionPool.evictAll() }
    }

    private const val IPV4_TRIAL_DURATION_MS = 30L * 60L * 1000L
    private const val IPV4_TRIAL_COOLDOWN_MS = 10L * 60L * 1000L

    private val sharedDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            val forceIpv4 = System.currentTimeMillis() < ipv4PinnedUntilMs
            return when {
                forceIpv4 || YouTube.ipVersion == IpVersion.IPV4 ->
                    addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                YouTube.ipVersion == IpVersion.IPV6 ->
                    addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                else -> addresses
            }
        }
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(sharedDns)
            .proxySelector(object : ProxySelector() {
                override fun select(uri: URIProxyUri?): List<Proxy> =
                    listOfNotNull(YouTube.proxy ?: Proxy.NO_PROXY)

                override fun connectFailed(uri: URIProxyUri?, sa: SocketAddress?, ioe: IOException?) {}
            })
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { auth ->
                    response.request.newBuilder()
                        .header("Proxy-Authorization", auth)
                        .build()
                } ?: response.request
            }
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 })
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

private typealias URIProxyUri = java.net.URI
