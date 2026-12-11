package gomeng.dev.stashplayer.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import gomeng.dev.stashplayer.core.model.SimilarSceneRecommendation
import gomeng.dev.stashplayer.core.model.SimilarVideosLayoutContext
import gomeng.dev.stashplayer.core.model.SimilarVideosRecommendationSource
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.player.PlayerDebugInfoUiState
import gomeng.dev.stashplayer.core.player.PlayerExpandedStashAction
import gomeng.dev.stashplayer.core.player.PlayerExpandedStashActionRowItem
import gomeng.dev.stashplayer.core.player.PlayerExpandedStashActionVisualState
import gomeng.dev.stashplayer.core.player.PlayerFullscreenBottomChromeSection
import gomeng.dev.stashplayer.core.player.PlayerFullscreenSeekBarVisualPolicy
import gomeng.dev.stashplayer.core.player.PlayerOverlayAccessibilityPolicy
import gomeng.dev.stashplayer.core.player.PlayerOverlayQuickAction
import gomeng.dev.stashplayer.core.player.PlayerOverlayQuickActionState
import gomeng.dev.stashplayer.core.player.PlayerOverlayTransportUiState
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerContentSection
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerContentState
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerController
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerLayout
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerProgressiveRevealState
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerSeekRowUiState
import gomeng.dev.stashplayer.core.player.PlayerInfoDrawerState
import gomeng.dev.stashplayer.core.player.PlayerWatchPageController
import gomeng.dev.stashplayer.core.player.buildPlayerExpandedStashActionRowItems
import gomeng.dev.stashplayer.core.player.buildPlayerPlaybackSpeedQuickOptions
import gomeng.dev.stashplayer.core.player.formatPlayerPosition
import gomeng.dev.stashplayer.core.player.playerPlaybackSpeedLabel
import gomeng.dev.stashplayer.core.player.playerPlaybackSpeedOptionsContentDescription
import gomeng.dev.stashplayer.core.ui.components.SimilarVideosSection
import gomeng.dev.stashplayer.core.ui.components.ReusablePlayerSeekRow
import gomeng.dev.stashplayer.core.ui.components.ReusableThinPlayerSeekBar
import gomeng.dev.stashplayer.core.ui.designsystem.StashAlpha
import gomeng.dev.stashplayer.core.ui.designsystem.StashColors
import gomeng.dev.stashplayer.core.ui.designsystem.StashMetadataBadge
import gomeng.dev.stashplayer.core.ui.designsystem.StashMetadataBadgeModel
import gomeng.dev.stashplayer.core.ui.designsystem.StashPlayerYoutubeVisualTokens
import gomeng.dev.stashplayer.core.ui.designsystem.StashSpacing
import gomeng.dev.stashplayer.core.ui.designsystem.StashTagChip
import gomeng.dev.stashplayer.core.ui.designsystem.StashTagChipModel
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.ui.i18n.stashString

