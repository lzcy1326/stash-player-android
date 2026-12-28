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
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_DEFAULT
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_MAX
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_MIN
import gomeng.dev.stashplayer.core.player.SubtitleLanguagePreference
import gomeng.dev.stashplayer.core.player.SubtitlePosition
import gomeng.dev.stashplayer.core.player.SubtitleTextAlignment
import gomeng.dev.stashplayer.core.player.coerceSubtitleFontScale
import gomeng.dev.stashplayer.core.player.stepSubtitleFontScale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    val subtitleFontScale by repository.subtitleFontScale.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_FONT_SCALE,
    )
    val subtitlePosition by repository.subtitlePosition.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_POSITION,
    )
    val subtitleTextAlignment by repository.subtitleTextAlignment.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_TEXT_ALIGNMENT,
    )
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
    BackHandler(onBack = onBack)

    fun saveIntroSkip(next: Int) {
        scope.launch { repository.setIntroSkipSeconds(next.coerceAtLeast(0)) }
    }

    fun saveSubtitleFontScale(next: Float) {
        scope.launch { repository.setSubtitleFontScale(coerceSubtitleFontScale(next)) }
    }

    val endActionLabel = stringResource(
        when (playbackEndAction) {
            PlaybackEndAction.Stop -> R.string.tv_playback_end_stop
            PlaybackEndAction.Repeat -> R.string.tv_playback_end_repeat
            PlaybackEndAction.PlayNext -> R.string.tv_playback_end_next
        },
    )
    val normalizedFontScale = coerceSubtitleFontScale(subtitleFontScale)
    val fontScalePercent = (normalizedFontScale * 100f).roundToInt()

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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_subtitle_language_title))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        SubtitleLanguagePreference.Auto to R.string.settings_subtitle_language_auto_label,
                        SubtitleLanguagePreference.Chinese to R.string.settings_subtitle_language_chinese_label,
                        SubtitleLanguagePreference.Off to R.string.settings_subtitle_language_off_label,
                        SubtitleLanguagePreference.English to R.string.settings_subtitle_language_english_label,
                        SubtitleLanguagePreference.Japanese to R.string.settings_subtitle_language_japanese_label,
                        SubtitleLanguagePreference.Korean to R.string.settings_subtitle_language_korean_label,
                        SubtitleLanguagePreference.Russian to R.string.settings_subtitle_language_russian_label,
                        SubtitleLanguagePreference.Spanish to R.string.settings_subtitle_language_spanish_label,
                    ).forEach { (language, labelRes) ->
                        TvButton(
                            label = stringResource(labelRes),
                            onClick = { scope.launch { repository.setSubtitleLanguage(language) } },
                            selected = subtitleLanguage == language,
                            translucent = true,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${stringResource(R.string.settings_subtitle_font_scale_title)} " +
                        "(${stringResource(R.string.settings_subtitle_font_scale_value_format, fontScalePercent)})",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvButton(
                        label = "−10%",
                        onClick = { saveSubtitleFontScale(stepSubtitleFontScale(normalizedFontScale, -0.10f)) },
                        enabled = normalizedFontScale > SUBTITLE_FONT_SCALE_MIN,
                        translucent = true,
                    )
                    TvButton(
                        label = "+10%",
                        onClick = { saveSubtitleFontScale(stepSubtitleFontScale(normalizedFontScale, 0.10f)) },
                        enabled = normalizedFontScale < SUBTITLE_FONT_SCALE_MAX,
                        translucent = true,
                    )
                    TvButton(
                        label = stringResource(R.string.settings_subtitle_font_scale_reset_button),
                        onClick = { saveSubtitleFontScale(SUBTITLE_FONT_SCALE_DEFAULT) },
                        enabled = normalizedFontScale != SUBTITLE_FONT_SCALE_DEFAULT,
                        translucent = true,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_subtitle_position_title))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        SubtitlePosition.Bottom to R.string.settings_subtitle_position_bottom_label,
                        SubtitlePosition.Middle to R.string.settings_subtitle_position_middle_label,
                        SubtitlePosition.Top to R.string.settings_subtitle_position_top_label,
                    ).forEach { (position, labelRes) ->
                        TvButton(
                            label = stringResource(labelRes),
                            onClick = { scope.launch { repository.setSubtitlePosition(position) } },
                            selected = subtitlePosition == position,
                            translucent = true,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_subtitle_text_alignment_title))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        SubtitleTextAlignment.Start to R.string.settings_subtitle_text_alignment_start_label,
                        SubtitleTextAlignment.Center to R.string.settings_subtitle_text_alignment_center_label,
                        SubtitleTextAlignment.End to R.string.settings_subtitle_text_alignment_end_label,
                    ).forEach { (alignment, labelRes) ->
                        TvButton(
                            label = stringResource(labelRes),
                            onClick = { scope.launch { repository.setSubtitleTextAlignment(alignment) } },
                            selected = subtitleTextAlignment == alignment,
                            translucent = true,
                        )
                    }
                }
            }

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
