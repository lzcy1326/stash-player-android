package gomeng.dev.stashplayer.core.network

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionComparisonTest {
    @Test
    fun lzcyForkFixVersionIncreasesWithinSameUpstreamVersion() {
        assertTrue(isAppUpdateAvailable("1.13.2-lzcy1.0.0", "1.13.2-lzcy1.0.1"))
        assertFalse(isAppUpdateAvailable("1.13.2-lzcy1.0.1", "1.13.2-lzcy1.0.0"))
    }

    @Test
    fun lzcyForkFeatureVersionOutranksFixVersion() {
        assertTrue(isAppUpdateAvailable("1.13.2-lzcy1.0.9", "1.13.2-lzcy1.1.0"))
    }

    @Test
    fun debugSuffixDoesNotHideForkRevisionUpdate() {
        assertTrue(isAppUpdateAvailable("1.13.2-lzcy1.0.0-debug", "1.13.2-lzcy1.0.1"))
    }

    @Test
    fun newUpstreamVersionIsNewerThanOlderForkRevision() {
        assertTrue(isAppUpdateAvailable("1.13.2-lzcy9.9.9", "1.13.3-lzcy1.0.0"))
    }

    @Test
    fun initialForkRevisionIsNewerThanUnmodifiedUpstreamVersion() {
        assertTrue(isAppUpdateAvailable("1.13.2", "1.13.2-lzcy1.0.0"))
    }

    @Test
    fun releaseParserPreservesLzcyVersionSuffix() {
        val release = parseGitHubLatestRelease(
            """{"tag_name":"v1.13.2-lzcy1.0.0","html_url":"https://example.test/release"}""",
        )

        assertEquals("1.13.2-lzcy1.0.0", release?.versionName)
    }

    @Test
    fun alternateDownloadUsesTheExactPhoneAssetFromTheOriginalRelease() = runBlocking {
        val name = "StashPlayer-Mobile-1.14.3-lzcy1.6.3.apk"
        val tag = "phone-v1.14.3-lzcy1.6.3"
        val url = "$STASH_ANDROID_RELEASES_URL/download/$tag/$name"
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            assertEquals("/repos/lzcy1326/stash-player-android/releases/tags/$tag", chain.request().url.encodedPath)
            assertEquals("application/vnd.github+json", chain.request().header("Accept"))
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """{"assets":[
                        {"id":1,"name":"$name","browser_download_url":"$url.other"},
                        {"id":2,"name":"$name","browser_download_url":"$url"}
                    ]}""".toResponseBody("application/json".toMediaType()),
                )
                .build()
        }.build()
        val checker = AppUpdateChecker(client)

        assertEquals("${GITHUB_RELEASE_ASSET_API_PREFIX}2", checker.fetchAlternateDownloadUrl(AppUpdateApkAsset(name, url)))
        assertEquals(null, checker.fetchAlternateDownloadUrl(AppUpdateApkAsset("other.apk", url)))
    }

    @Test
    fun channelManifestSelectsOnlyMatchingApk() {
        val manifest = """
            {
              "phone": {
                "versionName": "1.13.3-lzcy1.6.0",
                "versionCode": 60010600,
                "apkUrl": "https://github.com/lzcy1326/stash-player-android/releases/download/phone-v1.13.3-lzcy1.6.0/StashPlayer-Mobile-1.13.3-lzcy1.6.0.apk",
                "releaseUrl": "https://github.com/lzcy1326/stash-player-android/releases/tag/phone-v1.13.3-lzcy1.6.0"
              },
              "tv": {
                "versionName": "1.13.3-lzcy1.7.0",
                "versionCode": 60010700,
                "apkUrl": "https://github.com/lzcy1326/stash-player-android/releases/download/tv-v1.13.3-lzcy1.7.0/StashPlayer-TV-1.13.3-lzcy1.7.0.apk",
                "releaseUrl": "https://github.com/lzcy1326/stash-player-android/releases/tag/tv-v1.13.3-lzcy1.7.0"
              }
            }
        """.trimIndent()
        assertEquals("1.13.3-lzcy1.6.0", parseChannelUpdate(manifest, "phone")?.versionName)
        assertEquals("1.13.3-lzcy1.7.0", parseChannelUpdate(manifest, "tv")?.versionName)
        assertEquals(null, parseChannelUpdate(manifest.replace("StashPlayer-Mobile-", "StashPlayer-TV-"), "phone"))
        assertEquals(null, parseChannelUpdate(manifest.replace("StashPlayer-TV-", "StashPlayer-Mobile-"), "tv"))
        assertEquals(null, parseChannelUpdate("{}", "phone"))
    }

    @Test
    fun tvMvpSuffixDoesNotHideForkUpdate() {
        assertTrue(isAppUpdateAvailable("1.14.1-lzcy1.6.0-tv-mvp", "1.15.0-lzcy1.6.0"))
        assertFalse(isAppUpdateAvailable("1.15.0-lzcy1.6.0-tv-mvp", "1.15.0-lzcy1.6.0"))
    }

    @Test
    fun channelManifestParsesMirrorsSha256AndFiltersUntrustedUrls() {
        val validSha = "a".repeat(64)
        val apkUrl = "https://github.com/lzcy1326/stash-player-android/releases/download/tv-v1.15.0-lzcy1.7.1/StashPlayer-TV-1.15.0-lzcy1.7.1.apk"
        val manifest = """
            {
              "tv": {
                "versionName": "1.15.0-lzcy1.7.1",
                "versionCode": 65010701,
                "apkUrl": "$apkUrl",
                "releaseUrl": "https://github.com/lzcy1326/stash-player-android/releases/tag/tv-v1.15.0-lzcy1.7.1",
                "sha256": "${validSha.uppercase()}",
                "mirrorUrls": [
                  "https://evil.example/other.apk",
                  "https://gh-proxy.org/$apkUrl",
                  "https://cdn.gh-proxy.org/$apkUrl"
                ]
              }
            }
        """.trimIndent()
        val release = parseChannelUpdate(manifest, "tv")
        val asset = requireNotNull(release?.apkAsset)
        assertEquals(validSha, asset.sha256)
        assertEquals(
            listOf(
                AppUpdateDownloadSource("mirror_1", AppUpdateDownloadSourceKind.MirrorPrimary, "https://gh-proxy.org/$apkUrl"),
                AppUpdateDownloadSource("mirror_2", AppUpdateDownloadSourceKind.MirrorSecondary, "https://cdn.gh-proxy.org/$apkUrl"),
                AppUpdateDownloadSource("github_direct", AppUpdateDownloadSourceKind.GitHubDirect, apkUrl),
            ),
            asset.availableSources(),
        )
        assertEquals("mirror_2", asset.nextSourceAfter("mirror_1")?.id)
        assertEquals("github_direct", asset.nextSourceAfter("mirror_2")?.id)
        assertEquals(null, asset.nextSourceAfter("github_direct"))

        val invalidShaManifest = manifest.replace(validSha.uppercase(), "not-a-sha256")
        assertEquals(null, parseChannelUpdate(invalidShaManifest, "tv"))
    }

    @Test
    fun channelManifestSynthesizesDefaultMirrorsWhenOmitted() {
        val apkUrl = "https://github.com/lzcy1326/stash-player-android/releases/download/phone-v1.15.0-lzcy1.7.0/StashPlayer-Mobile-1.15.0-lzcy1.7.0.apk"
        val manifest = """
            {
              "phone": {
                "versionName": "1.15.0-lzcy1.7.0",
                "versionCode": 65010700,
                "apkUrl": "$apkUrl",
                "releaseUrl": "https://github.com/lzcy1326/stash-player-android/releases/tag/phone-v1.15.0-lzcy1.7.0"
              }
            }
        """.trimIndent()
        val asset = requireNotNull(parseChannelUpdate(manifest, "phone")?.apkAsset)
        assertEquals(
            listOf(
                "https://gh-proxy.org/$apkUrl",
                "https://cdn.gh-proxy.org/$apkUrl",
                apkUrl,
            ),
            asset.availableSources().map { it.downloadUrl },
        )
    }

    @Test
    fun fetchLatestReleaseFallsBackAcrossManifestMirrors() = runBlocking {
        val apkUrl = "https://github.com/lzcy1326/stash-player-android/releases/download/tv-v1.15.0-lzcy1.7.1/StashPlayer-TV-1.15.0-lzcy1.7.1.apk"
        val bodyJson = """
            {
              "tv": {
                "versionName": "1.15.0-lzcy1.7.1",
                "versionCode": 65010701,
                "apkUrl": "$apkUrl",
                "releaseUrl": "https://github.com/lzcy1326/stash-player-android/releases/tag/tv-v1.15.0-lzcy1.7.1"
              }
            }
        """.trimIndent()
        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val requestUrl = chain.request().url.toString()
            requestedUrls.add(requestUrl)
            if (requestUrl.contains("cdn.jsdelivr.net")) {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            } else {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(502)
                    .message("Bad Gateway")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }.build()
        val release = AppUpdateChecker(client = client, channel = "tv").fetchLatestRelease()
        assertEquals("1.15.0-lzcy1.7.1", release.versionName)
        assertEquals(3, requestedUrls.size)
        assertTrue(requestedUrls[0].startsWith("https://gh-proxy.org/"))
        assertTrue(requestedUrls[1].startsWith("https://cdn.gh-proxy.org/"))
        assertTrue(requestedUrls[2].startsWith("https://cdn.jsdelivr.net/"))
    }
}
