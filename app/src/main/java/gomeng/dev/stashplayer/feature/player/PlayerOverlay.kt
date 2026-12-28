package gomeng.dev.stashplayer.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.ui.i18n.stashString
import okhttp3.OkHttpClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import gomeng.dev.stashplayer.core.model.SimilarSceneRecommendation
import gomeng.dev.stashplayer.core.model.SimilarVideosRecommendationSource
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashSpriteFrame
import gomeng.dev.stashplayer.core.player.AspectRatioMode
import gomeng.dev.stashplayer.core.player.PlaybackOrientationMode
import gomeng.dev.stashplayer.core.player.PlayerBackAction
import gomeng.dev.stashplayer.core.player.PlayerDebugInfoUiState
import gomeng.dev.stashplayer.core.player.PlayerGestureExclusionBounds
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerContentState
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerLayout
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerState
import gomeng.dev.stashplayer.core.player.PlayerPlaybackUiStatus
import gomeng.dev.stashplayer.core.player.PlayerOverlayQuickActionState
import gomeng.dev.stashplayer.core.player.PlayerPlaylistUiItem
import gomeng.dev.stashplayer.core.player.PlayerSeparatedPlaybackOptionSheet
import gomeng.dev.stashplayer.core.player.PlayerStreamPreferenceOption
import gomeng.dev.stashplayer.core.player.PlayerStreamSourceOption
import gomeng.dev.stashplayer.core.player.PlayerSeekPreviewTimelineUiState
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_DEFAULT
import gomeng.dev.stashplayer.core.player.SubtitleLanguagePreference
import gomeng.dev.stashplayer.core.player.SubtitlePosition
import gomeng.dev.stashplayer.core.player.SubtitleTextAlignment
import gomeng.dev.stashplayer.core.player.buildPlayerPlaybackSpeedQuickOptions
import gomeng.dev.stashplayer.core.player.buildPlayerSeekPreviewTimelineUiState
import gomeng.dev.stashplayer.core.player.playerLockButtonContentDescription
import gomeng.dev.stashplayer.core.player.resolvePlayerBackAction
import gomeng.dev.stashplayer.core.player.resolvePlayerOverlayTransportUiState
import gomeng.dev.stashplayer.core.player.resolvePlayerOverlayVisibilityPolicy
import gomeng.dev.stashplayer.core.player.shouldShowPlaybackStatusOverlay
import gomeng.dev.stashplayer.core.ui.designsystem.StashColors
import gomeng.dev.stashplayer.core.ui.designsystem.StashPlayerYoutubeVisualTokens
import gomeng.dev.stashplayer.core.ui.designsystem.StashRadii
import kotlin.math.roundToLong

