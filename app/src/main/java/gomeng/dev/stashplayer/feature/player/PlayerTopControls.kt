package gomeng.dev.stashplayer.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.core.player.PlayerOverlayQuickAction
import gomeng.dev.stashplayer.core.player.PlayerOverlayQuickActionState
import gomeng.dev.stashplayer.core.player.PlayerWatchPageController
import gomeng.dev.stashplayer.core.player.nextPlayerPlaybackModeShuffleEnabled
import gomeng.dev.stashplayer.core.player.playerPlaybackModeLabel
import gomeng.dev.stashplayer.core.ui.designsystem.StashColors
import gomeng.dev.stashplayer.core.ui.designsystem.StashPlayerYoutubeVisualTokens
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.ui.i18n.stashString

@Composable
fun PlayerTopControls(
    title: String,
    showTitle: Boolean,
    applyStatusBarsPadding: Boolean,
    playlistItemCount: Int,
    shuffleEnabled: Boolean,
    canShuffleQueue: Boolean,
    quickActions: List<PlayerOverlayQuickActionState>,
    fullscreenPlayerActive: Boolean,
    onOpenStreamOptions: () -> Unit,
    onTogglePlaybackMode: (Boolean) -> Unit,
    onOpenPlaylistDrawer: () -> Unit,
    onExitPlayer: () -> Unit,
    onAddCurrentSceneToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onOverflowMenuExpandedChanged: (Boolean) -> Unit = {},
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    val playbackModeToggleTarget = nextPlayerPlaybackModeShuffleEnabled(
        shuffleEnabled = shuffleEnabled,
        canShuffleQueue = canShuffleQueue,
    )

    LaunchedEffect(overflowExpanded) {
        onOverflowMenuExpandedChanged(overflowExpanded)
    }
    DisposableEffect(Unit) {
        onDispose { onOverflowMenuExpandedChanged(false) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyStatusBarsPadding) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
            .padding(
                start = StashPlayerYoutubeVisualTokens.TopChromeHorizontalInsetDp.dp,
                top = if (applyStatusBarsPadding) StashPlayerYoutubeVisualTokens.TopChromeTopInsetDp.dp else 6.dp,
                end = StashPlayerYoutubeVisualTokens.TopChromeHorizontalInsetDp.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(StashPlayerYoutubeVisualTokens.TopChromeControlSpacingDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerGlassIconButton(onClick = onExitPlayer) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = PlayerWatchPageController.playerExitButtonContentDescription(
                    fullscreenPlayerActive = fullscreenPlayerActive,
                    canExitFullscreen = fullscreenPlayerActive,
                ),
                tint = Color.White,
            )
        }
        if (showTitle) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        Box {
            PlayerGlassIconButton(onClick = { overflowExpanded = true }) {
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = stashString(R.string.player_more_options_content_description),
                    tint = Color.White,
                )
            }
            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stashString(R.string.player_playback_settings_title)) },
                    leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                    onClick = {
                        overflowExpanded = false
                        onOpenStreamOptions()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stashString(R.string.auto_kr_0004)) },
                    enabled = playlistItemCount > 0,
                    leadingIcon = { Icon(Icons.Outlined.Menu, contentDescription = null) },
                    onClick = {
                        overflowExpanded = false
                        onOpenPlaylistDrawer()
                    },
                )
                quickActions.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.contentDescription) },
                        enabled = action.enabled,
                        leadingIcon = {
                            Icon(
                                imageVector = when (action.action) {
                                    PlayerOverlayQuickAction.Queue -> Icons.AutoMirrored.Outlined.PlaylistAdd
                                    PlayerOverlayQuickAction.Favorite -> if (action.active) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder
                                    PlayerOverlayQuickAction.WatchLater -> Icons.Outlined.Bookmarks
                                },
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            when (action.action) {
                                PlayerOverlayQuickAction.Queue -> onAddCurrentSceneToQueue()
                                PlayerOverlayQuickAction.Favorite -> onToggleFavorite()
                                PlayerOverlayQuickAction.WatchLater -> onToggleWatchLater()
                            }
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(playerPlaybackModeLabel(shuffleEnabled = true)) },
                    enabled = playbackModeToggleTarget != null,
                    leadingIcon = { Icon(Icons.Outlined.Shuffle, contentDescription = null) },
                    trailingIcon = {
                        Switch(
                            checked = shuffleEnabled,
                            onCheckedChange = null,
                            enabled = playbackModeToggleTarget != null,
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        playbackModeToggleTarget?.let(onTogglePlaybackMode)
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(StashPlayerYoutubeVisualTokens.TopChromeBubbleSizeDp.dp)
            .background(Color.Black.copy(alpha = StashPlayerYoutubeVisualTokens.TopChromeSurfaceAlpha), CircleShape)
            .border(1.dp, StashColors.PlayerChromeBorder, CircleShape),
        content = content,
    )
}


