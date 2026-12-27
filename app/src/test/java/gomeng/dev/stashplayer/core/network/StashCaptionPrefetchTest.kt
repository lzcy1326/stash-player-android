package gomeng.dev.stashplayer.core.network

import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StashCaptionPrefetchTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var testClient: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        testClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
        testClient.dispatcher.executorService.shutdown()
        testClient.connectionPool.evictAll()
    }

    @Test
    fun buildStashCaptionTracksPreservesRawCaseAndZeroLanguageCode() {
        val profile = StashServerProfile(baseUrl = "https://stash.example.test:9999")
        val tracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/42/caption",
            captions = listOf(
                StashSceneCaption(languageCode = "zh", captionType = "srt"),
                StashSceneCaption(languageCode = "00", captionType = "srt"),
                StashSceneCaption(languageCode = " ZH ", captionType = " SRT "),
                StashSceneCaption(languageCode = "zh-CN", captionType = "VTT"),
                StashSceneCaption(languageCode = " ", captionType = "srt"),
                StashSceneCaption(languageCode = "en", captionType = " "),
            ),
        )

        assertEquals(4, tracks.size)
        assertEquals("zh", tracks[0].languageCode)
        assertEquals("srt", tracks[0].captionType)
        assertEquals("https://stash.example.test:9999/scene/42/caption?lang=zh&type=srt", tracks[0].url)

        assertEquals("00", tracks[1].languageCode)
        assertEquals("srt", tracks[1].captionType)
        assertEquals("https://stash.example.test:9999/scene/42/caption?lang=00&type=srt", tracks[1].url)

        assertEquals("ZH", tracks[2].languageCode)
        assertEquals("SRT", tracks[2].captionType)
        assertEquals("https://stash.example.test:9999/scene/42/caption?lang=ZH&type=SRT", tracks[2].url)

        assertEquals("zh-CN", tracks[3].languageCode)
        assertEquals("VTT", tracks[3].captionType)
        assertEquals("https://stash.example.test:9999/scene/42/caption?lang=zh-CN&type=VTT", tracks[3].url)
    }

    @Test
    fun buildStashCaptionTracksReturnsEmptyWhenCaptionBaseUrlBlankAndAppendsWithAmpersandWhenQueryExists() {
        val profile = StashServerProfile(baseUrl = "https://stash.example.test")
        assertTrue(
            buildStashCaptionTracks(
                profile = profile,
                captionBaseUrl = "   ",
                captions = listOf(StashSceneCaption("zh", "SRT")),
            ).isEmpty(),
        )

        val tracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/9/caption?t=123",
            captions = listOf(StashSceneCaption("00", "SRT")),
        )
        assertEquals(1, tracks.size)
        assertEquals("https://stash.example.test/scene/9/caption?t=123&lang=00&type=SRT", tracks[0].url)
    }

    @Test
    fun isValidWebVttPayloadValidatesPlainBomLeadingWhitespaceAndRejectsInvalidBodies() {
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("WEBVTT".toByteArray(Charsets.UTF_8)))
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi".toByteArray(Charsets.UTF_8)))
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("WEBVTT - Title\r\n".toByteArray(Charsets.UTF_8)))
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("WEBVTT\tHeader\n".toByteArray(Charsets.UTF_8)))
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("\uFEFFWEBVTT\n\n00:00:01.000 --> 00:00:02.000\n你好".toByteArray(Charsets.UTF_8)))
        assertTrue(StashCaptionPrefetcher.isValidWebVttPayload("\uFEFF  \r\n\tWEBVTT\n".toByteArray(Charsets.UTF_8)))

        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload(ByteArray(0)))
        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload("   \r\n\t  ".toByteArray(Charsets.UTF_8)))
        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload("WEBVTTX\n".toByteArray(Charsets.UTF_8)))
        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload("webvtt\n".toByteArray(Charsets.UTF_8)))
        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload("1\n00:00:01,000 --> 00:00:02,000\nRaw SRT".toByteArray(Charsets.UTF_8)))
        assertFalse(StashCaptionPrefetcher.isValidWebVttPayload("<html>404 Not Found</html>".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun prefetchWritesValidPlainAndBomWebVttToDiskAndPreservesTrackOrder() = runBlocking {
        val plainVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHello\n"
        val bomVtt = "\uFEFFWEBVTT\n\n00:00:03.000 --> 00:00:04.000\n中文字幕\n"

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/scene/10/caption?lang=en&type=vtt" -> MockResponse().setResponseCode(200).setBody(plainVtt)
                "/scene/10/caption?lang=ZH&type=SRT" -> MockResponse().setResponseCode(200).setBody(bomVtt)
                else -> MockResponse().setResponseCode(404)
            }
        }

        val profile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.None,
        )
        val inputTracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/10/caption",
            captions = listOf(
                StashSceneCaption("en", "vtt"),
                StashSceneCaption("ZH", "SRT"),
            ),
        )

        val cacheRoot = tempFolder.newFolder("captions-valid")
        val prefetched = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = profile,
            sceneId = "10",
            tracks = inputTracks,
            okHttpClient = testClient,
        )

        assertEquals(2, prefetched.size)
        assertEquals("en", prefetched[0].languageCode)
        assertEquals("vtt", prefetched[0].captionType)
        assertTrue(prefetched[0].url.startsWith("file:"))
        val file0 = File(URI(prefetched[0].url))
        assertTrue(file0.isFile)
        assertEquals(plainVtt, file0.readText(Charsets.UTF_8))

        assertEquals("ZH", prefetched[1].languageCode)
        assertEquals("SRT", prefetched[1].captionType)
        assertTrue(prefetched[1].url.startsWith("file:"))
        val file1 = File(URI(prefetched[1].url))
        assertTrue(file1.isFile)
        assertEquals(bomVtt, file1.readText(Charsets.UTF_8))
    }

    @Test
    fun prefetchSilentlySkipsHttp404Http500EmptyInvalidBodyAndSlowTimeout() = runBlocking {
        val validVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nSurvivor\n"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/scene/20/caption?lang=missing&type=srt" -> MockResponse().setResponseCode(404).setBody("Not found")
                "/scene/20/caption?lang=broken&type=srt" -> MockResponse().setResponseCode(500).setBody("Internal error")
                "/scene/20/caption?lang=empty&type=srt" -> MockResponse().setResponseCode(200).setBody("")
                "/scene/20/caption?lang=invalid&type=srt" -> MockResponse().setResponseCode(200).setBody("1\n00:00:01,000 --> 00:00:02,000\nNot VTT")
                "/scene/20/caption?lang=slow&type=srt" -> MockResponse()
                    .setResponseCode(200)
                    .setHeadersDelay(3, TimeUnit.SECONDS)
                    .setBody(validVtt)
                "/scene/20/caption?lang=zh&type=srt" -> MockResponse().setResponseCode(200).setBody(validVtt)
                else -> MockResponse().setResponseCode(404)
            }
        }

        val profile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.None,
        )
        val tracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/20/caption",
            captions = listOf(
                StashSceneCaption("missing", "srt"),
                StashSceneCaption("broken", "srt"),
                StashSceneCaption("empty", "srt"),
                StashSceneCaption("invalid", "srt"),
                StashSceneCaption("slow", "srt"),
                StashSceneCaption("zh", "srt"),
            ),
        )

        val cacheRoot = tempFolder.newFolder("captions-errors")
        val startedNanos = System.nanoTime()
        val prefetched = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = profile,
            sceneId = "20",
            tracks = tracks,
            okHttpClient = testClient,
            timeoutMs = 350L,
        )
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)

        assertTrue("Expected timeout guard to return promptly, took ${elapsedMs}ms", elapsedMs < 1_500L)
        assertEquals(1, prefetched.size)
        assertEquals("zh", prefetched[0].languageCode)
        assertEquals("srt", prefetched[0].captionType)
        assertEquals(validVtt, File(URI(prefetched[0].url)).readText(Charsets.UTF_8))
    }

    @Test
    fun prefetchSendsSameOriginApiKeyAndSessionCookieHeaders() = runBlocking {
        val validVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nAuthed\n"
        server.enqueue(MockResponse().setResponseCode(200).setBody(validVtt))
        server.enqueue(MockResponse().setResponseCode(200).setBody(validVtt))

        val cacheRoot = tempFolder.newFolder("captions-auth")

        val apiKeyProfile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.ApiKey,
            apiKey = "secret-api-key-123",
        )
        val apiKeyTracks = buildStashCaptionTracks(
            profile = apiKeyProfile,
            captionBaseUrl = "/scene/30/caption",
            captions = listOf(StashSceneCaption("zh", "srt")),
        )
        val apiKeyResult = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = apiKeyProfile,
            sceneId = "30",
            tracks = apiKeyTracks,
            okHttpClient = testClient,
        )
        assertEquals(1, apiKeyResult.size)
        val apiKeyRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("secret-api-key-123", apiKeyRequest.getHeader("ApiKey"))
        assertNull(apiKeyRequest.getHeader("Cookie"))

        val cookieProfile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.SessionCookie,
            sessionCookie = "session=secret-cookie-456",
        )
        val cookieTracks = buildStashCaptionTracks(
            profile = cookieProfile,
            captionBaseUrl = "/scene/31/caption",
            captions = listOf(StashSceneCaption("00", "srt")),
        )
        val cookieResult = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = cookieProfile,
            sceneId = "31",
            tracks = cookieTracks,
            okHttpClient = testClient,
        )
        assertEquals(1, cookieResult.size)
        val cookieRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("session=secret-cookie-456", cookieRequest.getHeader("Cookie"))
        assertNull(cookieRequest.getHeader("ApiKey"))
    }

    @Test
    fun prefetchCrossOriginRedirectStripsApiKeyCookieAndAuthorizationHeaders() = runBlocking {
        val externalServer = MockWebServer()
        externalServer.start()
        try {
            val redirectedVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nExternal\n"
            val redirectTarget = externalServer.url("/external/caption.vtt").toString()

            // First case: ApiKey mode redirecting cross-origin (different port)
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", redirectTarget),
            )
            externalServer.enqueue(MockResponse().setResponseCode(200).setBody(redirectedVtt))

            val cacheRoot = tempFolder.newFolder("captions-redirect")
            val apiKeyProfile = StashServerProfile(
                baseUrl = serverBaseUrl(server),
                authMode = StashServerAuthMode.ApiKey,
                apiKey = "secret-key-must-not-leak",
            )
            val apiKeyTracks = buildStashCaptionTracks(
                profile = apiKeyProfile,
                captionBaseUrl = "/scene/40/caption",
                captions = listOf(StashSceneCaption("zh", "srt")),
            )

            // Also inject an Authorization header in an application interceptor to prove origin guard strips it cross-origin
            val clientWithAuthHeader = testClient.newBuilder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("Authorization", "Bearer should-be-stripped")
                            .build(),
                    )
                }
                .build()

            val apiKeyResult = StashCaptionPrefetcher.prefetchToDirectory(
                cacheRootDir = cacheRoot,
                profile = apiKeyProfile,
                sceneId = "40",
                tracks = apiKeyTracks,
                okHttpClient = clientWithAuthHeader,
            )
            assertEquals(1, apiKeyResult.size)

            val originHop1 = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals("secret-key-must-not-leak", originHop1.getHeader("ApiKey"))

            val externalHop1 = externalServer.takeRequest(2, TimeUnit.SECONDS)!!
            assertNull(externalHop1.getHeader("ApiKey"))
            assertNull(externalHop1.getHeader("Cookie"))
            assertNull(externalHop1.getHeader("Authorization"))

            // Second case: SessionCookie mode redirecting cross-origin
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", redirectTarget),
            )
            externalServer.enqueue(MockResponse().setResponseCode(200).setBody(redirectedVtt))

            val cookieProfile = StashServerProfile(
                baseUrl = serverBaseUrl(server),
                authMode = StashServerAuthMode.SessionCookie,
                sessionCookie = "session=must-not-leak",
            )
            val cookieTracks = buildStashCaptionTracks(
                profile = cookieProfile,
                captionBaseUrl = "/scene/41/caption",
                captions = listOf(StashSceneCaption("00", "srt")),
            )
            val cookieResult = StashCaptionPrefetcher.prefetchToDirectory(
                cacheRootDir = cacheRoot,
                profile = cookieProfile,
                sceneId = "41",
                tracks = cookieTracks,
                okHttpClient = clientWithAuthHeader,
            )
            assertEquals(1, cookieResult.size)

            val originHop2 = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals("session=must-not-leak", originHop2.getHeader("Cookie"))

            val externalHop2 = externalServer.takeRequest(2, TimeUnit.SECONDS)!!
            assertNull(externalHop2.getHeader("ApiKey"))
            assertNull(externalHop2.getHeader("Cookie"))
            assertNull(externalHop2.getHeader("Authorization"))
        } finally {
            externalServer.shutdown()
        }
    }

    @Test
    fun prefetchRefetchingSameSceneOverwritesStaleLocalVttFile() = runBlocking {
        val v1 = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nOld version\n"
        val v2 = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nUpdated version\n"
        server.enqueue(MockResponse().setResponseCode(200).setBody(v1))
        server.enqueue(MockResponse().setResponseCode(200).setBody(v2))

        val profile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.None,
        )
        val tracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/50/caption",
            captions = listOf(StashSceneCaption("zh", "srt")),
        )
        val cacheRoot = tempFolder.newFolder("captions-overwrite")

        val first = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = profile,
            sceneId = "50",
            tracks = tracks,
            okHttpClient = testClient,
        )
        assertEquals(1, first.size)
        val firstFile = File(URI(first[0].url))
        assertEquals(v1, firstFile.readText(Charsets.UTF_8))

        val second = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = profile,
            sceneId = "50",
            tracks = tracks,
            okHttpClient = testClient,
        )
        assertEquals(1, second.size)
        val secondFile = File(URI(second[0].url))
        assertEquals(firstFile.canonicalPath, secondFile.canonicalPath)
        assertEquals(v2, secondFile.readText(Charsets.UTF_8))
    }

    @Test
    fun prefetchPrunesOldSceneDirectoriesBeyondMaxCachedScenes() = runBlocking {
        val validVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nCached\n"
        val profile = StashServerProfile(
            baseUrl = serverBaseUrl(server),
            authMode = StashServerAuthMode.None,
        )
        val cacheRoot = tempFolder.newFolder("captions-prune")

        // Pre-populate 4 older scene directories with distinct ascending timestamps
        val baseTime = System.currentTimeMillis() - 60_000L
        listOf("1", "2", "3", "4").forEachIndexed { idx, sceneId ->
            val dir = File(cacheRoot, "scene_$sceneId").apply { mkdirs() }
            File(dir, "track_0.vtt").writeText(validVtt)
            dir.setLastModified(baseTime + idx * 5_000L)
        }

        server.enqueue(MockResponse().setResponseCode(200).setBody(validVtt))
        val tracks = buildStashCaptionTracks(
            profile = profile,
            captionBaseUrl = "/scene/5/caption",
            captions = listOf(StashSceneCaption("zh", "srt")),
        )

        val result = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = profile,
            sceneId = "5",
            tracks = tracks,
            okHttpClient = testClient,
            maxCachedScenes = 3,
        )

        assertEquals(1, result.size)
        assertTrue(File(URI(result[0].url)).isFile)

        val remainingDirs = cacheRoot.listFiles { file -> file.isDirectory }
            .orEmpty()
            .map { it.name }
            .toSet()
        assertEquals(3, remainingDirs.size)
        assertEquals(setOf("scene_3", "scene_4", "scene_5"), remainingDirs)
    }

    @Test
    fun prefetchReturnsEmptyImmediatelyWhenTracksEmptyOrProfileUnconfigured() = runBlocking {
        val cacheRoot = tempFolder.newFolder("captions-noop")
        val configuredProfile = StashServerProfile(baseUrl = serverBaseUrl(server))
        val emptyTracksResult = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = configuredProfile,
            sceneId = "60",
            tracks = emptyList(),
            okHttpClient = testClient,
        )
        assertTrue(emptyTracksResult.isEmpty())

        val unconfiguredResult = StashCaptionPrefetcher.prefetchToDirectory(
            cacheRootDir = cacheRoot,
            profile = StashServerProfile(baseUrl = ""),
            sceneId = "60",
            tracks = listOf(StashCaptionTrack("zh", "srt", "http://example.invalid/caption")),
            okHttpClient = testClient,
        )
        assertTrue(unconfiguredResult.isEmpty())
        assertEquals(0, server.requestCount)
    }

    private fun serverBaseUrl(mockWebServer: MockWebServer): String =
        mockWebServer.url("").toString().trimEnd('/')
}