@Composable
fun PlayerOverlay(
    state: PlayerOverlayState,
    callbacks: PlayerOverlayCallbacks,
    modifier: Modifier = Modifier,
) {
    PlayerOverlay(
        title = state.title,
        controlsVisible = state.controlsVisible,
        locked = state.locked,
        showUnlockControl = state.showUnlockControl,
        isPlaying = state.isPlaying,
        positionMs = state.positionMs,
        durationMs = state.durationMs,
        playbackSpeed = state.playbackSpeed,
        playbackOrientationMode = state.playbackOrientationMode,
        isLandscape = state.isLandscape,
        introSkipSeconds = state.introSkipSeconds,
        aspectRatioMode = state.aspectRatioMode,
        subtitleLanguage = state.subtitleLanguage,
        subtitleFontScale = state.subtitleFontScale,
        subtitlePosition = state.subtitlePosition,
        subtitleTextAlignment = state.subtitleTextAlignment,
        hudText = state.hudText,
        seekPreview = state.seekPreview,
        playbackStatus = state.playbackStatus,
        playbackErrorText = state.playbackErrorText,
        canTryAlternateSource = state.canTryAlternateSource,
        canOpenSettings = state.canOpenSettings,
        canOpenNextScene = state.canOpenNextScene,
        canEnterPictureInPicture = state.canEnterPictureInPicture,
        canShuffleQueue = state.canShuffleQueue,
        shuffleEnabled = state.shuffleEnabled,
        ratingStep = state.ratingStep,
        ratingMessage = state.ratingMessage,
        ratingUpdating = state.ratingUpdating,
        currentStreamInfoText = state.currentStreamInfoText,
        quickActions = state.quickActions,
        fullscreenPlayerActive = state.fullscreenPlayerActive,
        showFullscreenToggle = state.showFullscreenToggle,
        sceneId = state.sceneId,
        infoDrawerContentState = state.infoDrawerContentState,
        debugInfoUiState = state.debugInfoUiState,
        similarRecommendations = state.similarRecommendations,
        similarRecommendationsLoading = state.similarRecommendationsLoading,
        similarRecommendationsError = state.similarRecommendationsError,
        similarRecommendationsSource = state.similarRecommendationsSource,
        serverProfile = state.serverProfile,
        streamPreferenceOptions = state.streamPreferenceOptions,
        streamSourceOptions = state.streamSourceOptions,
        playlistItems = state.playlistItems,
        infoDrawerState = state.infoDrawerState,
        infoDrawerLayout = state.infoDrawerLayout,
        previewFrameFor = state.previewFrameFor,
        onSeekPreview = callbacks.onSeekPreview,
        onExitPlayer = callbacks.onExitPlayer,
        onPlayPause = callbacks.onPlayPause,
        onSeekTo = callbacks.onSeekTo,
        onPreviousTransport = callbacks.onPreviousTransport,
        onNextTransport = callbacks.onNextTransport,
        onToggleLock = callbacks.onToggleLock,
        onToggleFullscreenPlayer = callbacks.onToggleFullscreenPlayer,
        onEnterPictureInPicture = callbacks.onEnterPictureInPicture,
        onCycleSpeed = callbacks.onCycleSpeed,
        onSelectPlaybackOrientationMode = callbacks.onSelectPlaybackOrientationMode,
        onToggleScreenOrientation = callbacks.onToggleScreenOrientation,
        onSaveIntroSkipSeconds = callbacks.onSaveIntroSkipSeconds,
        onSelectPlaybackSpeed = callbacks.onSelectPlaybackSpeed,
        onSelectAspectRatioMode = callbacks.onSelectAspectRatioMode,
        onSelectSubtitleLanguage = callbacks.onSelectSubtitleLanguage,
        onSelectSubtitleFontScale = callbacks.onSelectSubtitleFontScale,
        onSelectSubtitlePosition = callbacks.onSelectSubtitlePosition,
        onSelectSubtitleTextAlignment = callbacks.onSelectSubtitleTextAlignment,
        onSelectShuffleEnabled = callbacks.onSelectShuffleEnabled,
        onSelectRatingStep = callbacks.onSelectRatingStep,
        onAddCurrentSceneToQueue = callbacks.onAddCurrentSceneToQueue,
        onToggleFavorite = callbacks.onToggleFavorite,
        onToggleWatchLater = callbacks.onToggleWatchLater,
        onPlaySimilarScene = callbacks.onPlaySimilarScene,
        onAddSimilarSceneToQueue = callbacks.onAddSimilarSceneToQueue,
        onRetrySimilarRecommendations = callbacks.onRetrySimilarRecommendations,
        onSelectStreamPreference = callbacks.onSelectStreamPreference,
        onSelectStreamSource = callbacks.onSelectStreamSource,
        onToggleInfoDrawer = callbacks.onToggleInfoDrawer,
        onInfoDrawerDrag = callbacks.onInfoDrawerDrag,
        onInfoDrawerDragEnd = callbacks.onInfoDrawerDragEnd,
        onOpenPlaylistDrawer = callbacks.onOpenPlaylistDrawer,
        onRetryPlayback = callbacks.onRetryPlayback,
        onTryAlternateSource = callbacks.onTryAlternateSource,
        onOpenSettings = callbacks.onOpenSettings,
        onBottomControlsGestureBoundsChanged = callbacks.onBottomControlsGestureBoundsChanged,
        onBottomControlsHeightChanged = callbacks.onBottomControlsHeightChanged,
        onPlayerGestureSuspendedByModalSurfaceChanged = callbacks.onPlayerGestureSuspendedByModalSurfaceChanged,
        modifier = modifier,
    )
}

