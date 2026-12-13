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
                AppUpdateDownloadSource(
                    id = "mirror_1",
                    kind = AppUpdateDownloadSourceKind.Mirror,
                    downloadUrl = "https://gh-proxy.org/$apkUrl",
                    order = 1,
                ),
                AppUpdateDownloadSource(
                    id = "mirror_2",
                    kind = AppUpdateDownloadSourceKind.Mirror,
                    downloadUrl = "https://cdn.gh-proxy.org/$apkUrl",
                    order = 2,
                ),
                AppUpdateDownloadSource(
                    id = "github_direct",
                    kind = AppUpdateDownloadSourceKind.GitHubDirect,
                    downloadUrl = apkUrl,
                ),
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
        val channelRequests = requestedUrls.filter { it.endsWith("/channels.json") }
        assertEquals("1.15.0-lzcy1.7.1", release.versionName)
        assertEquals(3, channelRequests.size)
        assertTrue(channelRequests[0].startsWith("https://gh-proxy.org/"))
        assertTrue(channelRequests[1].startsWith("https://cdn.gh-proxy.org/"))
        assertTrue(channelRequests[2].startsWith("https://cdn.jsdelivr.net/"))
    }

    @Test
    fun parseMirrorsConfigValidatesFiltersDeduplicatesAndHandlesDisabled() {
        val validJson = """
            {
              "version": 1,
              "mirrors": [
                {"id": "node_1", "name": "电信节点", "prefix": "https://m1.example.test", "enabled": true},
                {"id": "disabled_node", "name": "关闭节点", "prefix": "https://disabled.example.test/", "enabled": false},
                {"id": "bad_http", "name": "不安全", "prefix": "http://insecure.example.test/", "enabled": true},
                {"id": "dup", "name": "重复节点", "prefix": "https://m1.example.test/", "enabled": true},
                {"id": "github_direct", "name": "保留字重命名", "prefix": "https://m2.example.test/", "enabled": true},
                {"id": "node_1", "name": "冲突ID", "prefix": "https://m3.example.test/", "enabled": true}
              ]
            }
        """.trimIndent()
        val parsed = requireNotNull(parseMirrorsConfig(validJson))
        assertEquals(
            listOf(
                AppUpdateMirrorNode(id = "node_1", name = "电信节点", prefix = "https://m1.example.test/"),
                AppUpdateMirrorNode(id = "mirror_5", name = "保留字重命名", prefix = "https://m2.example.test/"),
                AppUpdateMirrorNode(id = "mirror_6", name = "冲突ID", prefix = "https://m3.example.test/"),
            ),
            parsed,
        )

        val emptyMirrors = parseMirrorsConfig("""{"version":1,"mirrors":[]}""")
        assertEquals(emptyList<AppUpdateMirrorNode>(), emptyMirrors)

        val allDisabled = parseMirrorsConfig(
            """{"version":1,"mirrors":[{"id":"a","prefix":"https://m1.example.test/","enabled":false}]}""",
        )
        assertEquals(emptyList<AppUpdateMirrorNode>(), allDisabled)

        assertEquals(null, parseMirrorsConfig("""{"version":1}"""))
        assertEquals(null, parseMirrorsConfig("""{invalid json"""))
    }

    @Test
    fun fetchLatestReleaseLoadsRemoteMirrorsAndFallsBackWhenUnavailable() = runBlocking {
        val apkUrl = "https://github.com/lzcy1326/stash-player-android/releases/download/tv-v1.15.0-lzcy1.7.1/StashPlayer-TV-1.15.0-lzcy1.7.1.apk"
        val mirrorsJson = """
            {
              "version": 1,
              "mirrors": [
                {"id": "custom_fast", "name": "自定义节点", "prefix": "https://fast-mirror.example.test/", "enabled": true}
              ]
            }
        """.trimIndent()
        val channelsJson = """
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
        var failMirrors = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val requestUrl = chain.request().url.toString()
            requestedUrls.add(requestUrl)
            when {
                requestUrl.endsWith("/updates/mirrors.json") && failMirrors ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(502)
                        .message("Bad Gateway")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                requestUrl.endsWith("/updates/mirrors.json") ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(mirrorsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                requestUrl == "https://fast-mirror.example.test/$STASH_ANDROID_LATEST_RELEASE_API_URL" ||
                    (failMirrors && requestUrl.startsWith("https://gh-proxy.org/")) ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(channelsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                else ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
            }
        }.build()

        val dynamicRelease = AppUpdateChecker(client = client, channel = "tv").fetchLatestRelease()
        assertEquals(
            listOf(
                AppUpdateDownloadSource(
                    id = "custom_fast",
                    kind = AppUpdateDownloadSourceKind.Mirror,
                    downloadUrl = "https://fast-mirror.example.test/$apkUrl",
                    label = "自定义节点",
                    order = 1,
                ),
                AppUpdateDownloadSource(
                    id = "github_direct",
                    kind = AppUpdateDownloadSourceKind.GitHubDirect,
                    downloadUrl = apkUrl,
                ),
            ),
            dynamicRelease.apkAsset?.availableSources(),
        )
        assertTrue(requestedUrls.contains("https://fast-mirror.example.test/$STASH_ANDROID_LATEST_RELEASE_API_URL"))

        failMirrors = true
        val fallbackRelease = AppUpdateChecker(client = client, channel = "tv").fetchLatestRelease()
        assertEquals(
            listOf(
                "https://gh-proxy.org/$apkUrl",
                "https://cdn.gh-proxy.org/$apkUrl",
                apkUrl,
            ),
            fallbackRelease.apkAsset?.availableSources()?.map { it.downloadUrl },
        )
    }

    @Test
    fun transferFormattingUsesConsistentUppercaseUnits() {
        assertEquals("512 B", formatTransferSize(512))
        assertEquals("512 B/s", formatTransferSpeed(512))
        assertEquals("12.5 KB", formatTransferSize(12_800))
        assertEquals("12.5 KB/s", formatTransferSpeed(12_800))
        assertEquals("113 KB", formatTransferSize(113 * 1024L))
        assertEquals("113 KB/s", formatTransferSpeed(113 * 1024L))
        assertEquals("1.3 MB", formatTransferSize((1.3 * 1024 * 1024).toLong()))
        assertEquals("1.3 MB/s", formatTransferSpeed((1.3 * 1024 * 1024).toLong()))
        assertEquals("1.25 GB", formatTransferSize((1.25 * 1024 * 1024 * 1024).toLong()))
        assertEquals("1.25 GB/s", formatTransferSpeed((1.25 * 1024 * 1024 * 1024).toLong()))
    }
}
