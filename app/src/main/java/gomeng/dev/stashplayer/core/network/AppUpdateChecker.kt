package gomeng.dev.stashplayer.core.network

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

const val STASH_ANDROID_RELEASES_URL = "https://github.com/lzcy1326/stash-player-android/releases"
const val STASH_ANDROID_LATEST_RELEASE_API_URL =
    "https://raw.githubusercontent.com/lzcy1326/stash-player-android/main/updates/channels.json"
const val STASH_ANDROID_MIRRORS_CONFIG_URL =
    "https://raw.githubusercontent.com/lzcy1326/stash-player-android/main/updates/mirrors.json"
private const val STASH_ANDROID_JSDELIVR_BASE =
    "https://cdn.jsdelivr.net/gh/lzcy1326/stash-player-android@main"
internal val STASH_ANDROID_CHANNEL_MANIFEST_URLS = listOf(
    "https://gh-proxy.org/$STASH_ANDROID_LATEST_RELEASE_API_URL",
    "https://cdn.gh-proxy.org/$STASH_ANDROID_LATEST_RELEASE_API_URL",
    "$STASH_ANDROID_JSDELIVR_BASE/updates/channels.json",
    STASH_ANDROID_LATEST_RELEASE_API_URL,
)
internal val STASH_ANDROID_MIRRORS_MANIFEST_URLS = listOf(
    "https://gh-proxy.org/$STASH_ANDROID_MIRRORS_CONFIG_URL",
    "https://cdn.gh-proxy.org/$STASH_ANDROID_MIRRORS_CONFIG_URL",
    "$STASH_ANDROID_JSDELIVR_BASE/updates/mirrors.json",
    STASH_ANDROID_MIRRORS_CONFIG_URL,
)
internal val DEFAULT_APK_MIRROR_PREFIXES = listOf(
    "https://gh-proxy.org/",
    "https://cdn.gh-proxy.org/",
)
private const val GITHUB_RELEASE_API = "https://api.github.com/repos/lzcy1326/stash-player-android/releases"
internal const val GITHUB_RELEASE_ASSET_API_PREFIX = "$GITHUB_RELEASE_API/assets/"

data class AppUpdateMirrorNode(
    val id: String,
    val name: String? = null,
    val prefix: String,
)

enum class AppUpdateDownloadSourceKind {
    Mirror,
    GitHubDirect,
}

data class AppUpdateDownloadSource(
    val id: String,
    val kind: AppUpdateDownloadSourceKind,
    val downloadUrl: String,
    val label: String? = null,
    val order: Int = 0,
)

data class AppUpdateApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val sources: List<AppUpdateDownloadSource> = emptyList(),
)

fun AppUpdateApkAsset.availableSources(): List<AppUpdateDownloadSource> =
    if (sources.isNotEmpty()) {
        sources
    } else {
        listOf(
            AppUpdateDownloadSource(
                id = "github_direct",
                kind = AppUpdateDownloadSourceKind.GitHubDirect,
                downloadUrl = downloadUrl,
            ),
        )
    }

fun AppUpdateApkAsset.sourceById(sourceId: String?): AppUpdateDownloadSource {
    val all = availableSources()
    return sourceId?.let { target -> all.firstOrNull { it.id == target } } ?: all.first()
}

fun AppUpdateApkAsset.nextSourceAfter(currentSourceId: String?): AppUpdateDownloadSource? {
    val all = availableSources()
    if (all.isEmpty()) return null
    val index = currentSourceId?.let { id -> all.indexOfFirst { it.id == id } } ?: -1
    val nextIndex = if (index >= 0) index + 1 else 1
    return all.getOrNull(nextIndex)
}

data class AppUpdateRelease(
    val versionName: String,
    val releaseUrl: String,
    val changelog: String? = null,
    val apkAsset: AppUpdateApkAsset? = null,
)

data class AppUpdateNotice(
    val currentVersionName: String,
    val latestVersionName: String,
    val releaseUrl: String,
    val changelog: String? = null,
    val apkAsset: AppUpdateApkAsset? = null,
)

