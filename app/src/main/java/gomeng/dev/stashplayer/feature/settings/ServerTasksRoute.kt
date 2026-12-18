package gomeng.dev.stashplayer.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.debug.StashDebugLogBuffer
import gomeng.dev.stashplayer.core.network.StashBoxConfig
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashIdentifyDefaults
import gomeng.dev.stashplayer.core.network.StashJob
import gomeng.dev.stashplayer.core.network.StashJobStatus
import gomeng.dev.stashplayer.core.network.StashScanOptions
import gomeng.dev.stashplayer.core.network.StashScraperInfo
import gomeng.dev.stashplayer.core.network.StashServerDirectory
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.network.isValidStashScanPath
import gomeng.dev.stashplayer.core.network.resolveIdentifySourceDisplayName
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SelectiveTaskMode {
    Scan,
    Identify,
}

/**
 * Settings screen hosting Stash server job queue, Scan, and Identify actions
 * reusing the server's saved Stash defaults.
 */
@Composable
internal fun ServerTasksContent() {
    val context = LocalContext.current
    val repository = remember(context) { StashSettingsRepository(context) }
    val savedProfile by repository.savedServerProfile.collectAsState(initial = null)
    val runtimeProfile by repository.serverProfile.collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()

    var isSettingsLoading by remember { mutableStateOf(false) }
    var settingsLoaded by remember(runtimeProfile) { mutableStateOf(false) }
    var libraryPaths by remember { mutableStateOf(emptyList<String>()) }
    var scanOptions by remember { mutableStateOf(StashScanOptions()) }
    var stashBoxes by remember { mutableStateOf(emptyList<StashBoxConfig>()) }
    var scrapers by remember { mutableStateOf(emptyList<StashScraperInfo>()) }
    var identifyDefaults by remember { mutableStateOf<StashIdentifyDefaults?>(null) }

    var serverJobs by remember { mutableStateOf(emptyList<StashJob>()) }
    var isJobQueueLoading by remember { mutableStateOf(false) }
    var jobQueueErrorText by remember { mutableStateOf<String?>(null) }
    var jobQueueRefreshKey by remember { mutableIntStateOf(0) }

    var favoritePaths by remember(savedProfile) { mutableStateOf(emptyList<String>()) }
    var favoritesReady by remember(savedProfile) { mutableStateOf(false) }
    var isFavoriteSaving by remember { mutableStateOf(false) }

    var isSubmittingScan by remember(runtimeProfile) { mutableStateOf(false) }
    var isSubmittingIdentify by remember(runtimeProfile) { mutableStateOf(false) }
    var stoppingJobIds by remember { mutableStateOf(emptySet<String>()) }
    var isStoppingAll by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var showScanAllConfirm by remember { mutableStateOf(false) }
    var showIdentifyAllConfirm by remember { mutableStateOf(false) }
    var showStopAllConfirm by remember { mutableStateOf(false) }
    var selectiveMode by remember { mutableStateOf<SelectiveTaskMode?>(null) }
    var selectedPaths by remember { mutableStateOf(emptyList<String>()) }
    var currentDirectory by remember { mutableStateOf<StashServerDirectory?>(null) }
    var isDirectoryLoading by remember { mutableStateOf(false) }
    var directoryErrorText by remember { mutableStateOf<String?>(null) }

    val profileReady = savedProfile != null && (
        runtimeProfile == savedProfile ||
            runtimeProfile == savedProfile?.copy(baseUrl = savedProfile?.normalizedFallbackBaseUrl().orEmpty())
        )
    val serverReady = profileReady && savedProfile?.isConfigured() == true && settingsLoaded && !isSettingsLoading
    val identifyReady = serverReady && identifyDefaults?.sources?.isNotEmpty() == true

    LaunchedEffect(savedProfile) {
        val profile = savedProfile ?: return@LaunchedEffect
        try {
            repository.scanFavorites(profile).collect {
                favoritePaths = it
                favoritesReady = true
            }
        } catch (_: IOException) {
            errorText = context.getString(R.string.settings_scan_favorite_failed)
            favoritesReady = true
        }
    }

    LaunchedEffect(runtimeProfile) {
        settingsLoaded = false
        libraryPaths = emptyList()
        scanOptions = StashScanOptions()
        stashBoxes = emptyList()
        scrapers = emptyList()
        identifyDefaults = null
        selectiveMode = null
        selectedPaths = emptyList()
        currentDirectory = null
        directoryErrorText = null
        statusText = null
        errorText = null
        val activeProfile = runtimeProfile
        if (activeProfile?.isConfigured() != true) {
            isSettingsLoading = false
            return@LaunchedEffect
        }
        isSettingsLoading = true
        val client = StashGraphQlClient(activeProfile)
        runCatching { client.findServerTaskSettings() }
            .onSuccess { settings ->
                libraryPaths = settings.libraryPaths
                scanOptions = settings.scanOptions
                stashBoxes = settings.stashBoxes
                identifyDefaults = settings.identifyDefaults
                settingsLoaded = true
                StashDebugLogBuffer.record("Tasks", "Loaded scanOptions=${settings.scanOptions}")
                scrapers = runCatching { client.listSceneScrapers() }.getOrDefault(emptyList())
            }
            .onFailure {
                StashDebugLogBuffer.record("Tasks", "Stash server task settings load failed", it)
                errorText = it.message ?: context.getString(R.string.settings_server_library_load_failed)
            }
        isSettingsLoading = false
    }

    LaunchedEffect(runtimeProfile, jobQueueRefreshKey) {
        val activeProfile = runtimeProfile
        if (activeProfile?.isConfigured() != true) {
            serverJobs = emptyList()
            jobQueueErrorText = null
            return@LaunchedEffect
        }
        val client = StashGraphQlClient(activeProfile)
        while (true) {
            isJobQueueLoading = serverJobs.isEmpty()
            runCatching { client.findJobQueue() }
                .onSuccess {
                    serverJobs = it
                    jobQueueErrorText = null
                }
                .onFailure {
                    jobQueueErrorText = it.message ?: context.getString(R.string.settings_server_job_queue_failed)
                }
            isJobQueueLoading = false
            delay(2_000)
        }
    }

    fun toggleFavorite(path: String) {
        val profile = savedProfile ?: return
        if (isFavoriteSaving || !favoritesReady || !profileReady) return
        val favorite = path !in favoritePaths
        isFavoriteSaving = true
        coroutineScope.launch {
            try {
                repository.setScanFavorite(profile, path, favorite)
            } catch (_: IOException) {
                errorText = context.getString(R.string.settings_scan_favorite_failed)
            } catch (_: IllegalArgumentException) {
                errorText = context.getString(R.string.settings_scan_invalid_path)
            } finally {
                isFavoriteSaving = false
            }
        }
    }

    fun launchScan(paths: List<String>? = null) {
        if (!serverReady || isSubmittingScan) return
        if (paths != null && (paths.isEmpty() || paths.any { !isValidStashScanPath(it) })) {
            errorText = context.getString(R.string.settings_scan_invalid_path)
            return
        }
        val activeProfile = runtimeProfile ?: return
        isSubmittingScan = true
        statusText = null
        errorText = null
        coroutineScope.launch {
            runCatching {
                val client = StashGraphQlClient(activeProfile)
                val effectiveOptions = runCatching { client.findServerTaskSettings().scanOptions }
                    .getOrNull()
                    ?.also { scanOptions = it }
                    ?: scanOptions
                StashDebugLogBuffer.record(
                    "Tasks",
                    "Submitting metadataScan options=$effectiveOptions paths=${paths?.size ?: 0}",
                )
                client.scanMetadata(effectiveOptions, paths)
            }
                .onSuccess {
                    if (runtimeProfile != activeProfile) return@onSuccess
                    statusText = context.getString(R.string.settings_tasks_scan_started)
                    jobQueueRefreshKey++
                }
                .onFailure {
                    if (runtimeProfile != activeProfile) return@onFailure
                    StashDebugLogBuffer.record("Tasks", "Stash metadata scan failed", it)
                    errorText = it.message ?: context.getString(R.string.settings_server_metadata_scan_failed)
                }
            if (runtimeProfile == activeProfile) isSubmittingScan = false
        }
    }

    fun launchIdentify(paths: List<String>? = null) {
        val defaults = identifyDefaults
        if (!identifyReady || defaults == null || isSubmittingIdentify) return
        if (paths != null && (paths.isEmpty() || paths.any { !isValidStashScanPath(it) })) {
            errorText = context.getString(R.string.settings_scan_invalid_path)
            return
        }
        val activeProfile = runtimeProfile ?: return
        isSubmittingIdentify = true
        statusText = null
        errorText = null
        coroutineScope.launch {
            runCatching { StashGraphQlClient(activeProfile).identifyMetadata(defaults = defaults, paths = paths) }
                .onSuccess {
                    if (runtimeProfile != activeProfile) return@onSuccess
                    statusText = context.getString(R.string.settings_tasks_identify_started)
                    jobQueueRefreshKey++
                }
                .onFailure {
                    if (runtimeProfile != activeProfile) return@onFailure
                    StashDebugLogBuffer.record("Tasks", "Stash metadata identify failed", it)
                    errorText = it.message ?: context.getString(R.string.settings_tasks_identify_failed)
                }
            if (runtimeProfile == activeProfile) isSubmittingIdentify = false
        }
    }

    fun stopSingleJob(jobId: String) {
        val activeProfile = runtimeProfile ?: return
        if (jobId in stoppingJobIds) return
        stoppingJobIds = stoppingJobIds + jobId
        errorText = null
        coroutineScope.launch {
            runCatching { StashGraphQlClient(activeProfile).stopJob(jobId) }
                .onSuccess {
                    statusText = context.getString(R.string.settings_tasks_job_stopped)
                    jobQueueRefreshKey++
                }
                .onFailure {
                    StashDebugLogBuffer.record("Tasks", "Stash stopJob failed", it)
                    errorText = it.message ?: context.getString(R.string.settings_tasks_job_stop_failed)
                }
            stoppingJobIds = stoppingJobIds - jobId
        }
    }

    fun stopAllActiveJobs() {
        val activeProfile = runtimeProfile ?: return
        if (isStoppingAll) return
        isStoppingAll = true
        errorText = null
        coroutineScope.launch {
            runCatching { StashGraphQlClient(activeProfile).stopAllJobs() }
                .onSuccess {
                    statusText = context.getString(R.string.settings_tasks_job_stopped)
                    jobQueueRefreshKey++
                }
                .onFailure {
                    StashDebugLogBuffer.record("Tasks", "Stash stopAllJobs failed", it)
                    errorText = it.message ?: context.getString(R.string.settings_tasks_job_stop_failed)
                }
            isStoppingAll = false
        }
    }

    fun loadDirectory(path: String) {
        if (isDirectoryLoading) return
        val activeProfile = runtimeProfile ?: return
        isDirectoryLoading = true
        directoryErrorText = null
        coroutineScope.launch {
            runCatching { StashGraphQlClient(activeProfile).findDirectory(path) }
                .onSuccess { currentDirectory = it }
                .onFailure {
                    StashDebugLogBuffer.record("Tasks", "Stash directory load failed", it)
                    directoryErrorText = it.message ?: context.getString(R.string.settings_server_directory_load_failed)
                }
            isDirectoryLoading = false
        }
    }

    fun openSelectiveDialog(mode: SelectiveTaskMode) {
        selectedPaths = emptyList()
        currentDirectory = null
        directoryErrorText = null
        selectiveMode = mode
    }

    if (showScanAllConfirm) {
        AlertDialog(
            onDismissRequest = { showScanAllConfirm = false },
            title = { Text(stringResource(R.string.settings_server_metadata_scan_confirm_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showScanAllConfirm = false
                        launchScan()
                    },
                ) { Text(stringResource(R.string.settings_server_metadata_scan_confirm_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showScanAllConfirm = false }) {
                    Text(stringResource(R.string.settings_server_metadata_scan_cancel_button))
                }
            },
        )
    }

    if (showIdentifyAllConfirm) {
        AlertDialog(
            onDismissRequest = { showIdentifyAllConfirm = false },
            title = { Text(stringResource(R.string.settings_tasks_identify_confirm_title)) },
            text = { Text(stringResource(R.string.settings_tasks_identify_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showIdentifyAllConfirm = false
                        launchIdentify()
                    },
                ) { Text(stringResource(R.string.settings_tasks_identify_confirm_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showIdentifyAllConfirm = false }) {
                    Text(stringResource(R.string.settings_server_metadata_scan_cancel_button))
                }
            },
        )
    }

    if (showStopAllConfirm) {
        AlertDialog(
            onDismissRequest = { showStopAllConfirm = false },
            title = { Text(stringResource(R.string.settings_tasks_job_stop_all_confirm_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopAllConfirm = false
                        stopAllActiveJobs()
                    },
                ) { Text(stringResource(R.string.settings_tasks_job_stop_all_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showStopAllConfirm = false }) {
                    Text(stringResource(R.string.settings_server_metadata_scan_cancel_button))
                }
            },
        )
    }

    selectiveMode?.let { mode ->
        SelectiveTaskPathsDialog(
            mode = mode,
            selectedPaths = selectedPaths,
            favoritePaths = favoritePaths,
            favoritesReady = favoritesReady,
            favoriteSaving = isFavoriteSaving,
            libraryPaths = libraryPaths,
            currentDirectory = currentDirectory,
            directoryLoading = isDirectoryLoading,
            directoryErrorText = directoryErrorText,
            onSelectPath = { path -> selectedPaths = (selectedPaths + path).distinct() },
            onRemovePath = { path -> selectedPaths = selectedPaths - path },
            onToggleFavorite = ::toggleFavorite,
            onBrowseDirectory = ::loadDirectory,
            onConfirm = {
                val paths = selectedPaths
                selectiveMode = null
                when (mode) {
                    SelectiveTaskMode.Scan -> launchScan(paths)
                    SelectiveTaskMode.Identify -> launchIdentify(paths)
                }
            },
            onDismiss = { selectiveMode = null },
        )
    }

    if (!profileReady || savedProfile?.isConfigured() != true) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_recommendation_no_stash_server),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    statusText?.let { text ->
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    errorText?.let { text ->
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }

    JobQueueCard(
        jobs = serverJobs,
        loading = isJobQueueLoading,
        errorText = jobQueueErrorText,
        stoppingJobIds = stoppingJobIds,
        stoppingAll = isStoppingAll,
        onStopJob = ::stopSingleJob,
        onRequestStopAll = { showStopAllConfirm = true },
    )

    ScanTaskCard(
        loading = isSettingsLoading,
        settingsLoaded = settingsLoaded,
        scanOptions = scanOptions,
        enabled = serverReady && !isSubmittingScan,
        onScanAll = { showScanAllConfirm = true },
        onScanFolders = { openSelectiveDialog(SelectiveTaskMode.Scan) },
    )

    val builtinAutoTagLabel = stringResource(R.string.settings_tasks_builtin_autotag)
    val identifySourceNames = remember(identifyDefaults, stashBoxes, scrapers, builtinAutoTagLabel) {
        identifyDefaults?.sources.orEmpty().map { entry ->
            resolveIdentifySourceDisplayName(
                source = entry.source,
                stashBoxes = stashBoxes,
                scrapers = scrapers,
                builtinAutoTagLabel = builtinAutoTagLabel,
            )
        }
    }

    IdentifyTaskCard(
        loading = isSettingsLoading,
        settingsLoaded = settingsLoaded,
        sourceNames = identifySourceNames,
        enabled = identifyReady && !isSubmittingIdentify,
        onIdentifyAll = { showIdentifyAllConfirm = true },
        onIdentifyFolders = { openSelectiveDialog(SelectiveTaskMode.Identify) },
    )

    if (favoritePaths.isNotEmpty()) {
        FavoriteTaskPathsCard(
            paths = favoritePaths,
            scanEnabled = serverReady && !isSubmittingScan,
            identifyEnabled = identifyReady && !isSubmittingIdentify,
            favoriteSaving = isFavoriteSaving,
            onScan = { launchScan(listOf(it)) },
            onIdentify = { launchIdentify(listOf(it)) },
            onRemove = ::toggleFavorite,
        )
    }
}

@Composable
private fun JobQueueCard(
    jobs: List<StashJob>,
    loading: Boolean,
    errorText: String?,
    stoppingJobIds: Set<String>,
    stoppingAll: Boolean,
    onStopJob: (String) -> Unit,
    onRequestStopAll: () -> Unit,
) {
    val activeJobCount = jobs.count {
        it.status == StashJobStatus.Ready || it.status == StashJobStatus.Running
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_server_job_queue_title), style = MaterialTheme.typography.titleMedium)
                if (activeJobCount >= 2) {
                    TextButton(onClick = onRequestStopAll, enabled = !stoppingAll) {
                        Text(stringResource(R.string.settings_tasks_job_stop_all_button))
                    }
                }
            }
            when {
                loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                jobs.isEmpty() -> Text(
                    stringResource(R.string.settings_server_job_queue_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> jobs.forEach { job ->
                    ServerTaskJobRow(
                        job = job,
                        canStop = job.status == StashJobStatus.Ready || job.status == StashJobStatus.Running,
                        stopping = job.id in stoppingJobIds,
                        onStop = { onStopJob(job.id) },
                    )
                }
            }
            errorText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ServerTaskJobRow(
    job: StashJob,
    canStop: Boolean,
    stopping: Boolean,
    onStop: () -> Unit,
) {
    val statusRes = when (job.status) {
        StashJobStatus.Ready -> R.string.settings_server_job_status_ready
        StashJobStatus.Running -> R.string.settings_server_job_status_running
        StashJobStatus.Stopping -> R.string.settings_server_job_status_stopping
        StashJobStatus.Finished -> R.string.settings_server_job_status_finished
        StashJobStatus.Failed -> R.string.settings_server_job_status_failed
        StashJobStatus.Cancelled -> R.string.settings_server_job_status_cancelled
        StashJobStatus.Missing -> R.string.settings_server_job_status_unknown
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(job.description, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(statusRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canStop) {
                TextButton(onClick = onStop, enabled = !stopping) {
                    Text(stringResource(R.string.settings_tasks_job_stop_button))
                }
            }
        }
        job.progress?.let { progress ->
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.settings_server_job_progress, (progress * 100).roundToInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        job.subTasks.firstOrNull()?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        job.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanTaskCard(
    loading: Boolean,
    settingsLoaded: Boolean,
    scanOptions: StashScanOptions,
    enabled: Boolean,
    onScanAll: () -> Unit,
    onScanFolders: () -> Unit,
) {
    val activeOptionLabels = listOfNotNull(
        R.string.settings_server_scan_generate_covers.takeIf { scanOptions.scanGenerateCovers },
        R.string.settings_server_scan_generate_previews.takeIf { scanOptions.scanGeneratePreviews },
        R.string.settings_server_scan_generate_image_previews.takeIf {
            scanOptions.scanGeneratePreviews && scanOptions.scanGenerateImagePreviews
        },
        R.string.settings_server_scan_generate_sprites.takeIf { scanOptions.scanGenerateSprites },
        R.string.settings_server_scan_generate_video_phashes.takeIf { scanOptions.scanGeneratePhashes },
        R.string.settings_server_scan_generate_thumbnails.takeIf { scanOptions.scanGenerateThumbnails },
        R.string.settings_server_scan_generate_image_phashes.takeIf { scanOptions.scanGenerateImagePhashes },
        R.string.settings_server_scan_generate_clip_previews.takeIf { scanOptions.scanGenerateClipPreviews },
        R.string.settings_server_scan_force_rescan.takeIf { scanOptions.rescan },
    ).map { stringResource(it) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_tasks_scan_title), style = MaterialTheme.typography.titleMedium)
            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (settingsLoaded && activeOptionLabels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    activeOptionLabels.forEach { label ->
                        SuggestionChip(onClick = {}, enabled = false, label = { Text(label) })
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onScanAll,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.settings_tasks_scan_all_button))
                }
                OutlinedButton(
                    onClick = onScanFolders,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.settings_tasks_scan_paths_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentifyTaskCard(
    loading: Boolean,
    settingsLoaded: Boolean,
    sourceNames: List<String>,
    enabled: Boolean,
    onIdentifyAll: () -> Unit,
    onIdentifyFolders: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_tasks_identify_title), style = MaterialTheme.typography.titleMedium)
            when {
                loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                settingsLoaded && sourceNames.isEmpty() -> Text(
                    stringResource(R.string.settings_tasks_identify_no_defaults),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sourceNames.isNotEmpty() -> FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sourceNames.forEach { name ->
                        SuggestionChip(onClick = {}, enabled = false, label = { Text(name) })
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onIdentifyAll,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.settings_tasks_identify_all_button))
                }
                OutlinedButton(
                    onClick = onIdentifyFolders,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.settings_tasks_identify_paths_button))
                }
            }
        }
    }
}