@Composable
fun PlayerOverlay(
    title: String,
    controlsVisible: Boolean,
    locked: Boolean,
    showUnlockControl: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    playbackOrientationMode: PlaybackOrientationMode,
    isLandscape: Boolean,
    introSkipSeconds: Int,
    aspectRatioMode: AspectRatioMode,
    subtitleLanguage: SubtitleLanguagePreference = SubtitleLanguagePreference.default,
    subtitleFontScale: Float = SUBTITLE_FONT_SCALE_DEFAULT,
    subtitlePosition: SubtitlePosition = SubtitlePosition.default,
    subtitleTextAlignment: SubtitleTextAlignment = SubtitleTextAlignment.default,
    hudText: String?,
    seekPreview: PlayerSeekPreview?,
    playbackStatus: PlayerPlaybackUiStatus,
    playbackErrorText: String?,
    canTryAlternateSource: Boolean,
    canOpenSettings: Boolean,
    canOpenNextScene: Boolean,
    canEnterPictureInPicture: Boolean,
    canShuffleQueue: Boolean,
    shuffleEnabled: Boolean,
    ratingStep: Int,
    ratingMessage: String?,
    ratingUpdating: Boolean,
    currentStreamInfoText: String?,
    quickActions: List<PlayerOverlayQuickActionState>,
    fullscreenPlayerActive: Boolean,
    showFullscreenToggle: Boolean,
    sceneId: String,
    infoDrawerContentState: PlayerInfoDrawerContentState,
    debugInfoUiState: PlayerDebugInfoUiState,
    similarRecommendations: List<SimilarSceneRecommendation>,
    similarRecommendationsLoading: Boolean,
    similarRecommendationsError: String?,
    similarRecommendationsSource: SimilarVideosRecommendationSource,
    serverProfile: StashServerProfile?,
    streamPreferenceOptions: List<PlayerStreamPreferenceOption>,
    streamSourceOptions: List<PlayerStreamSourceOption>,
    playlistItems: List<PlayerPlaylistUiItem>,
    infoDrawerState: PlayerInfoDrawerState,
    infoDrawerLayout: PlayerInfoDrawerLayout,
    previewFrameFor: (Long) -> StashSpriteFrame?,
    onSeekPreview: (PlayerSeekPreview?) -> Unit,
    onExitPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPreviousTransport: () -> Unit,
    onNextTransport: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleFullscreenPlayer: () -> Unit,
    onEnterPictureInPicture: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSelectPlaybackOrientationMode: (PlaybackOrientationMode) -> Unit,
    onToggleScreenOrientation: () -> Unit,
    onSaveIntroSkipSeconds: suspend (Int) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectAspectRatioMode: (AspectRatioMode) -> Unit,
    onSelectSubtitleLanguage: (SubtitleLanguagePreference) -> Unit = {},
    onSelectSubtitleFontScale: (Float) -> Unit = {},
    onSelectSubtitlePosition: (SubtitlePosition) -> Unit = {},
    onSelectSubtitleTextAlignment: (SubtitleTextAlignment) -> Unit = {},
    onSelectShuffleEnabled: (Boolean) -> Unit,
    onSelectRatingStep: (Int) -> Unit,
    onAddCurrentSceneToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onPlaySimilarScene: (String) -> Unit,
    onAddSimilarSceneToQueue: (String) -> Unit,
    onRetrySimilarRecommendations: () -> Unit,
    onSelectStreamPreference: (String) -> Unit,
    onSelectStreamSource: (Int) -> Unit,
    onToggleInfoDrawer: () -> Unit,
    onInfoDrawerDrag: (Float) -> Unit,
    onInfoDrawerDragEnd: () -> Unit,
    onOpenPlaylistDrawer: () -> Unit,
    onRetryPlayback: () -> Unit,
    onTryAlternateSource: () -> Unit,
    onOpenSettings: () -> Unit,
    onBottomControlsGestureBoundsChanged: (PlayerGestureExclusionBounds?) -> Unit = {},
    onBottomControlsHeightChanged: (Float) -> Unit = {},
    onPlayerGestureSuspendedByModalSurfaceChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spriteImageLoader = remember(context) {
        ImageLoader.Builder(context)
            // A redirect must never carry Stash headers/query credentials to another origin.
            .okHttpClient { OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build() }
            .build()
    }
    DisposableEffect(spriteImageLoader) {
        onDispose { spriteImageLoader.shutdown() }
    }
    var sliderDragging by remember { mutableStateOf(false) }
    var sliderPreviewFraction by remember { mutableFloatStateOf(0f) }
    var seekPrecisionDivisor by remember { mutableStateOf(1) }
    var activePlaybackOptionSheet by remember { mutableStateOf<PlayerSeparatedPlaybackOptionSheet?>(null) }
    var introSkipSheetOpen by remember { mutableStateOf(false) }
    var overflowMenuOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    val isFullscreenOrLandscape = isLandscape || fullscreenPlayerActive
    LaunchedEffect(controlsVisible, locked, isFullscreenOrLandscape) {
        if (!controlsVisible || locked || !isFullscreenOrLandscape) {
            speedMenuOpen = false
        }
        if (!controlsVisible || locked) {
            overflowMenuOpen = false
        }
    }
    val playbackOptionsOpen = activePlaybackOptionSheet != null || introSkipSheetOpen || overflowMenuOpen || speedMenuOpen
    val speedSidePanelActive = isFullscreenOrLandscape && !locked && speedMenuOpen
    val displayedPositionMs = when {
        sliderDragging && durationMs > 0L -> (sliderPreviewFraction * durationMs).roundToLong()
        seekPreview != null && durationMs > 0L -> seekPreview.targetPositionMs.coerceIn(0L, durationMs)
        else -> positionMs
    }
    val sliderFraction = when {
        sliderDragging -> sliderPreviewFraction
        durationMs > 0L -> (displayedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    val backAction = resolvePlayerBackAction(
        playlistDrawerOpen = false,
        playbackOptionsOpen = playbackOptionsOpen,
    )
    val visibilityPolicy = resolvePlayerOverlayVisibilityPolicy(
        controlsVisible = controlsVisible,
        locked = locked,
        infoDrawerExpanded = infoDrawerState == PlayerInfoDrawerState.Expanded,
    )
    var bottomControlsBaseGestureBounds by remember { mutableStateOf<PlayerGestureExclusionBounds?>(null) }

    LaunchedEffect(
        visibilityPolicy.showBottomControls,
        bottomControlsBaseGestureBounds,
        infoDrawerLayout.drawerOffsetPx,
    ) {
        val baseBounds = bottomControlsBaseGestureBounds
        onBottomControlsGestureBoundsChanged(
            if (visibilityPolicy.showBottomControls && baseBounds != null) {
                baseBounds.translatedBy(infoDrawerLayout.drawerOffsetPx)
            } else {
                null
            },
        )
    }

    LaunchedEffect(playbackOptionsOpen) {
        onPlayerGestureSuspendedByModalSurfaceChanged(playbackOptionsOpen)
    }

    val transportState = resolvePlayerOverlayTransportUiState(
        controlsVisible = controlsVisible,
        locked = locked,
        isPlaying = isPlaying,
        canOpenNextScene = canOpenNextScene,
        seekPreviewActive = seekPreview != null,
        playbackStatusVisible = hudText != null || shouldShowPlaybackStatusOverlay(
            status = playbackStatus,
            hasSeekPreview = seekPreview != null,
            hasHudText = false,
        ),
    )

    BackHandler(
        enabled = backAction == PlayerBackAction.DismissPlaybackOptions,
    ) {
        when (backAction) {
            PlayerBackAction.DismissPlaybackOptions -> {
                activePlaybackOptionSheet = null
                introSkipSheetOpen = false
                overflowMenuOpen = false
                speedMenuOpen = false
            }
            PlayerBackAction.DismissPlaylistDrawer -> Unit
            PlayerBackAction.DismissDebugSurface,
            PlayerBackAction.HideControls,
            PlayerBackAction.ExitPlayer -> Unit
        }
    }

    Box(modifier = modifier) {
        if (visibilityPolicy.showTopControls && !speedSidePanelActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(StashPlayerYoutubeVisualTokens.TopScrimHeightDp.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = StashPlayerYoutubeVisualTokens.TopScrimStartAlpha),
                                Color.Black.copy(alpha = StashPlayerYoutubeVisualTokens.TopScrimEndAlpha),
                            ),
                        ),
                    ),
            )
            PlayerTopControls(
                title = title,
                showTitle = isFullscreenOrLandscape,
                applyStatusBarsPadding = isFullscreenOrLandscape,
                playlistItemCount = playlistItems.size,
                shuffleEnabled = shuffleEnabled,
                canShuffleQueue = canShuffleQueue,
                quickActions = if (visibilityPolicy.showQuickActions) quickActions else emptyList(),
                fullscreenPlayerActive = fullscreenPlayerActive,
                onOpenStreamOptions = { activePlaybackOptionSheet = PlayerSeparatedPlaybackOptionSheet.Stream },
                onTogglePlaybackMode = onSelectShuffleEnabled,
                onOpenPlaylistDrawer = onOpenPlaylistDrawer,
                onExitPlayer = onExitPlayer,
                onAddCurrentSceneToQueue = onAddCurrentSceneToQueue,
                onToggleFavorite = onToggleFavorite,
                onToggleWatchLater = onToggleWatchLater,
                onOverflowMenuExpandedChanged = { overflowMenuOpen = it },
            )
        }

        if (!speedSidePanelActive && ((isFullscreenOrLandscape && visibilityPolicy.showBottomControls && !locked) || (locked && showUnlockControl))) {
            IconButton(
                onClick = onToggleLock,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .displayCutoutPadding()
                    .padding(start = 16.dp)
                    .size(44.dp)
                    .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                    .border(1.dp, StashColors.PlayerChromeBorder, CircleShape),
            ) {
                Icon(
                    imageVector = if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = playerLockButtonContentDescription(locked = locked),
                    tint = if (locked) StashColors.Primary else Color.White,
                )
            }
        }

        if (!visibilityPolicy.showUnlockOnly) {
            PlayerStatusOverlay(
                hudText = hudText,
                hasSeekPreview = seekPreview != null,
                playbackStatus = playbackStatus,
                playbackErrorText = playbackErrorText,
                canTryAlternateSource = canTryAlternateSource,
                canOpenSettings = canOpenSettings,
                canOpenNextScene = canOpenNextScene,
                onRetryPlayback = onRetryPlayback,
                onTryAlternateSource = onTryAlternateSource,
                onOpenNextScene = onNextTransport,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        seekPreview?.let { preview ->
            val timelineState = buildPlayerSeekPreviewTimelineUiState(
                deltaMs = preview.deltaMs,
                targetPositionMs = preview.targetPositionMs,
                durationMs = preview.durationMs,
            )
            if (timelineState.visible) {
                PlayerSeekPreviewTimelineCard(
                    state = timelineState,
                    frame = preview.frame,
                    serverProfile = serverProfile,
                    imageLoader = spriteImageLoader,
                    showProgress = !visibilityPolicy.showBottomControls,
                    isFullscreenOrLandscape = isFullscreenOrLandscape,
                    precisionDivisor = if (sliderDragging) seekPrecisionDivisor else 1,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            bottom = when {
                                !visibilityPolicy.showBottomControls -> 20.dp
                                isFullscreenOrLandscape -> 72.dp
                                else -> 44.dp
                            },
                        ),
                )
            }
        }

        if (visibilityPolicy.showBottomControls && !speedSidePanelActive) {
            PlayerBottomControls(
                title = title,
                displayedPositionMs = displayedPositionMs,
                durationMs = durationMs,
                sliderFraction = sliderFraction,
                transportState = transportState,
                isPlaying = isPlaying,
                isLandscape = isLandscape,
                isFullscreenOrLandscape = isFullscreenOrLandscape,
                playbackSpeed = playbackSpeed,
                speedMenuExpanded = speedMenuOpen,
                ratingStep = ratingStep,
                ratingMessage = ratingMessage,
                ratingUpdating = ratingUpdating,
                quickActions = quickActions,
                sceneId = sceneId,
                infoDrawerContentState = infoDrawerContentState,
                debugInfoUiState = debugInfoUiState,
                similarRecommendations = similarRecommendations,
                similarRecommendationsLoading = similarRecommendationsLoading,
                similarRecommendationsError = similarRecommendationsError,
                similarRecommendationsSource = similarRecommendationsSource,
                serverProfile = serverProfile,
                onSliderFractionChange = { fraction ->
                    sliderDragging = true
                    sliderPreviewFraction = fraction.coerceIn(0f, 1f)
                    val targetPositionMs = (sliderPreviewFraction * durationMs).roundToLong()
                    onSeekPreview(
                        PlayerSeekPreview(
                            deltaMs = targetPositionMs - positionMs,
                            targetPositionMs = targetPositionMs,
                            durationMs = durationMs,
                            frame = previewFrameFor(targetPositionMs),
                        ),
                    )
                },
                onSliderChangeFinished = {
                    if (durationMs > 0L && sliderDragging) {
                        onSeekTo((sliderPreviewFraction * durationMs).roundToLong())
                    }
                    sliderDragging = false
                    seekPrecisionDivisor = 1
                    onSeekPreview(null)
                },
                onSliderPrecisionChange = { divisor ->
                    seekPrecisionDivisor = divisor
                },
                onSliderCancel = {
                    sliderDragging = false
                    seekPrecisionDivisor = 1
                    onSeekPreview(null)
                },
                onPlayPause = onPlayPause,
                onNextTransport = onNextTransport,
                onToggleScreenOrientation = onToggleScreenOrientation,
                onSpeedMenuExpandedChanged = { speedMenuOpen = it },
                onSelectPlaybackSpeed = onSelectPlaybackSpeed,
                onSelectRatingStep = onSelectRatingStep,
                onAddCurrentSceneToQueue = onAddCurrentSceneToQueue,
                onToggleFavorite = onToggleFavorite,
                onToggleWatchLater = onToggleWatchLater,
                onPlaySimilarScene = onPlaySimilarScene,
                onAddSimilarSceneToQueue = onAddSimilarSceneToQueue,
                onRetrySimilarRecommendations = onRetrySimilarRecommendations,
                infoDrawerState = infoDrawerState,
                infoDrawerLayout = infoDrawerLayout,
                onToggleInfoDrawer = onToggleInfoDrawer,
                onInfoDrawerDrag = onInfoDrawerDrag,
                onInfoDrawerDragEnd = onInfoDrawerDragEnd,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInParent()
                        onBottomControlsHeightChanged(coordinates.size.height.toFloat())
                        bottomControlsBaseGestureBounds = PlayerGestureExclusionBounds(
                            leftPx = bounds.left,
                            topPx = bounds.top,
                            rightPx = bounds.right,
                            bottomPx = bounds.bottom,
                        )
                    },
            )
        }

        if (speedSidePanelActive) {
            PlayerLandscapeSpeedSidePanel(
                playbackSpeed = playbackSpeed,
                onSelectPlaybackSpeed = { speed ->
                    onSelectPlaybackSpeed(speed)
                    speedMenuOpen = false
                },
                onDismiss = { speedMenuOpen = false },
            )
        }
    }

    if (introSkipSheetOpen) {
        PlayerIntroSkipSheet(
            seconds = introSkipSeconds,
            onDismiss = { introSkipSheetOpen = false },
            onSave = onSaveIntroSkipSeconds,
        )
    }
    activePlaybackOptionSheet?.let { sheet ->
        PlayerPlaybackOptionsSheet(
            sheet = sheet,
            currentStreamInfoText = currentStreamInfoText,
            streamPreferenceOptions = streamPreferenceOptions,
            streamSourceOptions = streamSourceOptions,
            playbackSpeed = playbackSpeed,
            aspectRatioMode = aspectRatioMode,
            playbackOrientationMode = playbackOrientationMode,
            introSkipSeconds = introSkipSeconds,
            subtitleLanguage = subtitleLanguage,
            subtitleFontScale = subtitleFontScale,
            subtitlePosition = subtitlePosition,
            subtitleTextAlignment = subtitleTextAlignment,
            canShuffleQueue = canShuffleQueue,
            shuffleEnabled = shuffleEnabled,
            onDismiss = { activePlaybackOptionSheet = null },
            onOpenIntroSkip = {
                activePlaybackOptionSheet = null
                introSkipSheetOpen = true
            },
            onSelectStreamSource = { index ->
                activePlaybackOptionSheet = null
                onSelectStreamSource(index)
            },
            onSelectStreamPreference = { id ->
                activePlaybackOptionSheet = null
                onSelectStreamPreference(id)
            },
            onSelectPlaybackSpeed = { speed ->
                activePlaybackOptionSheet = null
                onSelectPlaybackSpeed(speed)
            },
            onSelectAspectRatioMode = onSelectAspectRatioMode,
            onSelectPlaybackOrientationMode = onSelectPlaybackOrientationMode,
            onSelectSubtitleLanguage = onSelectSubtitleLanguage,
            onSelectSubtitleFontScale = onSelectSubtitleFontScale,
            onSelectSubtitlePosition = onSelectSubtitlePosition,
            onSelectSubtitleTextAlignment = onSelectSubtitleTextAlignment,
            onSelectShuffleEnabled = { enabled ->
                activePlaybackOptionSheet = null
                if (enabled || enabled != shuffleEnabled) {
                    onSelectShuffleEnabled(enabled)
                }
            },
        )
    }

}

