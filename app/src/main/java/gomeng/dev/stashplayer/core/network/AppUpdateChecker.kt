package gomeng.dev.stashplayer.core.network

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

const val STASH_ANDROID_RELEASES_URL = "https://github.com/lzcy1326/stash-player-android/releases"
const val STASH_ANDROID_LATEST_RELEASE_API_URL =
    "https://raw.githubusercontent.com/lzcy1326/stash-player-android/main/updates/channels.json"
private const val GITHUB_RELEASE_API = "https://api.github.com/repos/lzcy1326/stash-player-android/releases"
internal const val GITHUB_RELEASE_ASSET_API_PREFIX = "$GITHUB_RELEASE_API/assets/"

data class AppUpdateApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long? = null,
)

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
) {
    suspend fun fetchLatestRelease(): AppUpdateRelease = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestReleaseApiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Stash-Android-Player")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Latest release request failed: HTTP ${response.code}")
            }
            parseChannelUpdate(response.body?.string().orEmpty(), channel)
                ?: throw IllegalStateException("Latest release response is missing version data")
        }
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

fun parseChannelUpdate(json: String, channel: String): AppUpdateRelease? {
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
    return AppUpdateRelease(
        versionName = version,
        releaseUrl = releaseUrl,
        changelog = entry.notes?.trim()?.takeIf { it.isNotEmpty() },
        apkAsset = AppUpdateApkAsset(name = url.substringAfterLast('/'), downloadUrl = url),
    )
}

private data class ChannelManifest(val phone: ChannelEntry? = null, val tv: ChannelEntry? = null)
private data class ChannelEntry(
    val versionName: String? = null,
    val versionCode: Long? = null,
    val apkUrl: String? = null,
    val releaseUrl: String? = null,
    val notes: String? = null,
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

private val appUpdateMoshi: Moshi = Moshi.Builder()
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
