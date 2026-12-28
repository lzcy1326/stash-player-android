package gomeng.dev.stashplayer.core.network

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

/**
 * Shared connection pool for Stash GraphQL, media metadata, and thumbnail requests.
 *
 * Routes and screens create short-lived API clients frequently. Reusing one
 * client keeps DNS and TLS connections warm across those screen transitions.
 */
object StashHttpClient {
    val dns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            preferStashLocalIpv4ThenIpv6(Dns.SYSTEM.lookup(hostname))
    }

    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}

internal fun preferStashLocalIpv4ThenIpv6(addresses: List<InetAddress>): List<InetAddress> =
    addresses.sortedBy(::stashAddressPriority)

private fun stashAddressPriority(address: InetAddress): Int = when (address) {
    is Inet4Address -> if (address.isLocalPrivateIpv4()) 0 else 3
    is Inet6Address -> if (address.isLocalPrivateIpv6()) 1 else 2
    else -> 4
}

private fun Inet4Address.isLocalPrivateIpv4(): Boolean {
    if (isSiteLocalAddress || isLoopbackAddress || isLinkLocalAddress) return true
    val bytes = address
    // 100.64.0.0/10 (RFC 6598 CGNAT / Tailscale / WireGuard overlay LANs)
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF
    return b0 == 100 && (b1 in 64..127)
}

private fun Inet6Address.isLocalPrivateIpv6(): Boolean {
    if (isSiteLocalAddress || isLoopbackAddress || isLinkLocalAddress) return true
    // Unique Local Addresses: fc00::/7
    val b0 = address[0].toInt() and 0xFF
    return (b0 and 0xFE) == 0xFC
}

// Network interceptors run for each redirect hop. A media playlist can also start
// new calls to other hosts, so playback supplies a fixed trusted origin.
internal fun OkHttpClient.withStashOriginGuard(
    origin: HttpUrl? = null,
    headers: Map<String, String> = emptyMap(),
): OkHttpClient = newBuilder()
    .followSslRedirects(false)
    .addNetworkInterceptor { chain ->
        val trusted = origin ?: chain.call().request().url
        chain.proceed(chain.request().forStashOrigin(trusted, headers))
    }
    .build()

internal fun Request.forStashOrigin(origin: HttpUrl, headers: Map<String, String>): Request {
    val sameOrigin = url.scheme == origin.scheme && url.host == origin.host && url.port == origin.port
    return newBuilder().apply {
        if (sameOrigin) {
            headers.forEach { (name, value) -> header(name, value) }
        } else {
            removeHeader("Cookie")
            removeHeader("ApiKey")
            removeHeader("Authorization")
            headers.keys.forEach { removeHeader(it) }
        }
    }.build()
}

// OkHttp can retry a 503 with Retry-After: 0 even when connection retries are
// disabled. Stash mutations (deletions, scans, counters) must be transmitted once.
internal class SingleSendBody(private val delegate: RequestBody) : RequestBody() {
    override fun isOneShot(): Boolean = true
    override fun contentType() = delegate.contentType()
    override fun contentLength() = delegate.contentLength()
    override fun writeTo(sink: BufferedSink) = delegate.writeTo(sink)
}

internal fun isStashGraphQlMutation(query: String): Boolean {
    val trimmed = query.trimStart()
    if (!trimmed.startsWith("mutation")) return false
    val next = trimmed.getOrNull("mutation".length) ?: return false
    return next.isWhitespace() || next == '{' || next == '('
}