class AppUpdateChecker(
    private val client: OkHttpClient = OkHttpClient(),
    private val latestReleaseApiUrl: String = STASH_ANDROID_LATEST_RELEASE_API_URL,
    private val channel: String = "phone",
    private val mirrorsConfigUrl: String = STASH_ANDROID_MIRRORS_CONFIG_URL,
) {
    suspend fun fetchRemoteMirrors(): List<AppUpdateMirrorNode>? = withContext(Dispatchers.IO) {
        val candidateUrls = if (mirrorsConfigUrl == STASH_ANDROID_MIRRORS_CONFIG_URL) {
            STASH_ANDROID_MIRRORS_MANIFEST_URLS
        } else {
            listOf(mirrorsConfigUrl)
        }
        for (url in candidateUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "Stash-Android-Player")
                    .build()
                val call = client.newCall(request)
                call.timeout().timeout(4, TimeUnit.SECONDS)
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Mirrors config request failed: HTTP ${response.code}")
                    }
                    val parsed = parseMirrorsConfig(response.body?.string().orEmpty())
                    if (parsed != null) return@withContext parsed
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Fall through to next mirrors config source.
            }
        }
        null
    }

    internal fun buildChannelManifestUrls(remoteMirrors: List<AppUpdateMirrorNode>?): List<String> {
        if (remoteMirrors == null) return STASH_ANDROID_CHANNEL_MANIFEST_URLS
        return buildList {
            remoteMirrors.forEach { mirror ->
                add("${mirror.prefix}$STASH_ANDROID_LATEST_RELEASE_API_URL")
            }
            add("$STASH_ANDROID_JSDELIVR_BASE/updates/channels.json")
            add(STASH_ANDROID_LATEST_RELEASE_API_URL)
            addAll(STASH_ANDROID_CHANNEL_MANIFEST_URLS)
        }.distinct()
    }

    suspend fun fetchLatestRelease(): AppUpdateRelease = withContext(Dispatchers.IO) {
        val useRemoteMirrors =
            latestReleaseApiUrl == STASH_ANDROID_LATEST_RELEASE_API_URL ||
                mirrorsConfigUrl != STASH_ANDROID_MIRRORS_CONFIG_URL
        val remoteMirrors = if (useRemoteMirrors) fetchRemoteMirrors() else null
        val candidateUrls = if (latestReleaseApiUrl == STASH_ANDROID_LATEST_RELEASE_API_URL) {
            buildChannelManifestUrls(remoteMirrors)
        } else {
            listOf(latestReleaseApiUrl)
        }
        var lastFailure: Exception? = null
        for (url in candidateUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "Stash-Android-Player")
                    .build()
                val call = client.newCall(request)
                call.timeout().timeout(8, TimeUnit.SECONDS)
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Latest release request failed: HTTP ${response.code}")
                    }
                    return@withContext parseChannelUpdate(
                        json = response.body?.string().orEmpty(),
                        channel = channel,
                        remoteMirrors = remoteMirrors,
                    ) ?: throw IllegalStateException("Latest release response is missing version data")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                lastFailure = failure
            }
        }
        throw lastFailure ?: IllegalStateException("Latest release request failed")
    }

    suspend fun checkForUpdate(currentVersionName: String): AppUpdateNotice? {
        return resolveAppUpdateNotice(
            currentVersionName = currentVersionName,
            latestRelease = fetchLatestRelease(),
        )
    }

    internal suspend fun fetchAlternateDownloadUrl(asset: AppUpdateApkAsset): String? = withContext(Dispatchers.IO) {
        val downloadPrefix = "$STASH_ANDROID_RELEASES_URL/download/"
        if (!asset.downloadUrl.startsWith(downloadPrefix)) return@withContext null
        val tag = asset.downloadUrl.removePrefix(downloadPrefix).substringBefore('/')
        if (tag.isBlank()) return@withContext null
        val request = Request.Builder()
            .url(GITHUB_RELEASE_API.toHttpUrl().newBuilder().addPathSegment("tags").addPathSegment(tag).build())
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Stash-Android-Player")
            .build()
        val call = client.newCall(request)
        call.timeout().timeout(6, TimeUnit.SECONDS)
        call.execute().use { response ->
            if (!response.isSuccessful) return@use null
            val release = appUpdateMoshi.adapter(GitHubLatestReleaseResponse::class.java)
                .fromJson(response.body?.string().orEmpty())
            val id = release?.assets?.firstOrNull {
                it.name == asset.name && it.browserDownloadUrl == asset.downloadUrl
            }?.id?.takeIf { it > 0 }
            id?.let { "$GITHUB_RELEASE_ASSET_API_PREFIX$it" }
        }
    }
}

