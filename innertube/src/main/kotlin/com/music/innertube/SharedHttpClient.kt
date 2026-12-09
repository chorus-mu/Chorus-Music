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

    private val sharedDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            return when (YouTube.ipVersion) {
                IpVersion.IPV4 -> addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                IpVersion.IPV6 -> addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                IpVersion.AUTO -> addresses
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
