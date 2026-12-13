package gomeng.dev.stashplayer.feature.tv

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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

private const val TV_UPDATE_STALL_TIMEOUT_MS = 15_000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvUpdateScreen(
    currentVersion: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val installer = remember(context.applicationContext) { AppUpdateInstaller(context) }
    val checker = remember { AppUpdateChecker(channel = "tv") }
    val scope = rememberCoroutineScope()
    val primaryFocus = remember { FocusRequester() }

    var notice by remember { mutableStateOf<AppUpdateNotice?>(null) }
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
    var selectedSourceId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { runCatching { primaryFocus.requestFocus() } }
    LaunchedEffect(installer, currentVersion) {
        if (notice == null) {
            notice = withContext(Dispatchers.IO) { installer.savedNotice(currentVersion) }
        }
    }
    BackHandler(onBack = onBack)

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
            stalled = next != null && now - lastProgressAt >= TV_UPDATE_STALL_TIMEOUT_MS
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
            delay(1_000)
        } while (true)
    }

    val activeTask = task
    val version = activeTask?.version ?: notice?.latestVersionName
    val matchingNotice = notice?.takeIf { it.latestVersionName == version }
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
                notice = fresh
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
            StashDebugLogBuffer.record("TvUpdate", "Could not switch the TV APK download source", error)
        } finally {
            switchingSource = false
        }
    }

    val primaryActionRes = when {
        phase == UpdateDownloadPhase.Complete -> {
            if (installer.canRequestPackageInstalls()) R.string.settings_support_update_install_action
            else R.string.tv_update_allow_install
        }
        starting -> R.string.settings_support_update_preparing
        checking -> R.string.settings_support_update_checking
        retryTask != null -> R.string.settings_support_update_retry_action
        notice?.apkAsset != null -> R.string.settings_support_update_download_button
        notice != null -> R.string.settings_support_update_open_action
        else -> R.string.settings_support_update_check_button
    }

    Column(
        Modifier.widthIn(max = 680.dp).padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tv_check_update), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.settings_support_installed_version, currentVersion),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        version?.let { targetVersion ->
            Text(stringResource(R.string.settings_support_update_target, targetVersion), style = MaterialTheme.typography.titleMedium)
        }
        matchingNotice?.changelog?.let { changelog ->
            Text(changelog, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (matchingNotice != null && availableSources.size > 1 && phase != UpdateDownloadPhase.Complete) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                availableSources.forEach { source ->
                    val isSelected = source.id == effectiveSourceId
                    TvButton(
                        label = appUpdateDownloadSourceLabel(context, source),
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
                    )
                }
            }
        }

        val messageRes = when {
            switchingSource -> R.string.settings_support_update_switching_source
            active && stalled -> R.string.settings_support_update_stalled
            phase == UpdateDownloadPhase.Waiting -> R.string.settings_support_update_waiting_network
            phase == UpdateDownloadPhase.Failed -> R.string.settings_support_update_retry_message
            phase == UpdateDownloadPhase.Complete -> status ?: R.string.settings_support_update_downloaded
            else -> status
        }
        messageRes?.let { Text(stringResource(it)) }

        if (activeTask != null && active) {
            val progress = if (activeTask.totalBytes > 0) {
                (activeTask.downloadedBytes.toDouble() / activeTask.totalBytes).coerceIn(0.0, 1.0)
            } else null
            if (progress != null) {
                LinearProgressIndicator(progress = { progress.toFloat() }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            val progressText = when {
                progress == 1.0 -> stringResource(R.string.settings_support_update_verifying)
                progress != null -> stringResource(R.string.settings_support_update_progress, floor(progress * 100).toInt())
                else -> stringResource(R.string.settings_support_update_downloading)
            }
            val speedText = when {
                activeTask.phase == UpdateDownloadPhase.Downloading && speed > 0 && progress != 1.0 ->
                    " · " + stringResource(R.string.settings_support_update_speed, formatTransferSize(speed))
                progress == null && activeTask.downloadedBytes > 0 ->
                    " · " + formatTransferSize(activeTask.downloadedBytes)
                else -> ""
            }
            Text("$progressText$speedText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active || retryTask != null) {
                TvButton(
                    label = stringResource(primaryActionRes),
                    enabled = loaded && !checking && !starting && !switchingSource,
                    modifier = Modifier.focusRequester(primaryFocus),
                    onClick = {
                        status = null
                        if (phase == UpdateDownloadPhase.Complete && activeTask != null) {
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
                        } else if (notice != null && notice?.apkAsset == null && retryTask == null) {
                            notice?.let { openSupportUrl(context, it.releaseUrl) }
                        } else {
                            val shouldDownload = notice?.apkAsset != null || retryTask != null
                            starting = shouldDownload
                            checking = !shouldDownload
                            scope.launch {
                                try {
                                    val release = notice?.takeIf { it.apkAsset != null }
                                        ?: checker.checkForUpdate(currentVersion)
                                    notice = release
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
                    },
                )
            }
            TvButton(stringResource(R.string.tv_back), onClick = onBack)
        }
    }
}