@Composable
fun PlayerBottomControls(
    title: String,
    displayedPositionMs: Long,
    durationMs: Long,
    sliderFraction: Float,
    transportState: PlayerOverlayTransportUiState,
    isPlaying: Boolean,
    isLandscape: Boolean,
    isFullscreenOrLandscape: Boolean,
    playbackSpeed: Float,
    speedMenuExpanded: Boolean,
    ratingStep: Int,
    ratingMessage: String?,
    ratingUpdating: Boolean,
    quickActions: List<PlayerOverlayQuickActionState>,
    sceneId: String,
    infoDrawerContentState: PlayerInfoDrawerContentState,
    debugInfoUiState: PlayerDebugInfoUiState,
    similarRecommendations: List<SimilarSceneRecommendation>,
    similarRecommendationsLoading: Boolean,
    similarRecommendationsError: String?,
    similarRecommendationsSource: SimilarVideosRecommendationSource,
    serverProfile: StashServerProfile?,
    onSliderFractionChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onNextTransport: () -> Unit,
    onToggleScreenOrientation: () -> Unit,
    onSpeedMenuExpandedChanged: (Boolean) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectRatingStep: (Int) -> Unit,
    onAddCurrentSceneToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onPlaySimilarScene: (String) -> Unit,
    onAddSimilarSceneToQueue: (String) -> Unit,
    onRetrySimilarRecommendations: () -> Unit,
    modifier: Modifier = Modifier,
    infoDrawerState: PlayerInfoDrawerState = PlayerInfoDrawerState.Collapsed,
    infoDrawerLayout: PlayerInfoDrawerLayout,
    onToggleInfoDrawer: () -> Unit = {},
    onInfoDrawerDrag: (Float) -> Unit = {},
    onInfoDrawerDragEnd: () -> Unit = {},
) {
    val chrome = PlayerWatchPageController.buildFullscreenBottomChromeState(
        title = title,
        displayedPositionMs = displayedPositionMs,
        durationMs = durationMs,
        sliderFraction = sliderFraction,
        ratingStep = ratingStep,
        controlsVisible = true,
        legacyRevealFraction = infoDrawerLayout.revealFraction,
    )
    val seekRowUiState = PlayerInfoDrawerSeekRowUiState(
        visibleInCollapsedDrawer = chrome.visible,
        visibleInExpandedDrawer = chrome.visible,
        renderDuplicateInsideExpandedContent = false,
        sliderEnabled = chrome.seekEnabled,
        sliderFraction = chrome.sliderFraction,
    )
    if (!isFullscreenOrLandscape) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0f),
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = transportState.playPauseContentDescription },
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = formatPlayerPosition(displayedPositionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
            Box(modifier = Modifier.weight(1f)) {
                ReusableThinPlayerSeekBar(
                    fraction = seekRowUiState.sliderFraction,
                    enabled = seekRowUiState.sliderEnabled,
                    visualPolicy = chrome.seekBarVisualPolicy,
                    onFractionChange = onSliderFractionChange,
                    onChangeFinished = onSliderChangeFinished,
                )
            }
            Text(
                text = formatPlayerPosition(durationMs),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall,
            )
            IconButton(
                onClick = onToggleScreenOrientation,
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = stashString(R.string.player_switch_to_landscape) },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fullscreen,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0f),
                        Color.Black.copy(alpha = 0.56f),
                        Color.Black.copy(alpha = 0.86f),
                    ),
                ),
            )
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ReusablePlayerSeekRow(
            displayedPositionMs = displayedPositionMs,
            durationMs = durationMs,
            sliderFraction = seekRowUiState.sliderFraction,
            sliderEnabled = seekRowUiState.sliderEnabled,
            visualPolicy = chrome.seekBarVisualPolicy,
            onSliderFractionChange = onSliderFractionChange,
            onSliderChangeFinished = onSliderChangeFinished,
        )
        if (chrome.sectionOrder.contains(PlayerFullscreenBottomChromeSection.CompactTransport)) {
            PlayerLandscapeActionRow(
                state = transportState,
                isPlaying = isPlaying,
                isLandscape = isLandscape,
                playbackSpeed = playbackSpeed,
                speedMenuExpanded = speedMenuExpanded,
                onPlayPause = onPlayPause,
                onNextTransport = onNextTransport,
                onSpeedMenuExpandedChanged = onSpeedMenuExpandedChanged,
                onSelectPlaybackSpeed = onSelectPlaybackSpeed,
                onToggleScreenOrientation = onToggleScreenOrientation,
            )
        }
    }
}

