package gomeng.dev.stashplayer.app.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import gomeng.dev.stashplayer.core.ui.components.ScenePreviewHost
import gomeng.dev.stashplayer.core.ui.components.openSupportUrl
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.local.StashLocalLibraryRepository
import gomeng.dev.stashplayer.core.local.applyLocalFavoriteFilter
import gomeng.dev.stashplayer.core.model.GalleryImageModel
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.debug.StashDebugLogBuffer
import gomeng.dev.stashplayer.core.player.PlayerPlaybackQueue
import gomeng.dev.stashplayer.core.player.PlayerPlaybackQueueContinuation
import gomeng.dev.stashplayer.core.player.PlayerPresentationMode
import gomeng.dev.stashplayer.core.player.appendLoadedResultPlaybackQueue
import gomeng.dev.stashplayer.core.player.afterLoadedPage
import gomeng.dev.stashplayer.core.player.handOffHomeResumePlaybackQueue
import gomeng.dev.stashplayer.core.player.handOffLoadedResultPlaybackQueue
import gomeng.dev.stashplayer.core.player.shouldApplyPlayerShuffle
import gomeng.dev.stashplayer.core.player.shouldLoadMorePlayerPlaylistItems
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.AppUpdateChecker
import gomeng.dev.stashplayer.core.network.AppUpdateNotice
import gomeng.dev.stashplayer.core.network.StashLoginClient
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.localStorageScope
import gomeng.dev.stashplayer.core.network.passwordSessionStartupRefreshKey
import gomeng.dev.stashplayer.core.network.shouldRefreshPasswordSessionOnStartup
import gomeng.dev.stashplayer.core.player.PlaybackOrientationMode
import gomeng.dev.stashplayer.core.ui.theme.StashUiScale
import gomeng.dev.stashplayer.core.ui.theme.StashUiScaleProvider
import gomeng.dev.stashplayer.feature.gallery.GalleryDetailRoute
import gomeng.dev.stashplayer.feature.gallery.GalleryPhotoViewerOverlay
import gomeng.dev.stashplayer.feature.gallery.GalleryRoute
import gomeng.dev.stashplayer.feature.studios.StudiosRoute
import gomeng.dev.stashplayer.feature.studios.StudioDetailRoute
import gomeng.dev.stashplayer.feature.studios.StudioMutationCoordinator
import gomeng.dev.stashplayer.feature.performers.PerformersRoute
import gomeng.dev.stashplayer.feature.performers.PerformerDetailRoute
import gomeng.dev.stashplayer.feature.performers.PerformerMutationCoordinator
import gomeng.dev.stashplayer.feature.home.HomeRoute
import gomeng.dev.stashplayer.feature.player.PlayerRoute
import gomeng.dev.stashplayer.feature.queue.QueueRoute
import gomeng.dev.stashplayer.feature.explore.ExploreRoute
import gomeng.dev.stashplayer.feature.shorts.ShortsRoute
import gomeng.dev.stashplayer.feature.settings.SettingsDestinations
import gomeng.dev.stashplayer.feature.settings.SettingsDetailRoute
import gomeng.dev.stashplayer.feature.settings.SettingsRoute
import gomeng.dev.stashplayer.feature.settings.SettingsSection
import gomeng.dev.stashplayer.feature.settings.BottomNavigationEditorRoute
import gomeng.dev.stashplayer.feature.setup.ServerSetupRoute
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

private const val SAVED_QUEUE_ID_KEY = "savedQueueId"
private const val SAVED_QUEUE_POSITION_KEY = "savedQueuePosition"

private enum class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
) {
    Home("home", topLevelDestinationLabelResource("home"), Icons.Outlined.Home),
    Explore("browse", topLevelDestinationLabelResource("browse"), Icons.Outlined.VideoLibrary),
    Shorts("shorts", topLevelDestinationLabelResource("shorts"), Icons.Outlined.PlayCircle),
    Gallery("gallery", topLevelDestinationLabelResource("gallery"), Icons.Outlined.PhotoLibrary),
    Queue("queue", topLevelDestinationLabelResource("queue"), Icons.AutoMirrored.Outlined.PlaylistPlay),
    Performers("performers", topLevelDestinationLabelResource("performers"), Icons.Outlined.PersonOutline),
    Studios("studios", topLevelDestinationLabelResource("studios"), Icons.Outlined.Videocam),
    Settings("settings", topLevelDestinationLabelResource("settings"), Icons.Outlined.Settings),
}

private fun NavigationFeature.destination(): TopLevelDestination = when (this) {
    NavigationFeature.Explore -> TopLevelDestination.Explore
    NavigationFeature.Shorts -> TopLevelDestination.Shorts
    NavigationFeature.Gallery -> TopLevelDestination.Gallery
    NavigationFeature.Queue -> TopLevelDestination.Queue
    NavigationFeature.Performers -> TopLevelDestination.Performers
    NavigationFeature.Studios -> TopLevelDestination.Studios
}

