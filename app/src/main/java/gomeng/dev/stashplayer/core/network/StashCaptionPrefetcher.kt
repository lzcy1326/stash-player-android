package gomeng.dev.stashplayer.core.network

import android.content.Context
import gomeng.dev.stashplayer.core.debug.StashDebugLogBuffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicReferenceArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.ByteString.Companion.encodeUtf8
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object StashCaptionPrefetcher {
    const val DEFAULT_TIMEOUT_MS: Long = 2_500L
    const val MAX_CACHED_SCENES: Int = 20

    private const val CACHE_DIR_NAME: String = "stash-captions"
    private const val LOG_TAG: String = "CaptionPrefetch"
    private const val HTTP_OK: Int = 200
    private const val MAX_CAPTION_BYTES: Int = 10 * 1024 * 1024
    private const val READ_BUFFER_BYTES: Int = 8 * 1024
    private val WEBVTT_HEADER_BYTES: ByteArray = "WEBVTT".toByteArray(Charsets.US_ASCII)
    private val SAFE_SCENE_ID_REGEX: Regex = Regex("^[A-Za-z0-9_-]+$")

    suspend fun prefetch(
        context: Context,
        profile: StashServerProfile,
        sceneId: String,
        tracks: List<StashCaptionTrack>,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): List<StashCaptionTrack> {
        if (tracks.isEmpty() || !profile.isConfigured()) return emptyList()
        val cacheBase = (context.applicationContext ?: context).cacheDir
        val cacheRootDir = File(cacheBase, CACHE_DIR_NAME)
        return prefetchToDirectory(
            cacheRootDir = cacheRootDir,
            profile = profile,
            sceneId = sceneId,
            tracks = tracks,
            okHttpClient = StashHttpClient.shared,
            timeoutMs = timeoutMs,
            maxCachedScenes = MAX_CACHED_SCENES,
        )
    }

    suspend fun prefetchToDirectory(
        cacheRootDir: File,
        profile: StashServerProfile,
        sceneId: String,
        tracks: List<StashCaptionTrack>,
        okHttpClient: OkHttpClient = StashHttpClient.shared,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxCachedScenes: Int = MAX_CACHED_SCENES,
    ): List<StashCaptionTrack> {
        if (tracks.isEmpty() || !profile.isConfigured() || timeoutMs <= 0L) return emptyList()
        val origin = profile.normalizedBaseUrl().toHttpUrlOrNull() ?: return emptyList()
        val guardedClient = okHttpClient.withStashOriginGuard(
            origin = origin,
            headers = profile.authHeadersFor(origin.toString()),
        )
        val safeSceneDirName = buildSafeSceneDirName(sceneId)
        val sceneDir = File(cacheRootDir, safeSceneDirName)
        val results = AtomicReferenceArray<StashCaptionTrack?>(tracks.size)

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    tracks.forEachIndexed { index, track ->
                        launch {
                            val fetched = fetchAndPersistTrack(
                                client = guardedClient,
                                profile = profile,
                                sceneDir = sceneDir,
                                safeSceneId = safeSceneDirName,
                                index = index,
                                track = track,
                            )
                            if (fetched != null) {
                                results.set(index, fetched)
                            }
                        }
                    }
                }
            }

            val resolved = buildList {
                for (index in 0 until results.length()) {
                    results.get(index)?.let(::add)
                }
            }
            if (resolved.isNotEmpty()) {
                runCatching {
                    sceneDir.setLastModified(System.currentTimeMillis())
                    pruneOldSceneDirectories(
                        cacheRootDir = cacheRootDir,
                        maxCachedScenes = maxCachedScenes,
                        protectedDir = sceneDir,
                    )
                }
            }
            resolved
        }
    }

    fun isValidWebVttPayload(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var offset = 0
        while (offset < bytes.size) {
            if (offset + 2 < bytes.size &&
                bytes[offset] == 0xEF.toByte() &&
                bytes[offset + 1] == 0xBB.toByte() &&
                bytes[offset + 2] == 0xBF.toByte()
            ) {
                offset += 3
            } else if (bytes[offset].isAsciiWhitespace()) {
                offset++
            } else {
                break
            }
        }
        if (bytes.size - offset < WEBVTT_HEADER_BYTES.size) return false
        for (i in WEBVTT_HEADER_BYTES.indices) {
            if (bytes[offset + i] != WEBVTT_HEADER_BYTES[i]) return false
        }
        val nextIndex = offset + WEBVTT_HEADER_BYTES.size
        if (nextIndex == bytes.size) return true
        val nextByte = bytes[nextIndex]
        return nextByte == ' '.code.toByte() ||
            nextByte == '\t'.code.toByte() ||
            nextByte == '\r'.code.toByte() ||
            nextByte == '\n'.code.toByte()
    }

    private suspend fun fetchAndPersistTrack(
        client: OkHttpClient,
        profile: StashServerProfile,
        sceneDir: File,
        safeSceneId: String,
        index: Int,
        track: StashCaptionTrack,
    ): StashCaptionTrack? {
        val url = resolveCaptionHttpUrl(profile, track.url)
        if (url == null) {
            StashDebugLogBuffer.record(
                LOG_TAG,
                "Skipped caption scene=$safeSceneId track=$index lang=${track.languageCode} type=${track.captionType} reason=invalid_url",
            )
            return null
        }

        return try {
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
            val result = executeCancellable(client, request)
            if (result.statusCode != HTTP_OK) {
                StashDebugLogBuffer.record(
                    LOG_TAG,
                    "Skipped caption scene=$safeSceneId track=$index lang=${track.languageCode} type=${track.captionType} reason=http_${result.statusCode}",
                )
                return null
            }
            val bytes = result.bytes
            if (bytes == null || !isValidWebVttPayload(bytes)) {
                StashDebugLogBuffer.record(
                    LOG_TAG,
                    "Skipped caption scene=$safeSceneId track=$index lang=${track.languageCode} type=${track.captionType} reason=invalid_webvtt",
                )
                return null
            }

            val targetFile = File(sceneDir, "track_$index.vtt")
            writeAtomically(targetFile, bytes)
            track.copy(url = targetFile.toURI().toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            StashDebugLogBuffer.record(
                LOG_TAG,
                "Skipped caption scene=$safeSceneId track=$index lang=${track.languageCode} type=${track.captionType} error=${e.javaClass.simpleName}",
            )
            null
        }
    }

    private suspend fun executeCancellable(
        client: OkHttpClient,
        request: Request,
    ): FetchResult = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation {
            call.cancel()
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use { res ->
                        if (res.code != HTTP_OK) {
                            FetchResult(statusCode = res.code, bytes = null)
                        } else {
                            FetchResult(statusCode = res.code, bytes = readBoundedBytes(res))
                        }
                    }
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                } catch (e: Throwable) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }
            }
        })
    }

    private fun readBoundedBytes(response: Response): ByteArray? {
        val body = response.body ?: return null
        val contentLength = body.contentLength()
        if (contentLength > MAX_CAPTION_BYTES) return null
        body.byteStream().use { input ->
            val initialSize = if (contentLength in 1..MAX_CAPTION_BYTES) {
                contentLength.toInt()
            } else {
                READ_BUFFER_BYTES
            }
            val output = ByteArrayOutputStream(initialSize)
            val buffer = ByteArray(READ_BUFFER_BYTES)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_CAPTION_BYTES) return null
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    private fun writeAtomically(targetFile: File, bytes: ByteArray) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
        try {
            tmpFile.writeBytes(bytes)
            try {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    private fun pruneOldSceneDirectories(
        cacheRootDir: File,
        maxCachedScenes: Int,
        protectedDir: File,
    ) {
        if (!cacheRootDir.isDirectory) return
        val directories = cacheRootDir.listFiles { file -> file.isDirectory } ?: return
        val limit = maxCachedScenes.coerceAtLeast(1)
        if (directories.size <= limit) return

        val protectedCanonical = runCatching { protectedDir.canonicalFile }.getOrElse { protectedDir }
        val others = directories.filter { dir ->
            val canonical = runCatching { dir.canonicalFile }.getOrElse { dir }
            canonical != protectedCanonical
        }
        val keepOthersCount = (limit - 1).coerceAtLeast(0)
        val toDelete = others
            .sortedWith(
                compareByDescending<File> { it.lastModified() }
                    .thenBy { it.name },
            )
            .drop(keepOthersCount)
        toDelete.forEach { dir ->
            runCatching { dir.deleteRecursively() }
        }
    }

    private fun resolveCaptionHttpUrl(profile: StashServerProfile, rawUrl: String): HttpUrl? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("file:", ignoreCase = true)) return null
        val absolute = if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            profile.absoluteUrl(trimmed)
        }
        return absolute.toHttpUrlOrNull()
    }

    private fun buildSafeSceneDirName(sceneId: String): String {
        val trimmed = sceneId.trim()
        if (trimmed.isNotEmpty() && trimmed.length <= 64 && SAFE_SCENE_ID_REGEX.matches(trimmed)) {
            return "scene_$trimmed"
        }
        val hash = trimmed.encodeUtf8().sha256().hex().take(16)
        return "scene_$hash"
    }

    private fun Byte.isAsciiWhitespace(): Boolean {
        val value = toInt() and 0xFF
        return value == ' '.code ||
            value == '\t'.code ||
            value == '\r'.code ||
            value == '\n'.code ||
            value == 0x0C ||
            value == 0x0B
    }

    private data class FetchResult(
        val statusCode: Int,
        val bytes: ByteArray?,
    )
}