@Composable
private fun PlayerLandscapeActionRow(
    state: PlayerOverlayTransportUiState,
    isPlaying: Boolean,
    isLandscape: Boolean,
    playbackSpeed: Float,
    speedMenuExpanded: Boolean,
    onPlayPause: () -> Unit,
    onNextTransport: () -> Unit,
    onSpeedMenuExpandedChanged: (Boolean) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleScreenOrientation: () -> Unit,
) {
    val density = LocalDensity.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerFullscreenCompactTransportButton(
                onClick = onPlayPause,
                contentDescription = state.playPauseContentDescription,
                emphasized = true,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            PlayerFullscreenCompactTransportButton(
                onClick = onNextTransport,
                contentDescription = state.nextContentDescription,
                enabled = state.nextEnabled,
            ) {
                Icon(
                    Icons.Outlined.SkipNext,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (state.nextEnabled) 0.92f else 0.38f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Surface(
                    onClick = { onSpeedMenuExpandedChanged(!speedMenuExpanded) },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (speedMenuExpanded) StashColors.Primary else Color.White.copy(alpha = 0.24f),
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .semantics { contentDescription = playerPlaybackSpeedOptionsContentDescription(playbackSpeed) },
                ) {
                    Text(
                        text = playerPlaybackSpeedLabel(playbackSpeed),
                        color = if (playbackSpeed != 1f) StashColors.Primary else Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
                if (speedMenuExpanded) {
                    Popup(
                        alignment = Alignment.BottomEnd,
                        offset = IntOffset(0, -with(density) { 46.dp.roundToPx() }),
                        onDismissRequest = { onSpeedMenuExpandedChanged(false) },
                        properties = PopupProperties(focusable = true),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xEB14161D),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            shadowElevation = 8.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 136.dp)
                                    .padding(vertical = 6.dp),
                            ) {
                                buildPlayerPlaybackSpeedQuickOptions(playbackSpeed).forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectPlaybackSpeed(option.speed)
                                                onSpeedMenuExpandedChanged(false)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = option.label,
                                            color = if (option.selected) StashColors.Primary else Color.White,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (option.selected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = StashColors.Primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            PlayerFullscreenCompactTransportButton(
                onClick = onToggleScreenOrientation,
                contentDescription = stashString(if (isLandscape) R.string.player_switch_to_portrait else R.string.player_switch_to_landscape),
            ) {
                Icon(
                    if (isLandscape) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayerFullscreenCompactTransportButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(PlayerOverlayAccessibilityPolicy.MinimumTouchTargetDp.dp)
            .semantics { this.contentDescription = contentDescription }
            .background(
                color = Color.Black.copy(alpha = if (emphasized) 0.34f else 0.20f),
                shape = CircleShape,
            ),
        content = content,
    )
}

@Composable
private fun PlayerFullscreenChromeTitleRow(
    title: String,
    ratingLabel: String?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ratingLabel?.let { label ->
            Text(
                text = "★ $label",
                color = StashColors.TextPrimary.copy(alpha = 0.86f),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlayerRatingChip(ratingStep: Int) {
    val label = playerCompactRatingLabel(ratingStep)
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(Color(0xFF22D3EE))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "★",
            color = Color(0xFF05070D),
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = label,
            color = Color(0xFF05070D),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun playerCompactRatingLabel(ratingStep: Int): String {
    val step = ratingStep.coerceIn(0, 10)
    return when {
        step == 0 -> "—"
        step % 2 == 0 -> "${step / 2}.0"
        else -> "${step / 2}.5"
    }
}

@Composable
private fun PlayerExpandedStashActionRow(
    items: List<PlayerExpandedStashActionRowItem>,
    onAddCurrentSceneToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            if (item.action != PlayerExpandedStashAction.Rating) {
                PlayerExpandedStashActionChip(
                    item = item,
                    onClick = when (item.action) {
                        PlayerExpandedStashAction.Favorite -> onToggleFavorite
                        PlayerExpandedStashAction.WatchLater -> onToggleWatchLater
                        PlayerExpandedStashAction.Queue -> onAddCurrentSceneToQueue
                        PlayerExpandedStashAction.StashTag -> ({})
                        PlayerExpandedStashAction.OCounter -> ({})
                        PlayerExpandedStashAction.MoreDetails -> onOpenDetails
                        PlayerExpandedStashAction.Rating -> ({})
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerExpandedStashActionChip(
    item: PlayerExpandedStashActionRowItem,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    val accentColor = when (item.action) {
        PlayerExpandedStashAction.Queue -> StashColors.QueueAction
        PlayerExpandedStashAction.Favorite -> StashColors.FavoriteAction
        PlayerExpandedStashAction.WatchLater -> StashColors.WatchLaterAction
        PlayerExpandedStashAction.StashTag -> StashColors.Primary
        PlayerExpandedStashAction.OCounter -> StashColors.Warning
        PlayerExpandedStashAction.MoreDetails -> StashColors.TextPrimary
        PlayerExpandedStashAction.Rating -> StashColors.Warning
    }
    val containerColor = when (item.visualState) {
        PlayerExpandedStashActionVisualState.Active -> accentColor.copy(alpha = 0.24f)
        PlayerExpandedStashActionVisualState.Disabled -> Color.White.copy(alpha = 0.07f)
        PlayerExpandedStashActionVisualState.Loading -> StashColors.Primary.copy(alpha = 0.18f)
        PlayerExpandedStashActionVisualState.Error -> StashColors.Error.copy(alpha = 0.20f)
        PlayerExpandedStashActionVisualState.Inactive -> Color.White.copy(alpha = 0.09f)
    }
    val contentAlpha = if (item.enabled) 1f else StashAlpha.DisabledContent
    Row(
        modifier = Modifier
            .heightIn(min = PlayerOverlayAccessibilityPolicy.MinimumTouchTargetDp.dp)
            .clip(shape)
            .background(containerColor)
            .border(
                width = 1.dp,
                color = if (item.visualState == PlayerExpandedStashActionVisualState.Active) {
                    accentColor.copy(alpha = 0.74f)
                } else {
                    Color.White.copy(alpha = 0.13f)
                },
                shape = shape,
            )
            .clickable(enabled = item.enabled, onClick = onClick)
            .semantics { contentDescription = item.contentDescription }
            .padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = when (item.action) {
                PlayerExpandedStashAction.Queue -> Icons.AutoMirrored.Outlined.PlaylistAdd
                PlayerExpandedStashAction.Favorite -> if (item.visualState == PlayerExpandedStashActionVisualState.Active) {
                    Icons.Outlined.Favorite
                } else {
                    Icons.Outlined.FavoriteBorder
                }
                PlayerExpandedStashAction.WatchLater -> Icons.Outlined.Bookmarks
                PlayerExpandedStashAction.StashTag -> Icons.Outlined.LocalOffer
                PlayerExpandedStashAction.OCounter -> Icons.Outlined.Star
                PlayerExpandedStashAction.MoreDetails -> Icons.Outlined.MoreHoriz
                PlayerExpandedStashAction.Rating -> Icons.Outlined.Star
            },
            contentDescription = null,
            tint = accentColor.copy(alpha = contentAlpha),
        )
        Text(
            text = item.label,
            color = StashColors.TextPrimary.copy(alpha = contentAlpha),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        item.valueLabel?.let { value ->
            Text(
                text = value,
                color = accentColor.copy(alpha = contentAlpha),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PlayerExpandedInfoDrawerContent(
    sceneId: String,
    state: PlayerInfoDrawerContentState,
    debugInfoUiState: PlayerDebugInfoUiState,
    revealState: PlayerInfoDrawerProgressiveRevealState,
    similarRecommendations: List<SimilarSceneRecommendation>,
    similarRecommendationsLoading: Boolean,
    similarRecommendationsError: String?,
    similarRecommendationsSource: SimilarVideosRecommendationSource,
    serverProfile: StashServerProfile?,
    onPlaySimilarScene: (String) -> Unit,
    onAddSimilarSceneToQueue: (String) -> Unit,
    onRetrySimilarRecommendations: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val contentLayout = PlayerInfoDrawerController.resolveExpandedContentLayout(
        metadataVisible = revealState.metadataVisible,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.sectionOrder.forEach { section ->
            when (section) {
                PlayerInfoDrawerContentSection.CompactMetadata -> {
                    if (revealState.metadataVisible &&
                        (state.metadataBadges.isNotEmpty() || contentLayout.showDebugActionInMetadataRow)
                    ) {
                        PlayerMetadataBadgesRow(
                            labels = state.metadataBadges,
                            trailingContent = if (contentLayout.showDebugActionInMetadataRow) {
                                {
                                    PlayerDebugInfoButton(
                                        state = debugInfoUiState,
                                        onClick = onOpenDetails,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                PlayerInfoDrawerContentSection.FilePath -> {
                    // Filename/path details are intentionally hidden from the normal drawer.
                }
                PlayerInfoDrawerContentSection.Tags -> {
                    if (revealState.metadataVisible) {
                        PlayerTagChipsRow(labels = state.tagLabels)
                    }
                }
                PlayerInfoDrawerContentSection.SimilarVideos -> {
                    if (revealState.similarVideosVisible) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            SimilarVideosSection(
                                currentSceneId = sceneId,
                                recommendations = similarRecommendations,
                                isLoading = similarRecommendationsLoading,
                                errorMessage = similarRecommendationsError,
                                onPlayScene = onPlaySimilarScene,
                                onAddToQueue = onAddSimilarSceneToQueue,
                                onRetry = onRetrySimilarRecommendations,
                                modifier = Modifier.padding(12.dp),
                                recommendationSource = similarRecommendationsSource,
                                layoutContext = SimilarVideosLayoutContext.PlayerDrawer,
                                serverProfile = serverProfile,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerDebugInfoButton(
    state: PlayerDebugInfoUiState,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = state.buttonContentDescription
        },
    ) {
        Text(text = state.buttonLabel)
    }
}

@Composable
private fun PlayerDebugInfoDialog(
    state: PlayerDebugInfoUiState,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = state.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.rows.forEach { row ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = row.value,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = state.dismissLabel)
            }
        },
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PlayerMetadataBadgesRow(
    labels: List<String>,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(StashSpacing.ChipGap),
            verticalArrangement = Arrangement.spacedBy(StashSpacing.ChipGap),
        ) {
            labels.forEach { label ->
                StashMetadataBadge(badge = StashMetadataBadgeModel(label = label))
            }
        }
        trailingContent?.invoke()
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PlayerTagChipsRow(labels: List<String>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StashSpacing.ChipGap),
        verticalArrangement = Arrangement.spacedBy(StashSpacing.ChipGap),
    ) {
        labels.forEach { label ->
            StashTagChip(tag = StashTagChipModel(label = label))
        }
    }
}

@Composable
private fun PlayerInfoDrawerHeader(
    title: String,
    ratingStep: Int,
    showTitle: Boolean,
    showRatingChip: Boolean,
    state: PlayerInfoDrawerState,
    dragTargetHeightDp: Float,
    handleHeightDp: Float,
    onClick: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = PlayerWatchPageController.detailsSurfaceContentDescription(expanded = false)
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (showTitle) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 24.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (showRatingChip) {
                PlayerRatingChip(ratingStep = ratingStep)
            }
        }
    }
}
