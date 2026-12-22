package gomeng.dev.stashplayer.core.network

import java.net.InetAddress
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StashHttpClientTest {
    @Test
    fun prefersPrivateIpv4ThenPrivateIpv6ThenPublicIpv6ThenPublicIpv4() {
        val publicIpv4 = InetAddress.getByName("1.1.1.1")
        val publicIpv6 = InetAddress.getByName("240e:3b7:1234::1")
        val privateIpv6 = InetAddress.getByName("fd00::10")
        val lanIpv4 = InetAddress.getByName("192.168.1.100")
        val tailscaleIpv4 = InetAddress.getByName("100.64.0.8")

        assertEquals(
            listOf(lanIpv4, tailscaleIpv4, privateIpv6, publicIpv6, publicIpv4),
            preferStashLocalIpv4ThenIpv6(listOf(publicIpv4, publicIpv6, privateIpv6, lanIpv4, tailscaleIpv4)),
        )
    }

    @Test
    fun prefersPublicIpv6OverPublicIpv4WhenOutsideLan() {
        val publicIpv4 = InetAddress.getByName("8.8.8.8")
        val publicIpv6 = InetAddress.getByName("2001:4860:4860::8888")

        assertEquals(
            listOf(publicIpv6, publicIpv4),
            preferStashLocalIpv4ThenIpv6(listOf(publicIpv4, publicIpv6)),
        )
    }

    @Test
    fun keepsOriginalOrderWithinSamePriorityBucket() {
        val lanA = InetAddress.getByName("192.168.1.10")
        val lanB = InetAddress.getByName("10.0.0.2")

        assertEquals(
            listOf(lanA, lanB),
            preferStashLocalIpv4ThenIpv6(listOf(lanA, lanB)),
        )
    }

    @Test
    fun originGuardAttachesCredentialsOnlyForSameOrigin() {
        val origin = "https://stash.example.test:8443/graphql".toHttpUrl()
        val headers = mapOf("ApiKey" to "secret-key", "Cookie" to "session=abc")

        val sameOriginRequest = Request.Builder()
            .url("https://stash.example.test:8443/scene/1/stream")
            .build()
            .forStashOrigin(origin, headers)
        assertEquals("secret-key", sameOriginRequest.header("ApiKey"))
        assertEquals("session=abc", sameOriginRequest.header("Cookie"))

        val crossOriginRequest = Request.Builder()
            .url("https://cdn.other.test/segment.ts")
            .header("Authorization", "Bearer leaked")
            .header("ApiKey", "leaked")
            .header("Cookie", "leaked=1")
            .build()
            .forStashOrigin(origin, headers)
        assertNull(crossOriginRequest.header("Authorization"))
        assertNull(crossOriginRequest.header("ApiKey"))
        assertNull(crossOriginRequest.header("Cookie"))
    }
}