@Composable
private fun PlayerLandscapeSpeedSidePanel(
    playbackSpeed: Float,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelWidth = (maxWidth * 0.28f).coerceIn(184.dp, 240.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(panelWidth)
                .background(Color.Black.copy(alpha = 0.84f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                buildPlayerPlaybackSpeedQuickOptions(playbackSpeed).forEach { option ->
                    Surface(
                        onClick = { onSelectPlaybackSpeed(option.speed) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (option.selected) {
                            Color.White.copy(alpha = 0.16f)
                        } else {
                            Color.White.copy(alpha = 0.09f)
                        },
                        border = if (option.selected) {
                            BorderStroke(1.dp, StashColors.Primary.copy(alpha = 0.55f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = option.label,
                                color = if (option.selected) StashColors.Primary else Color.White,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSeekPreviewTimelineCard(
    state: PlayerSeekPreviewTimelineUiState,
    frame: StashSpriteFrame?,
    serverProfile: StashServerProfile?,
    imageLoader: ImageLoader,
    showProgress: Boolean,
    isFullscreenOrLandscape: Boolean,
    precisionDivisor: Int = 1,
    modifier: Modifier = Modifier,
) {
    val thumbWidth = if (isFullscreenOrLandscape) 192.dp else 152.dp
    val thumbHeight = if (isFullscreenOrLandscape) 108.dp else 86.dp
    Column(
        modifier = modifier.semantics {
            contentDescription = state.contentDescription
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (precisionDivisor > 1) {
            Text(
                text = stashString(R.string.player_seek_precision_badge, precisionDivisor),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .background(StashColors.Primary.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        frame?.let {
            val shape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .size(thumbWidth, thumbHeight)
                    .clip(shape)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
            ) {
                PlayerSpriteThumbnail(it, serverProfile, imageLoader, Modifier.fillMaxSize())
            }
        }
        Text(
            text = state.targetLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
        )
        if (showProgress) {
            Box(
                modifier = Modifier
                    .width(thumbWidth)
                    .height(3.dp)
                    .clip(RoundedCornerShape(StashRadii.Pill))
                    .background(Color.White.copy(alpha = 0.28f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(state.targetFraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(StashRadii.Pill))
                        .background(StashColors.Primary),
                )
            }
        }
    }
}
