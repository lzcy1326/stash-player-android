package gomeng.dev.stashplayer.feature.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.player.PlaybackEndAction
import kotlinx.coroutines.launch

@Composable
internal fun TvPlaybackSettings(
    repository: StashSettingsRepository,
    onBack: () -> Unit,
) {
    val resumeEnabled by repository.resumePlaybackEnabled.collectAsState(
        initial = StashSettingsRepository.DEFAULT_RESUME_PLAYBACK_ENABLED,
    )
    val introSkipSeconds by repository.introSkipSeconds.collectAsState(initial = 0)
    val playbackEndAction by repository.playbackEndAction.collectAsState(
        initial = StashSettingsRepository.DEFAULT_PLAYBACK_END_ACTION,
    )
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
    BackHandler(onBack = onBack)

    fun saveIntroSkip(next: Int) {
        scope.launch { repository.setIntroSkipSeconds(next.coerceAtLeast(0)) }
    }

    val endActionLabel = stringResource(
        when (playbackEndAction) {
            PlaybackEndAction.Stop -> R.string.tv_playback_end_stop
            PlaybackEndAction.Repeat -> R.string.tv_playback_end_repeat
            PlaybackEndAction.PlayNext -> R.string.tv_playback_end_next
        },
    )

    Column(
        Modifier.widthIn(max = 680.dp).padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.tv_playback_settings), style = MaterialTheme.typography.headlineMedium)

        TvButton(
            label = stringResource(if (resumeEnabled) R.string.tv_resume_enabled_on else R.string.tv_resume_enabled_off),
            onClick = { scope.launch { repository.setResumePlaybackEnabled(!resumeEnabled) } },
            modifier = Modifier.focusRequester(firstFocus),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tv_intro_skip_value, introSkipSeconds))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvButton("−10s", onClick = { saveIntroSkip(introSkipSeconds - 10) }, enabled = introSkipSeconds > 0)
                TvButton("−1s", onClick = { saveIntroSkip(introSkipSeconds - 1) }, enabled = introSkipSeconds > 0)
                TvButton("+1s", onClick = { saveIntroSkip(introSkipSeconds + 1) })
                TvButton("+10s", onClick = { saveIntroSkip(introSkipSeconds + 10) })
                TvButton(
                    stringResource(R.string.tv_intro_skip_reset),
                    onClick = { saveIntroSkip(0) },
                    enabled = introSkipSeconds > 0,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tv_playback_end_label, endActionLabel))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    PlaybackEndAction.Stop to R.string.tv_playback_end_stop,
                    PlaybackEndAction.Repeat to R.string.tv_playback_end_repeat,
                    PlaybackEndAction.PlayNext to R.string.tv_playback_end_next,
                ).forEach { (action, labelRes) ->
                    val prefix = if (playbackEndAction == action) "✓ " else ""
                    TvButton(
                        label = prefix + stringResource(labelRes),
                        onClick = { scope.launch { repository.setPlaybackEndAction(action) } },
                    )
                }
            }
        }

        TvButton(stringResource(R.string.tv_back), onClick = onBack)
    }
}
