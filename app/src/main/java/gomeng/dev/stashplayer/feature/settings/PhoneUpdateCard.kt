package gomeng.dev.stashplayer.feature.settings

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.debug.StashDebugLogBuffer
import gomeng.dev.stashplayer.core.network.AppUpdateChecker
import gomeng.dev.stashplayer.core.network.AppUpdateDownloadSource
import gomeng.dev.stashplayer.core.network.AppUpdateInstaller
import gomeng.dev.stashplayer.core.network.AppUpdateNotice
import gomeng.dev.stashplayer.core.network.UpdateDownload
import gomeng.dev.stashplayer.core.network.UpdateDownloadPhase
import gomeng.dev.stashplayer.core.network.appUpdateDownloadSourceLabel
import gomeng.dev.stashplayer.core.network.availableSources
import gomeng.dev.stashplayer.core.network.formatTransferSize
import gomeng.dev.stashplayer.core.network.nextSourceAfter
import gomeng.dev.stashplayer.core.network.sourceById
import gomeng.dev.stashplayer.core.ui.components.openSupportUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor

private const val UPDATE_STALL_TIMEOUT_MS = 15_000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneUpdateCard(
    currentVersion: String,
    notice: AppUpdateNotice?,
    onNoticeChange: (AppUpdateNotice?) -> Unit,
) {
    val context = LocalContext.current
    val installer = remember(context.applicationContext) { AppUpdateInstaller(context) }
    val checker = remember { AppUpdateChecker() }
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf<UpdateDownload?>(null) }
    var speed by remember { mutableLongStateOf(0L) }
    var loaded by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var stalled by remember { mutableStateOf(false) }
    var switchingSource by remember { mutableStateOf(false) }
    var fallbackAttemptedFor by remember { mutableStateOf<Long?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<Int?>(null) }
    var notes by remember { mutableStateOf<AppUpdateNotice?>(null) }
    var selectedSourceId by remember { mutableStateOf<String?>(null) }
    var recoveredNotice by remember { mutableStateOf<AppUpdateNotice?>(null) }
    val effectiveNotice = notice ?: recoveredNotice

    LaunchedEffect(installer, currentVersion) {
        if (notice == null) {
            val cached = withContext(Dispatchers.IO) { installer.savedNotice(currentVersion) }
            if (cached != null) {
                recoveredNotice = cached
                onNoticeChange(cached)
            }
        }
    }

    LaunchedEffect(installer, currentVersion, refresh) {
        var previous: UpdateDownload? = null
        var sampledAt = SystemClock.elapsedRealtime()
        var lastProgressAt = sampledAt
        do {
            val next = try {
                withContext(Dispatchers.IO) { installer.current(currentVersion) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = R.string.settings_support_update_retry_message
                task?.copy(phase = UpdateDownloadPhase.Failed)
            }
            val now = SystemClock.elapsedRealtime()
            val last = previous
            if (next?.id != last?.id || next?.downloadedBytes != last?.downloadedBytes) lastProgressAt = now
            stalled = next != null && now - lastProgressAt >= UPDATE_STALL_TIMEOUT_MS
            speed = if (next?.phase == UpdateDownloadPhase.Downloading &&
                last?.phase == UpdateDownloadPhase.Downloading && next.id == last.id &&
                next.downloadedBytes >= last.downloadedBytes
            ) {
                val sample = (next.downloadedBytes - last.downloadedBytes) * 1000.0 / (now - sampledAt).coerceAtLeast(1)
                if (speed == 0L) sample.toLong() else (speed * 0.55 + sample * 0.45).toLong()
            } else 0L
            task = next
            previous = next
            sampledAt = now
            loaded = true
            if (next == null || next.phase == UpdateDownloadPhase.Complete || next.phase == UpdateDownloadPhase.Failed) break
            delay(1000)
        } while (true)
    }

    val activeTask = task
    val version = activeTask?.version ?: effectiveNotice?.latestVersionName
    val matchingNotice = effectiveNotice?.takeIf { it.latestVersionName == version }
    val phase = activeTask?.phase
    val active = phase == UpdateDownloadPhase.Downloading || phase == UpdateDownloadPhase.Pending ||
        phase == UpdateDownloadPhase.Waiting
    val retryTask = activeTask?.takeIf { phase == UpdateDownloadPhase.Failed || (active && stalled) }
    val fallbackTask = retryTask?.takeIf {
        !it.usingGitHubApi && (it.phase == UpdateDownloadPhase.Failed || it.downloadedBytes <= 0)
    }
    val fallbackAsset = matchingNotice?.apkAsset
    val availableSources = fallbackAsset?.availableSources().orEmpty()
    val effectiveSourceId = selectedSourceId?.takeIf { id -> availableSources.any { it.id == id } }
        ?: activeTask?.sourceId?.takeIf { id -> availableSources.any { it.id == id } }
        ?: availableSources.firstOrNull()?.id

    LaunchedEffect(activeTask?.id, activeTask?.sourceId, availableSources) {
        val taskSourceId = activeTask?.sourceId
        if (taskSourceId != null && availableSources.any { it.id == taskSourceId }) {
            selectedSourceId = taskSourceId
        }
    }

    LaunchedEffect(activeTask?.version, currentVersion) {
        val targetVersion = activeTask?.version ?: return@LaunchedEffect
        if (activeTask.phase == UpdateDownloadPhase.Complete) return@LaunchedEffect
        try {
            val fresh = checker.checkForUpdate(currentVersion)
            if (fresh != null && fresh.latestVersionName == targetVersion) {
                recoveredNotice = fresh
                onNoticeChange(fresh)
                withContext(Dispatchers.IO) { installer.saveNotice(fresh) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep cached notice if the background refresh fails.
        }
    }

    suspend fun startDownload(
        release: AppUpdateNotice,
        source: AppUpdateDownloadSource,
        replaceStalled: UpdateDownload? = null,
        forceReplace: Boolean = false,
    ): UpdateDownload? {
        val asset = release.apkAsset ?: return null
        val next = withContext(Dispatchers.IO) {
            installer.saveNotice(release)
            installer.enqueue(
                currentVersion = currentVersion,
                version = release.latestVersionName,
                asset = asset.copy(downloadUrl = source.downloadUrl),
                replaceStalled = replaceStalled,
                sourceId = source.id,
                forceReplace = forceReplace,
            )
        }
        selectedSourceId = source.id
        stalled = false
        task = next
        refresh++
        return next
    }

    LaunchedEffect(fallbackTask?.id, fallbackAsset) {
        if (fallbackTask == null || fallbackAsset == null || fallbackAttemptedFor == fallbackTask.id || starting) {
            return@LaunchedEffect
        }
        fallbackAttemptedFor = fallbackTask.id
        switchingSource = true
        try {
            val nextSource = fallbackAsset.nextSourceAfter(fallbackTask.sourceId)
            if (nextSource != null) {
                startDownload(
                    release = matchingNotice,
                    source = nextSource,
                    replaceStalled = fallbackTask,
                )
                return@LaunchedEffect
            }
            val url = checker.fetchAlternateDownloadUrl(fallbackAsset) ?: return@LaunchedEffect
            val next = withContext(Dispatchers.IO) {
                installer.enqueue(
                    currentVersion = currentVersion,
                    version = fallbackTask.version,
                    asset = fallbackAsset.copy(downloadUrl = url),
                    replaceStalled = fallbackTask,
                    sourceId = "github_api",
                )
            }
            if (next.id != fallbackTask.id) {
                stalled = false
                task = next
                refresh++
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            StashDebugLogBuffer.record("Update", "Could not switch the APK download source", error)
        } finally {
            switchingSource = false
        }
    }

    val button = when {
        phase == UpdateDownloadPhase.Complete -> R.string.settings_support_update_install_action
        starting -> R.string.settings_support_update_preparing
        checking -> R.string.settings_support_update_checking
        retryTask != null -> R.string.settings_support_update_retry_action
        effectiveNotice?.apkAsset != null -> R.string.settings_support_update_download_button
        effectiveNotice != null -> R.string.settings_support_update_open_action
        else -> R.string.settings_support_update_check_button
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_support_update_check_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_support_installed_version, currentVersion),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (version != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                    Text(
                        stringResource(R.string.settings_support_update_target, version),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    if (matchingNotice != null) {
                        TextButton(onClick = { notes = matchingNotice }) {
                            Text(stringResource(R.string.settings_support_update_changelog_action))
                        }
                    }
                }
            }
            val message = when {
                switchingSource -> R.string.settings_support_update_switching_source
                active && stalled -> R.string.settings_support_update_stalled
                phase == UpdateDownloadPhase.Waiting -> R.string.settings_support_update_waiting_network
                phase == UpdateDownloadPhase.Failed -> R.string.settings_support_update_retry_message
                phase == UpdateDownloadPhase.Complete -> status ?: R.string.settings_support_update_downloaded
                else -> status
            }
            message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
            if (matchingNotice != null && availableSources.size > 1 && phase != UpdateDownloadPhase.Complete) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableSources.forEach { source ->
                        val isSelected = source.id == effectiveSourceId
                        FilterChip(
                            selected = isSelected,
                            enabled = loaded && !checking && !starting && !switchingSource,
                            onClick = {
                                selectedSourceId = source.id
                                if (activeTask != null && (!isSelected || retryTask != null)) {
                                    status = null
                                    starting = true
                                    scope.launch {
                                        try {
                                            startDownload(
                                                release = matchingNotice,
                                                source = source,
                                                forceReplace = true,
                                            )
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            status = R.string.settings_support_update_retry_message
                                        } finally {
                                            starting = false
                                        }
                                    }
                                }
                            },
                            label = { Text(appUpdateDownloadSourceLabel(context, source)) },
                        )
                    }
                }
            }
            if (activeTask != null && active) {
                DownloadProgress(activeTask, speed)
            }
            if (!active || retryTask != null) {
                Button(enabled = loaded && !checking && !starting && !switchingSource, onClick = {
                    status = null
                    if (phase == UpdateDownloadPhase.Complete) {
                        runCatching {
                            if (installer.canRequestPackageInstalls()) {
                                installer.launchInstaller(context, activeTask)
                            } else {
                                installer.openUnknownAppSourcesSettings(context)
                                status = R.string.settings_support_update_install_permission_required
                            }
                        }.onFailure {
                            status = R.string.settings_support_update_install_failed
                            refresh++
                        }
                    } else if (effectiveNotice != null && effectiveNotice.apkAsset == null && retryTask == null) {
                        openSupportUrl(context, effectiveNotice.releaseUrl)
                    } else {
                        val shouldDownload = effectiveNotice?.apkAsset != null || retryTask != null
                        starting = shouldDownload
                        checking = !shouldDownload
                        scope.launch {
                            try {
                                val release = effectiveNotice?.takeIf { it.apkAsset != null }
                                    ?: checker.checkForUpdate(currentVersion)
                                recoveredNotice = release
                                onNoticeChange(release)
                                withContext(Dispatchers.IO) { installer.saveNotice(release) }
                                val asset = release?.apkAsset
                                if (shouldDownload && release != null && asset != null) {
                                    startDownload(
                                        release = release,
                                        source = asset.sourceById(effectiveSourceId),
                                        replaceStalled = retryTask,
                                    )
                                } else if (release == null) {
                                    status = R.string.settings_support_update_up_to_date
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                status = if (shouldDownload) R.string.settings_support_update_retry_message
                                else R.string.settings_support_update_failed
                            } finally {
                                starting = false
                                checking = false
                            }
                        }
                    }
                }) { Text(stringResource(button)) }
            }
        }
    }
    notes?.let { release ->
        AlertDialog(
            onDismissRequest = { notes = null },
            title = { Text(stringResource(R.string.settings_support_update_changelog_title, release.latestVersionName)) },
            text = { Text(release.changelog ?: stringResource(R.string.settings_support_update_changelog_empty)) },
            confirmButton = {
                TextButton(onClick = { notes = null }) { Text(stringResource(R.string.settings_support_update_changelog_close)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadProgress(task: UpdateDownload, speed: Long) {
    val progress = if (task.totalBytes > 0) {
        (task.downloadedBytes.toDouble() / task.totalBytes).coerceIn(0.0, 1.0)
    } else null
    val label = when {
        progress == 1.0 -> stringResource(R.string.settings_support_update_verifying)
        progress != null -> stringResource(R.string.settings_support_update_progress, floor(progress * 100).toInt())
        else -> stringResource(R.string.settings_support_update_downloading)
    }
    val colors = MaterialTheme.colorScheme
    val fill = if (colors.onSurface.luminance() > 0.5f) colors.primary else colors.primaryContainer
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val track = Modifier.widthIn(min = 176.dp).heightIn(min = 44.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f))
            .then(if (progress != null) Modifier.progressSemantics(progress.toFloat()) else Modifier.progressSemantics())
        Box(track.align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            if (progress != null) {
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.toFloat()).background(fill))
                }
            }
            Text(label, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
        val detail = when {
            task.phase == UpdateDownloadPhase.Downloading && speed > 0 && progress != 1.0 ->
                stringResource(R.string.settings_support_update_speed, formatTransferSize(speed))
            progress == null && task.downloadedBytes > 0 -> formatTransferSize(task.downloadedBytes)
            else -> null
        }
        detail?.let { Text(it, modifier = Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall) }
    }
}