fun parseMirrorsConfig(json: String): List<AppUpdateMirrorNode>? {
    val config = runCatching {
        appUpdateMoshi.adapter(MirrorsConfigManifest::class.java).fromJson(json)
    }.getOrNull() ?: return null
    val rawMirrors = config.mirrors ?: return null
    val reservedIds = setOf("github_direct", "github_api")
    val seenPrefixes = mutableSetOf<String>()
    val usedIds = mutableSetOf<String>()
    val parsed = mutableListOf<AppUpdateMirrorNode>()
    rawMirrors.forEachIndexed { index, entry ->
        if (entry.enabled == false) return@forEachIndexed
        val rawPrefix = entry.prefix?.trim()?.takeIf { it.startsWith("https://") } ?: return@forEachIndexed
        val normalizedPrefix = if (rawPrefix.endsWith('/')) rawPrefix else "$rawPrefix/"
        if (normalizedPrefix.toHttpUrlOrNull() == null) return@forEachIndexed
        if (!seenPrefixes.add(normalizedPrefix)) return@forEachIndexed
        val rawId = entry.id?.trim()?.takeIf { it.isNotEmpty() && it !in reservedIds && it !in usedIds }
        val resolvedId = rawId ?: "mirror_${index + 1}"
        usedIds.add(resolvedId)
        val resolvedName = entry.name?.trim()?.takeIf { it.isNotEmpty() }
        parsed.add(AppUpdateMirrorNode(id = resolvedId, name = resolvedName, prefix = normalizedPrefix))
        if (parsed.size >= 8) return parsed
    }
    return parsed
}

fun parseChannelUpdate(
    json: String,
    channel: String,
    remoteMirrors: List<AppUpdateMirrorNode>? = null,
): AppUpdateRelease? {
    val manifest = appUpdateMoshi.adapter(ChannelManifest::class.java).fromJson(json) ?: return null
    val entry = when (channel) {
        "phone" -> manifest.phone
        "tv" -> manifest.tv
        else -> null
    } ?: return null
    val version = entry.versionName?.takeIf { normalizeAppVersionName(it) == it } ?: return null
    if (entry.versionCode == null || entry.versionCode <= 0) return null
    val url = entry.apkUrl?.takeIf {
        it.startsWith("https://github.com/lzcy1326/stash-player-android/releases/download/") &&
            it.substringAfterLast('/').startsWith(if (channel == "phone") "StashPlayer-Mobile-" else "StashPlayer-TV-") &&
            it.endsWith(".apk")
    } ?: return null
    val releaseUrl = entry.releaseUrl?.takeIf {
        it.startsWith("https://github.com/lzcy1326/stash-player-android/releases/tag/")
    } ?: return null
    val rawSha256 = entry.sha256?.trim()?.takeIf { it.isNotEmpty() }
    val normalizedSha256 = if (rawSha256 == null) {
        null
    } else if (sha256Pattern.matches(rawSha256)) {
        rawSha256.lowercase()
    } else {
        return null
    }
    val sources = buildList {
        if (remoteMirrors != null) {
            remoteMirrors.forEachIndexed { index, node ->
                add(
                    AppUpdateDownloadSource(
                        id = node.id,
                        kind = AppUpdateDownloadSourceKind.Mirror,
                        downloadUrl = "${node.prefix}$url",
                        label = node.name,
                        order = index + 1,
                    ),
                )
            }
        } else {
            val validMirrorUrls = (entry.mirrorUrls?.filter {
                it.startsWith("https://") && it.endsWith("/$url")
            } ?: DEFAULT_APK_MIRROR_PREFIXES.map { "$it$url" })
                .distinct()
                .take(8)
            validMirrorUrls.forEachIndexed { index, mirrorUrl ->
                add(
                    AppUpdateDownloadSource(
                        id = "mirror_${index + 1}",
                        kind = AppUpdateDownloadSourceKind.Mirror,
                        downloadUrl = mirrorUrl,
                        order = index + 1,
                    ),
                )
            }
        }
        add(
            AppUpdateDownloadSource(
                id = "github_direct",
                kind = AppUpdateDownloadSourceKind.GitHubDirect,
                downloadUrl = url,
            ),
        )
    }
    return AppUpdateRelease(
        versionName = version,
        releaseUrl = releaseUrl,
        changelog = entry.notes?.trim()?.takeIf { it.isNotEmpty() },
        apkAsset = AppUpdateApkAsset(
            name = url.substringAfterLast('/'),
            downloadUrl = url,
            sha256 = normalizedSha256,
            sources = sources,
        ),
    )
}

private val sha256Pattern = Regex("^[0-9a-fA-F]{64}$")

private data class MirrorsConfigManifest(
    val version: Int? = null,
    val mirrors: List<MirrorConfigEntry>? = null,
)
private data class MirrorConfigEntry(
    val id: String? = null,
    val name: String? = null,
    val prefix: String? = null,
    val enabled: Boolean? = null,
)
private data class ChannelManifest(val phone: ChannelEntry? = null, val tv: ChannelEntry? = null)
private data class ChannelEntry(
    val versionName: String? = null,
    val versionCode: Long? = null,
    val apkUrl: String? = null,
    val releaseUrl: String? = null,
    val notes: String? = null,
    val sha256: String? = null,
    val mirrorUrls: List<String>? = null,
)

