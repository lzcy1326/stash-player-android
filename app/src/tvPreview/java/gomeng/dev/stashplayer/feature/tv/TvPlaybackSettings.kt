package gomeng.dev.stashplayer.feature.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.player.AspectRatioMode
import gomeng.dev.stashplayer.core.player.PlaybackEndAction
import gomeng.dev.stashplayer.core.player.SubtitleLanguagePreference
import gomeng.dev.stashplayer.core.player.nextTvSubtitleLanguagePreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvPlaybackSettings(
    repository: StashSettingsRepository,
    aspectRatioMode: AspectRatioMode,
    onCycleAspectRatio: () -> Unit,
    currentSourceLabel: String?,
    canSwitchStream: Boolean,
    onSwitchStream: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resumeEnabled by repository.resumePlaybackEnabled.collectAsState(
        initial = StashSettingsRepository.DEFAULT_RESUME_PLAYBACK_ENABLED,
    )
    val introSkipSeconds by repository.introSkipSeconds.collectAsState(initial = 0)
    val playbackEndAction by repository.playbackEndAction.collectAsState(
        initial = StashSettingsRepository.DEFAULT_PLAYBACK_END_ACTION,
    )
    val subtitleLanguage by repository.subtitleLanguage.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_LANGUAGE,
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

    val subtitleLabel = when (subtitleLanguage) {
        SubtitleLanguagePreference.Auto -> stringResource(R.string.tv_subtitle_auto)
        SubtitleLanguagePreference.Chinese -> stringResource(R.string.tv_subtitle_chinese)
        SubtitleLanguagePreference.Off -> stringResource(R.string.tv_subtitle_off)
        SubtitleLanguagePreference.Korean -> stringResource(
            R.string.tv_subtitle_other,
            stringResource(R.string.settings_subtitle_language_korean_label),
        )
        SubtitleLanguagePreference.English -> stringResource(
            R.string.tv_subtitle_other,
            stringResource(R.string.settings_subtitle_language_english_label),
        )
        SubtitleLanguagePreference.Japanese -> stringResource(
            R.string.tv_subtitle_other,
            stringResource(R.string.settings_subtitle_language_japanese_label),
        )
        SubtitleLanguagePreference.Russian -> stringResource(
            R.string.tv_subtitle_other,
            stringResource(R.string.settings_subtitle_language_russian_label),
        )
        SubtitleLanguagePreference.Spanish -> stringResource(
            R.string.tv_subtitle_other,
            stringResource(R.string.settings_subtitle_language_spanish_label),
        )
    }

    Surface(
        modifier = modifier
            .widthIn(min = 420.dp, max = 520.dp)
            .fillMaxHeight(),
        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
        color = Color(0xE6111620),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.tv_playback_settings), style = MaterialTheme.typography.headlineSmall)

            TvButton(
                label = stringResource(if (resumeEnabled) R.string.tv_resume_enabled_on else R.string.tv_resume_enabled_off),
                onClick = { scope.launch { repository.setResumePlaybackEnabled(!resumeEnabled) } },
                modifier = Modifier.focusRequester(firstFocus),
                selected = resumeEnabled,
                translucent = true,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tv_intro_skip_value, introSkipSeconds))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvButton("−10s", onClick = { saveIntroSkip(introSkipSeconds - 10) }, enabled = introSkipSeconds > 0, translucent = true)
                    TvButton("−1s", onClick = { saveIntroSkip(introSkipSeconds - 1) }, enabled = introSkipSeconds > 0, translucent = true)
                    TvButton("+1s", onClick = { saveIntroSkip(introSkipSeconds + 1) }, translucent = true)
                    TvButton("+10s", onClick = { saveIntroSkip(introSkipSeconds + 10) }, translucent = true)
                    TvButton(
                        stringResource(R.string.tv_intro_skip_reset),
                        onClick = { saveIntroSkip(0) },
                        enabled = introSkipSeconds > 0,
                        translucent = true,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tv_playback_end_label, endActionLabel))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        PlaybackEndAction.Stop to R.string.tv_playback_end_stop,
                        PlaybackEndAction.Repeat to R.string.tv_playback_end_repeat,
                        PlaybackEndAction.PlayNext to R.string.tv_playback_end_next,
                    ).forEach { (action, labelRes) ->
                        TvButton(
                            label = stringResource(labelRes),
                            onClick = { scope.launch { repository.setPlaybackEndAction(action) } },
                            selected = playbackEndAction == action,
                            translucent = true,
                        )
                    }
                }
            }

            TvButton(
                label = stringResource(
                    when (aspectRatioMode) {
                        AspectRatioMode.Fit -> R.string.tv_aspect_fit
                        AspectRatioMode.Stretch -> R.string.tv_aspect_stretch
                        AspectRatioMode.Crop -> R.string.tv_aspect_crop
                    },
                ),
                onClick = onCycleAspectRatio,
                translucent = true,
            )

            TvButton(
                label = subtitleLabel,
                onClick = {
                    scope.launch {
                        repository.setSubtitleLanguage(nextTvSubtitleLanguagePreference(subtitleLanguage))
                    }
                },
                translucent = true,
            )

            if (canSwitchStream) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    currentSourceLabel?.takeIf { it.isNotBlank() }?.let { label ->
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
                    }
                    TvButton(
                        label = stringResource(R.string.tv_switch_stream),
                        onClick = onSwitchStream,
                        translucent = true,
                    )
                }
            }

            TvButton(stringResource(R.string.tv_back), onClick = onBack, translucent = true)
        }
    }
}
