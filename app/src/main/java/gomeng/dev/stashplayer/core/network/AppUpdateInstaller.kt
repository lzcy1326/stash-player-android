package gomeng.dev.stashplayer.core.network

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import gomeng.dev.stashplayer.R
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val KEY_NOTICE_JSON = "noticeJson"

internal enum class UpdateDownloadPhase { Pending, Downloading, Waiting, Complete, Failed }

internal fun appUpdateDownloadSourceLabel(context: Context, source: AppUpdateDownloadSource): String =
    when (source.kind) {
        AppUpdateDownloadSourceKind.GitHubDirect ->
            context.getString(R.string.settings_support_update_source_github)
        AppUpdateDownloadSourceKind.Mirror ->
            source.label?.trim()?.takeIf { it.isNotEmpty() }
                ?: context.getString(
                    R.string.settings_support_update_source_mirror,
                    source.order.coerceAtLeast(1),
                )
    }

internal fun formatTransferSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> {
            val kb = safe / 1024.0
            if (kb >= 100.0) "${kb.toInt()} KB" else String.format(Locale.US, "%.1f KB", kb)
        }
        safe < 1024L * 1024L * 1024L -> {
            val mb = safe / (1024.0 * 1024.0)
            if (mb >= 100.0) "${mb.toInt()} MB" else String.format(Locale.US, "%.1f MB", mb)
        }
        else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
}

internal fun formatTransferSpeed(bytesPerSecond: Long): String = "${formatTransferSize(bytesPerSecond)}/s"

internal data class UpdateDownload(
    val id: Long,
    val version: String,
    val phase: UpdateDownloadPhase,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = -1,
    val usingGitHubApi: Boolean = false,
    val sourceId: String? = null,
)

internal class AppUpdateInstaller(context: Context) {
    private val app = context.applicationContext
    private val manager = requireNotNull(app.getSystemService(DownloadManager::class.java))
    private val prefs = app.getSharedPreferences("phone_update_download", Context.MODE_PRIVATE)
    private val noticeAdapter = appUpdateMoshi.adapter(AppUpdateNotice::class.java)

    fun saveNotice(notice: AppUpdateNotice?) = synchronized(lock) {
        val editor = prefs.edit()
        if (notice == null) {
            editor.remove(KEY_NOTICE_JSON).apply()
        } else {
            editor.putString(KEY_NOTICE_JSON, noticeAdapter.toJson(notice)).apply()
        }
    }

    fun savedNotice(currentVersion: String): AppUpdateNotice? = synchronized(lock) {
        val raw = prefs.getString(KEY_NOTICE_JSON, null) ?: return@synchronized null
        val parsed = runCatching { noticeAdapter.fromJson(raw) }.getOrNull()
        if (parsed == null || !isAppUpdateAvailable(currentVersion, parsed.latestVersionName)) {
            prefs.edit().remove(KEY_NOTICE_JSON).apply()
            return@synchronized null
        }
        parsed
    }