fun parseGitHubLatestRelease(json: String): AppUpdateRelease? {
    val release = appUpdateMoshi.adapter(GitHubLatestReleaseResponse::class.java).fromJson(json)
        ?: return null
    val versionName = normalizeAppVersionName(release.tagName ?: release.name ?: return null)
        ?: return null
    val releaseUrl = release.htmlUrl?.takeIf { it.isNotBlank() } ?: STASH_ANDROID_RELEASES_URL
    return AppUpdateRelease(
        versionName = versionName,
        releaseUrl = releaseUrl,
        changelog = release.body?.trim()?.takeIf { it.isNotBlank() },
        apkAsset = release.assets.orEmpty().firstNotNullOfOrNull { asset -> asset.toApkAssetOrNull() },
    )
}

fun resolveAppUpdateNotice(
    currentVersionName: String,
    latestRelease: AppUpdateRelease,
): AppUpdateNotice? {
    if (!isAppUpdateAvailable(currentVersionName, latestRelease.versionName)) return null
    return AppUpdateNotice(
        currentVersionName = normalizeAppVersionName(currentVersionName) ?: currentVersionName,
        latestVersionName = latestRelease.versionName,
        releaseUrl = latestRelease.releaseUrl,
        changelog = latestRelease.changelog,
        apkAsset = latestRelease.apkAsset,
    )
}

fun isAppUpdateAvailable(
    currentVersionName: String,
    latestVersionName: String,
): Boolean {
    val current = normalizeAppVersionParts(currentVersionName) ?: return false
    val latest = normalizeAppVersionParts(latestVersionName) ?: return false
    val maxSize = maxOf(current.size, latest.size)
    for (index in 0 until maxSize) {
        val currentPart = current.getOrElse(index) { 0 }
        val latestPart = latest.getOrElse(index) { 0 }
        if (latestPart != currentPart) return latestPart > currentPart
    }
    val currentForkVersion = lzcyForkVersion(currentVersionName) ?: LzcyForkVersion(0, 0, 0)
    val latestForkVersion = lzcyForkVersion(latestVersionName) ?: LzcyForkVersion(0, 0, 0)
    return latestForkVersion > currentForkVersion
}

fun normalizeAppVersionParts(versionName: String): List<Int>? {
    val core = versionName
        .trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
    val parts = core.split('.')
        .filter { it.isNotBlank() }
        .map { part -> part.toIntOrNull() ?: return null }
    return parts.takeIf { it.isNotEmpty() }
}

private data class LzcyForkVersion(
    val major: Int,
    val feature: Int,
    val fix: Int,
) : Comparable<LzcyForkVersion> {
    override fun compareTo(other: LzcyForkVersion): Int =
        compareValuesBy(this, other, LzcyForkVersion::major, LzcyForkVersion::feature, LzcyForkVersion::fix)
}

private val lzcyForkVersionPattern = Regex(
    pattern = """-lzcy(\d+)\.(\d+)\.(\d+)(?:-(?:debug|tv-mvp))?$""",
    option = RegexOption.IGNORE_CASE,
)

private fun lzcyForkVersion(versionName: String): LzcyForkVersion? {
    val groups = lzcyForkVersionPattern.find(versionName.trim())?.groupValues ?: return null
    val major = groups.getOrNull(1)?.toIntOrNull() ?: return null
    val feature = groups.getOrNull(2)?.toIntOrNull() ?: return null
    val fix = groups.getOrNull(3)?.toIntOrNull() ?: return null
    return LzcyForkVersion(major, feature, fix)
}

private fun normalizeAppVersionName(versionName: String): String? {
    val coreVersionName = normalizeAppVersionParts(versionName)?.joinToString(".") ?: return null
    val forkVersion = lzcyForkVersion(versionName)
    return forkVersion?.let {
        "$coreVersionName-lzcy${it.major}.${it.feature}.${it.fix}"
    } ?: coreVersionName
}

internal val appUpdateMoshi: Moshi = Moshi.Builder()
    .add(KotlinJsonAdapterFactory())
    .build()

private data class GitHubLatestReleaseResponse(
    @Json(name = "tag_name") val tagName: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "assets") val assets: List<GitHubReleaseAsset>? = null,
)

private data class GitHubReleaseAsset(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null,
    @Json(name = "content_type") val contentType: String? = null,
    @Json(name = "size") val size: Long? = null,
)

private fun GitHubReleaseAsset.toApkAssetOrNull(): AppUpdateApkAsset? {
    val assetName = name?.takeIf { it.isNotBlank() } ?: return null
    val downloadUrl = browserDownloadUrl?.takeIf { it.isNotBlank() } ?: return null
    val isApk = assetName.endsWith(".apk", ignoreCase = true) ||
        contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
    if (!isApk) return null
    return AppUpdateApkAsset(
        name = assetName,
        downloadUrl = downloadUrl,
        sizeBytes = size?.takeIf { it > 0L },
    )
}