@Composable
private fun TopLevelPlaceholder(destination: TopLevelDestination) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(destination.icon, contentDescription = null, modifier = Modifier.size(56.dp))
        Text(stringResource(destination.labelRes), style = MaterialTheme.typography.headlineMedium)
        val (title, description) = when (destination) {
            TopLevelDestination.Performers -> R.string.navigation_performers_placeholder_title to R.string.navigation_performers_placeholder_description
            TopLevelDestination.Studios -> R.string.navigation_studios_placeholder_title to R.string.navigation_studios_placeholder_description
            else -> return@Column
        }
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(description), style = MaterialTheme.typography.bodyMedium)
    }
}

private data class LoadedServerProfile(val profile: StashServerProfile?)

private data class ActiveGalleryPhotoViewer(
    val initialIndex: Int,
    val images: List<GalleryImageModel>,
)

@Composable
private fun TopLevelDestinationIcon(
    destination: TopLevelDestination,
    label: String,
    showBadge: Boolean,
) {
    if (showBadge) {
        BadgedBox(badge = { Badge() }) {
            androidx.compose.material3.Icon(destination.icon, contentDescription = label)
        }
    } else {
        androidx.compose.material3.Icon(destination.icon, contentDescription = label)
    }
}

@Composable
fun StashNavHost(
    isFoldLikeLayout: Boolean,
    uiScale: StashUiScale = StashUiScale.default,
) {
    val context = LocalContext.current
    val settingsRepository = remember(context) { StashSettingsRepository(context) }
    val localRepository = remember(context) { StashLocalLibraryRepository(context) }
    val loadedProfile by produceState<LoadedServerProfile?>(initialValue = null, settingsRepository) {
        settingsRepository.savedServerProfile.collect { profile -> value = LoadedServerProfile(profile) }
    }
    val navigationFeatures by settingsRepository.bottomNavigationFeatures.collectAsState(initial = null)
    val savedProfile = loadedProfile?.profile
    if (loadedProfile == null || navigationFeatures == null) return
    val loadedRuntimeProfile by produceState<LoadedServerProfile?>(initialValue = null, settingsRepository) {
        settingsRepository.serverProfile.collect { profile -> value = LoadedServerProfile(profile) }
    }
    val runtimeProfile = loadedRuntimeProfile?.profile
    val latestRuntimeProfile by rememberUpdatedState(runtimeProfile)
    val performerMutationScope = rememberCoroutineScope()
    val studioMutations = remember(runtimeProfile) {
        runtimeProfile?.let { StudioMutationCoordinator(it, performerMutationScope) }
    }
    val performerMutations = remember(runtimeProfile) {
        runtimeProfile?.let { PerformerMutationCoordinator(it, performerMutationScope) }
    }
    val playbackOrientationMode by settingsRepository.playbackOrientationMode.collectAsState(
        initial = StashSettingsRepository.DEFAULT_PLAYBACK_ORIENTATION_MODE,
    )
    val favoriteSceneIds by localRepository.favoriteSceneIds.collectAsState(initial = emptySet())
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val updateChecker = remember { AppUpdateChecker() }
    val topLevelDestinations = listOf(TopLevelDestination.Home) +
        navigationFeatures.orEmpty().map { it.destination() } + TopLevelDestination.Settings
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route
    var playbackQueue by remember { mutableStateOf(PlayerPlaybackQueue.Empty) }
    var playbackQueueRestored by remember { mutableStateOf(false) }
    var playbackQueueContinuation by remember { mutableStateOf<PlayerPlaybackQueueContinuation?>(null) }
    var playerOrientationOverride by remember { mutableStateOf<AppOrientationRequest?>(null) }
    var playerPresentationMode by remember { mutableStateOf(PlayerPresentationMode.WatchPage) }
    var playerLandscapeAutoFullscreen by remember { mutableStateOf(false) }
    var playerPlaybackSpeed by remember { mutableFloatStateOf(1f) }
    var refreshedPasswordSessionKey by remember { mutableStateOf<String?>(null) }
    var availableUpdateNotice by remember { mutableStateOf<AppUpdateNotice?>(null) }
    var updateChangelogNotice by remember { mutableStateOf<AppUpdateNotice?>(null) }
    var activeGalleryPhotoViewer by remember { mutableStateOf<ActiveGalleryPhotoViewer?>(null) }
    val navigationChromePolicy = stashNavigationChromeVisualPolicy()
    val activeUiScale = if (isPlayerRoute(currentRoute)) StashUiScale.Default else uiScale
    val activity = remember(context) { context.findActivity() }
    AppOrientationEffect(
        activity = activity,
        request = resolveAppOrientationRequest(
            isFoldLikeLayout = isFoldLikeLayout,
            route = currentRoute,
            playerPresentationMode = playerPresentationMode,
            playbackOrientationMode = playbackOrientationMode,
            playerOrientationOverride = playerOrientationOverride,
        ),
    )

    LaunchedEffect(currentRoute) {
        if (!isPlayerRoute(currentRoute)) playerOrientationOverride = null
    }

    LaunchedEffect(Unit) {
        val restoredQueue = runCatching { localRepository.persistedPlaybackQueue.first() }.getOrNull()
        if (!playbackQueueRestored) {
            playbackQueue = restoredQueue ?: PlayerPlaybackQueue.Empty
            playbackQueueRestored = true
        }
    }

    LaunchedEffect(playbackQueue, playbackQueueRestored) {
        if (playbackQueueRestored) localRepository.savePlaybackQueue(playbackQueue)
    }

    fun updatePlaybackQueue(queue: PlayerPlaybackQueue) {
        playbackQueueRestored = true
        playbackQueue = queue
    }

    LaunchedEffect(savedProfile, currentRoute) {
        if (shouldRedirectSetupWithSavedProfile(savedProfile != null, currentRoute)) {
            navController.navigate(TopLevelDestination.Home.route) {
                popUpTo(SetupRoute) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(savedProfile) {
        val profile = savedProfile ?: return@LaunchedEffect
        if (!shouldRefreshPasswordSessionOnStartup(profile)) return@LaunchedEffect
        val refreshKey = passwordSessionStartupRefreshKey(profile)
        if (refreshedPasswordSessionKey == refreshKey) return@LaunchedEffect
        refreshedPasswordSessionKey = refreshKey
        runCatching {
            StashLoginClient().loginWithPassword(
                baseUrl = profile.baseUrl,
                username = profile.username,
                password = profile.password,
            )
        }.onSuccess { login ->
            settingsRepository.saveServerProfile(profile.copy(sessionCookie = login.sessionCookie))
        }.onFailure { throwable ->
            StashDebugLogBuffer.record("Navigation", "Password session refresh failed", throwable)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { updateChecker.checkForUpdate(currentAppVersionName(context)) }
            .onSuccess { notice ->
                if (notice != null) {
                    availableUpdateNotice = notice
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.settings_support_update_available_snackbar,
                            notice.latestVersionName,
                        ),
                        actionLabel = context.getString(R.string.settings_support_update_changelog_action),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        updateChangelogNotice = notice
                    }
                }
            }
            .onFailure { throwable ->
                StashDebugLogBuffer.record("Navigation", "App update check failed", throwable)
            }
    }

    fun openQueuedPlayback(
        queue: PlayerPlaybackQueue,
        sceneId: String,
        continuation: PlayerPlaybackQueueContinuation? = null,
    ) {
        updatePlaybackQueue(queue)
        val presentation = resolvePlayerPresentationLaunchStateForOpenedScene(
            openedFromActivePlayer = isPlayerRoute(currentRoute),
            currentMode = playerPresentationMode,
            currentLandscapeAutoFullscreen = playerLandscapeAutoFullscreen,
        )
        playerPresentationMode = presentation.mode
        playerLandscapeAutoFullscreen = presentation.landscapeAutoFullscreen
        playbackQueueContinuation = continuation
        navController.navigate(playerRouteForScene(sceneId))
    }

    fun openPlaybackQueueScene(
        sceneId: String,
        scenes: List<SceneCardModel>,
        randomShuffle: Boolean = false,
        continuation: PlayerPlaybackQueueContinuation? = null,
        resumeExisting: Boolean = false,
    ) {
        val nextQueue = if (resumeExisting) {
            handOffHomeResumePlaybackQueue(playbackQueue, scenes, sceneId)
        } else {
            handOffLoadedResultPlaybackQueue(
                currentQueue = playbackQueue,
                scenes = scenes,
                selectedSceneId = sceneId,
                randomShuffle = shouldApplyPlayerShuffle(randomShuffle, continuation),
            )
        }
        openQueuedPlayback(nextQueue, sceneId, continuation)
    }

    suspend fun saveQueueCopy(queue: PlayerPlaybackQueue, positionMs: Long): Boolean {
        val profile = savedProfile ?: throw IOException()
        return localRepository.savePlaybackQueueCopy(profile, queue, positionMs)
    }

    suspend fun ensurePlaylistTrailingItems(sceneId: String, minimumTrailingCount: Int) {
        val activeProfile = runtimeProfile ?: return
        var continuation = playbackQueueContinuation ?: return
        if (continuation is PlayerPlaybackQueueContinuation.Performer && continuation.profile != activeProfile) return
        if (continuation is PlayerPlaybackQueueContinuation.Studio && continuation.profile != activeProfile) return
        var queue = playbackQueue.withCurrent(sceneId)
        if (
            !shouldLoadMorePlayerPlaylistItems(
                queue = queue,
                currentSceneId = sceneId,
                minimumTrailingCount = minimumTrailingCount,
                hasMore = continuation.hasMore,
            )
        ) {
            return
        }

        val client = StashGraphQlClient(activeProfile)
        while (
            shouldLoadMorePlayerPlaylistItems(
                queue = queue,
                currentSceneId = sceneId,
                minimumTrailingCount = minimumTrailingCount,
                hasMore = continuation.hasMore,
            )
        ) {
            val pageToLoad = continuation.nextPage
            val result = runCatching {
                when (val activeContinuation = continuation) {
                    is PlayerPlaybackQueueContinuation.Browse -> client.findSceneCardsPage(
                        perPage = activeContinuation.pageSize,
                        page = pageToLoad,
                        sort = activeContinuation.sort,
                        direction = activeContinuation.direction,
                        videoFilter = activeContinuation.videoFilter,
                    )
                    is PlayerPlaybackQueueContinuation.Explore -> client.findSceneCardsPage(
                        perPage = activeContinuation.pageSize,
                        page = pageToLoad,
                        query = activeContinuation.query,
                        sort = activeContinuation.sort,
                        direction = activeContinuation.direction,
                        videoFilter = activeContinuation.videoFilter,
                    )
                    is PlayerPlaybackQueueContinuation.Studio -> client.findSceneCardsPage(
                        perPage = activeContinuation.pageSize,
                        page = pageToLoad,
                        query = activeContinuation.query,
                        sort = activeContinuation.sort,
                        direction = activeContinuation.direction,
                        videoFilter = activeContinuation.videoFilter,
                        studioId = activeContinuation.studioId,
                        includeStudioChildren = activeContinuation.includeChildren,
                    )
                    is PlayerPlaybackQueueContinuation.Performer -> client.findSceneCardsPage(
                        perPage = activeContinuation.pageSize,
                        page = pageToLoad,
                        query = activeContinuation.query,
                        sort = activeContinuation.sort,
                        direction = activeContinuation.direction,
                        videoFilter = activeContinuation.videoFilter,
                        performerId = activeContinuation.performerId,
                    )
                }
            }.getOrNull() ?: break
            if (latestRuntimeProfile != activeProfile || playbackQueueContinuation != continuation) break
            val scenes = result.scenes.applyLocalFavoriteFilter(
                continuation.videoFilterState().localFavoriteOnly,
                favoriteSceneIds,
            )
            continuation = continuation.afterLoadedPage(pageToLoad, result.totalCount)
            if (result.scenes.isEmpty() && continuation is PlayerPlaybackQueueContinuation.Performer) {
                continuation = continuation.copy(hasMore = false)
            }
            if (result.scenes.isEmpty() && continuation is PlayerPlaybackQueueContinuation.Studio) {
                continuation = continuation.copy(hasMore = false)
            }
            queue = appendLoadedResultPlaybackQueue(queue, scenes)
            updatePlaybackQueue(queue)
            playbackQueueContinuation = continuation
        }
    }

    fun navigateTopLevel(destination: TopLevelDestination) {
        val statePolicy = resolveTopLevelNavigationStatePolicy(destination.route)
        navController.navigate(destination.route) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = statePolicy.saveState
            }
            launchSingleTop = true
            restoreState = statePolicy.restoreState
        }
    }

    fun replaceCurrentPlayerScene(sceneId: String) {
        val savedQueueId = navController.currentBackStackEntry?.savedStateHandle?.get<String>(SAVED_QUEUE_ID_KEY)
        val presentation = resolvePlayerPresentationLaunchStateForOpenedScene(
            openedFromActivePlayer = true,
            currentMode = playerPresentationMode,
            currentLandscapeAutoFullscreen = playerLandscapeAutoFullscreen,
        )
        playerPresentationMode = presentation.mode
        playerLandscapeAutoFullscreen = presentation.landscapeAutoFullscreen
        navController.navigate(playerRouteForScene(sceneId)) {
            popUpTo("player/{sceneId}") { inclusive = true }
            launchSingleTop = true
        }
        navController.currentBackStackEntry?.savedStateHandle?.set(SAVED_QUEUE_ID_KEY, savedQueueId)
    }

    fun exitPlayer() {
        if (!navController.popBackStack()) {
            navController.navigate(TopLevelDestination.Home.route) {
                popUpTo(navController.graph.startDestinationId) {
                    inclusive = true
                }
                launchSingleTop = true
            }
        }
    }

    StashUiScaleProvider(uiScale = activeUiScale) {
        updateChangelogNotice?.let { notice ->
            AppUpdateChangelogDialog(
                notice = notice,
                onOpenRelease = {
                    updateChangelogNotice = null
                    openExternalUrl(context, notice.releaseUrl)
                },
                onDismiss = { updateChangelogNotice = null },
            )
        }
        ScenePreviewHost(navBackStackEntry, runtimeProfile, activeGalleryPhotoViewer == null && updateChangelogNotice == null) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (shouldShowBottomNavigation(currentRoute, isFoldLikeLayout)) {
                        val navigationDividerColor = navigationChromePolicy.dividerRole.toNavigationChromeColor()
                            .copy(alpha = navigationChromePolicy.dividerAlpha)
                        val navigationContainerColor = navigationChromePolicy.containerRole.toNavigationChromeColor()
                            .copy(alpha = navigationChromePolicy.containerAlpha)
                        NavigationBar(
                            modifier = Modifier
                                .drawBehind {
                                    drawLine(
                                        color = navigationDividerColor,
                                        start = Offset.Zero,
                                        end = Offset(size.width, 0f),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                },
                            containerColor = navigationContainerColor,
                            tonalElevation = 0.dp,
                            windowInsets = NavigationBarDefaults.windowInsets,
                        ) {
                            topLevelDestinations.forEach { destination ->
                                val destinationLabel = stringResource(destination.labelRes)
                                NavigationBarItem(
                                    selected = isTopLevelDestinationSelected(currentRoute, currentDestination?.hierarchy?.map { it.route }, destination),
                                    onClick = {
                                        navigateTopLevel(destination)
                                    },
                                    icon = {
                                        TopLevelDestinationIcon(
                                            destination = destination,
                                            label = destinationLabel,
                                            showBadge = destination == TopLevelDestination.Settings &&
                                                availableUpdateNotice != null,
                                        )
                                    },
                                    colors = navigationChromePolicy.navigationBarItemColors(),
                                    label = {
                                        Text(
                                            destinationLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                },
            ) { paddingValues ->
            androidx.compose.foundation.layout.Row {
                val navHostModifier = if (shouldApplyScaffoldChromePadding(currentRoute)) {
                    Modifier.weight(1f).padding(paddingValues)
                } else {
                    Modifier.weight(1f)
                }
                if (shouldShowNavigationRail(currentRoute, isFoldLikeLayout)) {
                    NavigationRail(
                        containerColor = navigationChromePolicy.containerRole.toNavigationChromeColor()
                            .copy(alpha = navigationChromePolicy.containerAlpha),
                    ) {
                        topLevelDestinations.forEach { destination ->
                            val destinationLabel = stringResource(destination.labelRes)
                            NavigationRailItem(
                                selected = isTopLevelDestinationSelected(currentRoute, currentDestination?.hierarchy?.map { it.route }, destination),
                                onClick = {
                                    navigateTopLevel(destination)
                                },
                                icon = {
                                    TopLevelDestinationIcon(
                                        destination = destination,
                                        label = destinationLabel,
                                        showBadge = destination == TopLevelDestination.Settings &&
                                            availableUpdateNotice != null,
                                    )
                                },
                                colors = navigationChromePolicy.navigationRailItemColors(),
                                label = { Text(destinationLabel) },
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = resolveStashStartDestination(savedProfile != null),
                    modifier = navHostModifier,
                ) {
                    composable(SetupRoute) {
                        ServerSetupRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            onContinue = {
                                navController.navigate(TopLevelDestination.Home.route) {
                                    popUpTo(SetupRoute) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable(SetupResetRoute) {
                        ServerSetupRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            onContinue = {
                                navController.navigate(TopLevelDestination.Home.route) {
                                    popUpTo(SetupResetRoute) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable(TopLevelDestination.Home.route) {
                        if (loadedRuntimeProfile != null) HomeRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            profile = runtimeProfile,
                            onOpenScene = { sceneId, scenes, randomShuffle ->
                                openPlaybackQueueScene(
                                    sceneId = sceneId,
                                    scenes = scenes,
                                    randomShuffle = randomShuffle,
                                )
                            },
                            onResumeScene = { sceneId, scenes ->
                                openPlaybackQueueScene(
                                    sceneId = sceneId,
                                    scenes = scenes,
                                    resumeExisting = true,
                                )
                            },
                            onOpenSettings = { navigateTopLevel(TopLevelDestination.Settings) },
                            onOpenQueue = { navigateTopLevel(TopLevelDestination.Queue) },
                            onOpenFavorites = { navigateTopLevel(TopLevelDestination.Queue) },
                            onOpenExplore = { navigateTopLevel(TopLevelDestination.Explore) },
                            onOpenShorts = { navigateTopLevel(TopLevelDestination.Shorts) },
                            onOpenRecentReleases = { navController.navigate(TopLevelDestination.Explore.route + "/recent") },
                            onOpenRecentStudios = { navController.navigate(TopLevelDestination.Studios.route + "/recent") },
                            onOpenRecentPerformers = { navController.navigate(TopLevelDestination.Performers.route + "/recent") },
                            onOpenStudio = { id -> navController.navigate("studio/${Uri.encode(id)}/profile") },
                            onOpenPerformer = { id -> navController.navigate("performer/${Uri.encode(id)}/profile") },
                        )
                    }
                    for (route in listOf(TopLevelDestination.Explore.route, TopLevelDestination.Explore.route + "/recent")) {
                        composable(route) {
                            ExploreRoute(
                                isFoldLikeLayout = isFoldLikeLayout,
                                startWithRecentReleases = route.endsWith("/recent"),
                                onOpenScene = { sceneId, scenes, randomShuffle, continuation ->
                                    openPlaybackQueueScene(
                                        sceneId = sceneId,
                                        scenes = scenes,
                                        randomShuffle = randomShuffle,
                                        continuation = continuation,
                                    )
                                },
                                onOpenSettings = { navigateTopLevel(TopLevelDestination.Settings) },
                            )
                        }
                    }
                    composable(TopLevelDestination.Shorts.route) {
                        ShortsRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                        )
                    }
                    composable(TopLevelDestination.Gallery.route) {
                        GalleryRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            onOpenGallery = { galleryId ->
                                navController.navigate(galleryDetailRouteForGallery(galleryId))
                            },
                            onOpenPhoto = { index, images ->
                                activeGalleryPhotoViewer = ActiveGalleryPhotoViewer(
                                    initialIndex = index,
                                    images = images,
                                )
                            },
                            onOpenSettings = { navigateTopLevel(TopLevelDestination.Settings) },
                        )
                    }
                    composable("gallery/{galleryId}") { backStackEntry ->
                        GalleryDetailRoute(
                            galleryId = backStackEntry.arguments?.getString("galleryId") ?: "",
                            isFoldLikeLayout = isFoldLikeLayout,
                            onNavigateBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(TopLevelDestination.Gallery.route) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onOpenPhoto = { _, index, images ->
                                activeGalleryPhotoViewer = ActiveGalleryPhotoViewer(
                                    initialIndex = index,
                                    images = images,
                                )
                            },
                            onOpenScene = { sceneId ->
                                playerPresentationMode = PlayerPresentationMode.WatchPage
                                playerLandscapeAutoFullscreen = false
                                navController.navigate(playerRouteForScene(sceneId))
                            },
                            onOpenGallery = { linkedGalleryId -> navController.navigate(galleryDetailRouteForGallery(linkedGalleryId)) },
                            onOpenSettings = { navigateTopLevel(TopLevelDestination.Settings) },
                        )
                    }
                    composable(TopLevelDestination.Queue.route) {
                        QueueRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            currentSceneId = playbackQueue.currentSceneId,
                            savedProfile = savedProfile,
                            onResumeSavedQueue = { saved ->
                                val sceneId = saved.queue.currentSceneId
                                if (sceneId != null) {
                                    openQueuedPlayback(saved.queue, sceneId)
                                    navController.currentBackStackEntry?.savedStateHandle?.apply {
                                        set(SAVED_QUEUE_ID_KEY, saved.id)
                                        set(SAVED_QUEUE_POSITION_KEY, saved.positionMs)
                                    }
                                }
                            },
                            onOpenScene = { sceneId, scenes, randomShuffle ->
                                openPlaybackQueueScene(
                                    sceneId = sceneId,
                                    scenes = scenes,
                                    randomShuffle = randomShuffle,
                                )
                            },
                            onOpenBrowse = { navigateTopLevel(TopLevelDestination.Explore) },
                            onOpenExplore = { navigateTopLevel(TopLevelDestination.Explore) },
                        )
                    }
                    for (route in listOf(TopLevelDestination.Performers.route, TopLevelDestination.Performers.route + "/recent")) {
                        composable(route) {
                            PerformersRoute(profile = runtimeProfile, startWithRecentlyAdded = route.endsWith("/recent"), mutations = performerMutations, onOpenPerformer = { id, scenes ->
                                navController.navigate("performer/${Uri.encode(id)}/${if (scenes) "scenes" else "profile"}")
                            })
                        }
                    }
                    composable("performer/{performerId}/{section}") { entry ->
                        PerformerDetailRoute(
                            performerId = entry.arguments?.getString("performerId").orEmpty(),
                            showScenes = entry.arguments?.getString("section") == "scenes",
                            profile = runtimeProfile,
                            mutations = performerMutations,
                            onBack = { navController.popBackStack() },
                            onOpenScene = { sceneId, scenes, randomShuffle, continuation ->
                                openPlaybackQueueScene(sceneId, scenes, randomShuffle, continuation)
                            },
                        )
                    }
                    for (route in listOf(TopLevelDestination.Studios.route, TopLevelDestination.Studios.route + "/recent")) {
                        composable(route) {
                            StudiosRoute(profile = runtimeProfile, startWithRecentlyAdded = route.endsWith("/recent"), mutations = studioMutations, onOpenStudio = { id, scenes ->
                                navController.navigate("studio/${Uri.encode(id)}/${if (scenes) "scenes" else "profile"}")
                            })
                        }
                    }
                    composable("studio/{studioId}/{section}") { entry ->
                        StudioDetailRoute(
                            studioId = entry.arguments?.getString("studioId").orEmpty(),
                            showScenes = entry.arguments?.getString("section") == "scenes",
                            profile = runtimeProfile, mutations = studioMutations,
                            onBack = { navController.popBackStack() },
                            onOpenStudio = { id -> navController.navigate("studio/${Uri.encode(id)}/profile") },
                            onOpenScene = { sceneId, scenes, randomShuffle, continuation -> openPlaybackQueueScene(sceneId, scenes, randomShuffle, continuation) },
                        )
                    }
                    composable(TopLevelDestination.Settings.route) {
                        SettingsRoute(
                            isFoldLikeLayout = isFoldLikeLayout,
                            hasAvailableUpdate = availableUpdateNotice != null,
                            onOpenSection = { route -> navController.navigate(route) },
                        )
                    }
                    SettingsSection.entries.forEach { section ->
                        composable(section.route) {
                            SettingsDetailRoute(
                                section = section,
                                isFoldLikeLayout = isFoldLikeLayout,
                                availableUpdateNotice = availableUpdateNotice,
                                onUpdateNoticeChange = { availableUpdateNotice = it },
                                onNavigateBack = {
                                    if (!navController.popBackStack()) {
                                        navController.navigate(SettingsDestinations.Root) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onOpenOnboarding = { navController.navigate(SetupResetRoute) },
                                onOpenBottomNavigationEditor = { navController.navigate(SettingsDestinations.BottomNavigation) },
                            )
                        }
                    }
                    composable(SettingsDestinations.BottomNavigation) {
                        BottomNavigationEditorRoute(onNavigateBack = { navController.popBackStack() })
                    }
                    composable("player/{sceneId}") { backStackEntry ->
                        val sceneId = backStackEntry.arguments?.getString("sceneId") ?: "demo"
                        val savedQueueId = backStackEntry.savedStateHandle.get<String>(SAVED_QUEUE_ID_KEY)
                            ?.takeIf { it.startsWith("queue_${savedProfile?.localStorageScope()}_") }
                        PlayerRoute(
                            sceneId = sceneId,
                            resumePlaylistPositionMs = savedQueueId?.let {
                                backStackEntry.savedStateHandle.get<Long>(SAVED_QUEUE_POSITION_KEY)
                            },
                            onSavePlaylist = if (savedProfile != null) ::saveQueueCopy else null,
                            onPlaylistCheckpoint = savedQueueId?.let { id ->
                                { positionMs ->
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        try {
                                            localRepository.updateSavedPlaybackQueuePosition(id, sceneId, positionMs)
                                        } catch (_: IOException) {
                                            StashDebugLogBuffer.record("Player", "Saved queue checkpoint failed")
                                        }
                                    }
                                }
                            },
                            isFoldLikeLayout = isFoldLikeLayout,
                            playbackQueue = playbackQueue,
                            initialPresentationMode = playerPresentationMode,
                            initialLandscapeAutoFullscreen = playerLandscapeAutoFullscreen,
                            initialPlaybackSpeed = playerPlaybackSpeed,
                            onPlaybackQueueChange = ::updatePlaybackQueue,
                            onPresentationStateChange = { mode, landscapeAutoFullscreen ->
                                playerPresentationMode = mode
                                playerLandscapeAutoFullscreen = landscapeAutoFullscreen
                            },
                            onPlaybackSpeedChange = { playerPlaybackSpeed = it },
                            onRequestLandscape = { landscape ->
                                playerOrientationOverride = when (landscape) {
                                    true -> AppOrientationRequest.Landscape
                                    false -> AppOrientationRequest.Portrait
                                    null -> null
                                }
                            },
                            onOpenScene = { sceneId -> replaceCurrentPlayerScene(sceneId) },
                            onOpenSettings = { navController.navigate(TopLevelDestination.Settings.route) },
                            onExitPlayer = ::exitPlayer,
                            onPlaylistDrawerOpen = ::ensurePlaylistTrailingItems,
                        )
                    }
                }
            }
        }
            activeGalleryPhotoViewer?.let { viewer ->
                GalleryPhotoViewerOverlay(
                    images = viewer.images,
                    initialIndex = viewer.initialIndex,
                    serverProfile = runtimeProfile,
                    onDismiss = { activeGalleryPhotoViewer = null },
                    modifier = Modifier.fillMaxSize(),
                    onOpenLinkedGallery = { galleryId ->
                        activeGalleryPhotoViewer = null
                        navController.navigate(galleryDetailRouteForGallery(galleryId))
                    },
                )
            }
        }
    }
}

@Composable
private fun AppUpdateChangelogDialog(
    notice: AppUpdateNotice,
    onOpenRelease: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    R.string.settings_support_update_changelog_title,
                    notice.latestVersionName,
                ),
            )
        },
        text = {
            Text(
                text = notice.changelog?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.settings_support_update_changelog_empty),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenRelease) {
                Text(stringResource(R.string.settings_support_update_open_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_support_update_changelog_close))
            }
        },
    )
}

@Composable
private fun AppOrientationEffect(
    activity: Activity?,
    request: AppOrientationRequest,
) {
    DisposableEffect(activity, request) {
        val previousOrientation = activity?.requestedOrientation
        if (activity != null) {
            activity.requestedOrientation = request.toActivityInfoOrientation()
        }
        onDispose {
            if (activity != null && previousOrientation != null) {
                activity.requestedOrientation = previousOrientation
            }
        }
    }
}

private fun AppOrientationRequest.toActivityInfoOrientation(): Int = when (this) {
    AppOrientationRequest.Portrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    AppOrientationRequest.Landscape -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    AppOrientationRequest.Sensor -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
    AppOrientationRequest.Unspecified -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openExternalUrl(context: Context, url: String) {
    if (openSupportUrl(context, url) != null) {
        StashDebugLogBuffer.record("Navigation", "External URL open failed")
    }
}

private fun currentAppVersionName(context: Context): String {
    return runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")
}

private fun isTopLevelDestinationSelected(
    currentRoute: String?,
    hierarchyRoutes: Sequence<String?>?,
    destination: TopLevelDestination,
): Boolean = when (destination) {
    TopLevelDestination.Settings -> SettingsDestinations.isSettingsRoute(currentRoute)
    TopLevelDestination.Studios -> currentRoute?.startsWith("studio/") == true || hierarchyRoutes?.any { it == destination.route || it == destination.route + "/recent" } == true
    else -> hierarchyRoutes?.any { it == destination.route || it == destination.route + "/recent" } == true
}

private fun PlayerPlaybackQueueContinuation.videoFilterState() = when (this) {
    is PlayerPlaybackQueueContinuation.Browse -> videoFilter
    is PlayerPlaybackQueueContinuation.Explore -> videoFilter
    is PlayerPlaybackQueueContinuation.Studio -> videoFilter
    is PlayerPlaybackQueueContinuation.Performer -> videoFilter
}

@Composable
private fun StashNavigationColorRole.toNavigationChromeColor(): Color = when (this) {
    StashNavigationColorRole.Surface -> MaterialTheme.colorScheme.surface
    StashNavigationColorRole.OnSurfaceVariant -> MaterialTheme.colorScheme.onSurfaceVariant
    StashNavigationColorRole.Primary -> MaterialTheme.colorScheme.primary
    StashNavigationColorRole.PrimaryContainer -> MaterialTheme.colorScheme.primaryContainer
    StashNavigationColorRole.Outline -> MaterialTheme.colorScheme.outline
}

@Composable
private fun StashNavigationChromeVisualPolicy.navigationBarItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = selectedIconRole.toNavigationChromeColor().copy(alpha = selectedContentAlpha),
    selectedTextColor = selectedTextRole.toNavigationChromeColor().copy(alpha = selectedContentAlpha),
    indicatorColor = selectedIndicatorRole.toNavigationChromeColor().copy(alpha = indicatorAlpha),
    unselectedIconColor = unselectedIconRole.toNavigationChromeColor().copy(alpha = unselectedContentAlpha),
    unselectedTextColor = unselectedTextRole.toNavigationChromeColor().copy(alpha = unselectedContentAlpha),
    disabledIconColor = unselectedIconRole.toNavigationChromeColor().copy(alpha = disabledContentAlpha),
    disabledTextColor = unselectedTextRole.toNavigationChromeColor().copy(alpha = disabledContentAlpha),
)

@Composable
private fun StashNavigationChromeVisualPolicy.navigationRailItemColors() = NavigationRailItemDefaults.colors(
    selectedIconColor = selectedIconRole.toNavigationChromeColor().copy(alpha = selectedContentAlpha),
    selectedTextColor = selectedTextRole.toNavigationChromeColor().copy(alpha = selectedContentAlpha),
    indicatorColor = selectedIndicatorRole.toNavigationChromeColor().copy(alpha = indicatorAlpha),
    unselectedIconColor = unselectedIconRole.toNavigationChromeColor().copy(alpha = unselectedContentAlpha),
    unselectedTextColor = unselectedTextRole.toNavigationChromeColor().copy(alpha = unselectedContentAlpha),
    disabledIconColor = unselectedIconRole.toNavigationChromeColor().copy(alpha = disabledContentAlpha),
    disabledTextColor = unselectedTextRole.toNavigationChromeColor().copy(alpha = disabledContentAlpha),
)