    fun current(currentVersion: String): UpdateDownload? = synchronized(lock) {
        val id = prefs.getLong("id", -1)
        val version = prefs.getString("version", null) ?: return@synchronized null
        if (!isAppUpdateAvailable(currentVersion, version)) {
            runCatching { manager.remove(id) }
            prefs.edit().clear().commit()
            return@synchronized null
        }
        val usingGitHubApi = prefs.getBoolean("usingGitHubApi", false)
        val sourceId = prefs.getString("sourceId", null)
        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (!cursor.moveToFirst()) {
                return@synchronized UpdateDownload(
                    id,
                    version,
                    UpdateDownloadPhase.Failed,
                    usingGitHubApi = usingGitHubApi,
                    sourceId = sourceId,
                )
            }
            fun column(name: String) = cursor.getColumnIndexOrThrow(name)
            val phase = when (cursor.getInt(column(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_PENDING -> UpdateDownloadPhase.Pending
                DownloadManager.STATUS_PAUSED -> UpdateDownloadPhase.Waiting
                DownloadManager.STATUS_RUNNING -> UpdateDownloadPhase.Downloading
                DownloadManager.STATUS_SUCCESSFUL -> {
                    if (manager.getUriForDownloadedFile(id) != null && expectedArchive(version)) {
                        UpdateDownloadPhase.Complete
                    } else UpdateDownloadPhase.Failed
                }
                else -> UpdateDownloadPhase.Failed
            }
            UpdateDownload(
                id,
                version,
                phase,
                cursor.getLong(column(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                cursor.getLong(column(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                usingGitHubApi,
                sourceId,
            )
        }
    }

    fun enqueue(
        currentVersion: String,
        version: String,
        asset: AppUpdateApkAsset,
        replaceStalled: UpdateDownload? = null,
        sourceId: String? = null,
        forceReplace: Boolean = false,
    ): UpdateDownload =
        synchronized(lock) {
            require(isAppUpdateAvailable(currentVersion, version))
            val previous = current(currentVersion)
            if (previous != null && !forceReplace) {
                if (replaceStalled != null && replaceStalled.id != previous.id) return@synchronized previous
                if (previous.phase == UpdateDownloadPhase.Complete) return@synchronized previous
                if (previous.phase != UpdateDownloadPhase.Failed &&
                    (replaceStalled == null || previous.downloadedBytes != replaceStalled.downloadedBytes)
                ) return@synchronized previous
            }
            val directory = requireNotNull(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS))
            val updates = File(directory, "updates")
            check(updates.isDirectory || updates.mkdirs())
            val path = "updates/${UUID.randomUUID()}.apk"
            val usingGitHubApi = asset.downloadUrl.startsWith(GITHUB_RELEASE_ASSET_API_PREFIX)
            val effectiveSourceId = sourceId ?: asset.sources.firstOrNull { it.downloadUrl == asset.downloadUrl }?.id
            val request = DownloadManager.Request(Uri.parse(asset.downloadUrl))
                .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, path)
                .setTitle(asset.name)
                .setMimeType(APK_MIME_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            if (usingGitHubApi) request.addRequestHeader("Accept", "application/octet-stream")
            val id = manager.enqueue(request)
            if (!prefs.edit()
                    .putLong("id", id)
                    .putString("version", version)
                    .putString("path", path)
                    .putBoolean("usingGitHubApi", usingGitHubApi)
                    .putString("sourceId", effectiveSourceId)
                    .putString("sha256", asset.sha256?.lowercase().orEmpty())
                    .commit()
            ) {
                manager.remove(id)
                error("Could not save the update task")
            }
            if (previous != null) runCatching { manager.remove(previous.id) }
            UpdateDownload(
                id,
                version,
                UpdateDownloadPhase.Pending,
                usingGitHubApi = usingGitHubApi,
                sourceId = effectiveSourceId,
            )
        }

    private fun expectedArchive(version: String): Boolean {
        val path = prefs.getString("path", null) ?: return false
        val directory = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return false
        val file = File(directory, path)
        if (!file.isFile) return false
        val archive = app.packageManager.getPackageArchiveInfo(file.absolutePath, 0) ?: return false
        if (archive.packageName != app.packageName || archive.versionName != version) return false
        val expectedSha256 = prefs.getString("sha256", null)?.trim()?.takeIf { it.isNotEmpty() } ?: return true
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actualSha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        return actualSha256.equals(expectedSha256, ignoreCase = true)
    }

    fun canRequestPackageInstalls(): Boolean = app.packageManager.canRequestPackageInstalls()

    fun openUnknownAppSourcesSettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
    }

    fun launchInstaller(context: Context, download: UpdateDownload) {
        check(expectedArchive(download.version))
        val uri = checkNotNull(manager.getUriForDownloadedFile(download.id))
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private companion object {
        val lock = Any()
    }
}