@Composable
private fun FavoriteTaskPathsCard(
    paths: List<String>,
    scanEnabled: Boolean,
    identifyEnabled: Boolean,
    favoriteSaving: Boolean,
    onScan: (String) -> Unit,
    onIdentify: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.settings_tasks_favorites_title), style = MaterialTheme.typography.titleMedium)
            paths.forEach { path ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(path, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onScan(path) }, enabled = scanEnabled) {
                            Text(stringResource(R.string.settings_tasks_favorite_scan))
                        }
                        OutlinedButton(onClick = { onIdentify(path) }, enabled = identifyEnabled) {
                            Text(stringResource(R.string.settings_tasks_favorite_identify))
                        }
                        TextButton(onClick = { onRemove(path) }, enabled = !favoriteSaving) {
                            Text(stringResource(R.string.settings_scan_unfavorite))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectiveTaskPathsDialog(
    mode: SelectiveTaskMode,
    selectedPaths: List<String>,
    favoritePaths: List<String>,
    favoritesReady: Boolean,
    favoriteSaving: Boolean,
    libraryPaths: List<String>,
    currentDirectory: StashServerDirectory?,
    directoryLoading: Boolean,
    directoryErrorText: String?,
    onSelectPath: (String) -> Unit,
    onRemovePath: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onBrowseDirectory: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val titleRes = when (mode) {
        SelectiveTaskMode.Scan -> R.string.settings_server_selective_scan_title
        SelectiveTaskMode.Identify -> R.string.settings_tasks_selective_identify_title
    }
    val confirmRes = when (mode) {
        SelectiveTaskMode.Scan -> R.string.settings_server_metadata_scan_confirm_button
        SelectiveTaskMode.Identify -> R.string.settings_tasks_identify_confirm_button
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectedPaths.isNotEmpty()) {
                    Text(stringResource(R.string.settings_server_selected_scan_paths), style = MaterialTheme.typography.titleSmall)
                    selectedPaths.forEach { path ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(path, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { onRemovePath(path) }) {
                                Text(stringResource(R.string.settings_server_remove_scan_path))
                            }
                            TextButton(onClick = { onToggleFavorite(path) }, enabled = favoritesReady && !favoriteSaving) {
                                TaskFavoriteLabel(path in favoritePaths)
                            }
                        }
                    }
                }
                if (currentDirectory == null) {
                    Text(stringResource(R.string.settings_server_scan_library_roots), style = MaterialTheme.typography.titleSmall)
                    if (libraryPaths.isEmpty()) {
                        Text(stringResource(R.string.settings_server_scan_no_library_paths))
                    } else {
                        libraryPaths.forEach { path ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(path, style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onToggleFavorite(path) }, enabled = favoritesReady && !favoriteSaving) {
                                    TaskFavoriteLabel(path in favoritePaths)
                                }
                                TextButton(
                                    onClick = { onBrowseDirectory(path) },
                                    enabled = !directoryLoading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.settings_server_browse_scan_path))
                                }
                                TextButton(
                                    onClick = { onSelectPath(path) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.settings_server_add_scan_path))
                                }
                            }
                        }
                    }
                } else {
                    Text(currentDirectory.path, style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { onToggleFavorite(currentDirectory.path) }, enabled = favoritesReady && !favoriteSaving) {
                        TaskFavoriteLabel(currentDirectory.path in favoritePaths)
                    }
                    currentDirectory.parent?.let { parent ->
                        TextButton(
                            onClick = { onBrowseDirectory(parent) },
                            enabled = !directoryLoading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.settings_server_parent_directory))
                        }
                    }
                    TextButton(
                        onClick = { onSelectPath(currentDirectory.path) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.settings_server_add_scan_path))
                    }
                    currentDirectory.directories.forEach { path ->
                        TextButton(
                            onClick = { onBrowseDirectory(path) },
                            enabled = !directoryLoading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(path, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (directoryLoading) Text(stringResource(R.string.settings_server_directory_loading))
                directoryErrorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = selectedPaths.isNotEmpty() && !directoryLoading,
            ) {
                Text(stringResource(confirmRes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_server_metadata_scan_cancel_button))
            }
        },
    )
}

@Composable
private fun TaskFavoriteLabel(favorite: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (favorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, contentDescription = null)
        Text(stringResource(if (favorite) R.string.settings_scan_unfavorite else R.string.settings_scan_favorite))
    }
}
