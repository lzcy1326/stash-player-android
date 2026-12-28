package gomeng.dev.stashplayer.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.player.AspectRatioMode
import gomeng.dev.stashplayer.core.player.PlaybackOrientationMode
import gomeng.dev.stashplayer.core.player.PlayerSeparatedPlaybackOptionSheet
import gomeng.dev.stashplayer.core.player.PlayerStreamPreferenceOption
import gomeng.dev.stashplayer.core.player.PlayerStreamSourceOption
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_DEFAULT
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_MAX
import gomeng.dev.stashplayer.core.player.SUBTITLE_FONT_SCALE_MIN
import gomeng.dev.stashplayer.core.player.SubtitleLanguagePreference
import gomeng.dev.stashplayer.core.player.SubtitlePosition
import gomeng.dev.stashplayer.core.player.SubtitleTextAlignment
import gomeng.dev.stashplayer.core.player.buildPlayerAspectRatioQuickOptions
import gomeng.dev.stashplayer.core.player.buildPlayerPlaybackSpeedQuickOptions
import gomeng.dev.stashplayer.core.player.canChoosePlayerStreamSource
import gomeng.dev.stashplayer.core.player.coerceSubtitleFontScale
import gomeng.dev.stashplayer.core.player.playerAspectRatioLabel
import gomeng.dev.stashplayer.core.player.playerPlaybackMenuMaxHeightDp
import gomeng.dev.stashplayer.core.player.playerPlaybackModeLabel
import gomeng.dev.stashplayer.core.player.playerPlaybackSpeedLabel
import gomeng.dev.stashplayer.core.player.playerSeparatedPlaybackOptionSheetTitle
import gomeng.dev.stashplayer.core.player.snapSubtitleFontScale
import gomeng.dev.stashplayer.core.ui.designsystem.StashActionPill
import gomeng.dev.stashplayer.core.ui.designsystem.StashBottomSheetContainer
import gomeng.dev.stashplayer.core.ui.designsystem.StashSheetHeader
import gomeng.dev.stashplayer.core.ui.designsystem.StashSheetOptionRow
import gomeng.dev.stashplayer.core.ui.i18n.stashString
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerPlaybackOptionsSheet(
    sheet: PlayerSeparatedPlaybackOptionSheet,
    currentStreamInfoText: String?,
    streamPreferenceOptions: List<PlayerStreamPreferenceOption>,
    streamSourceOptions: List<PlayerStreamSourceOption>,
    playbackSpeed: Float,
    aspectRatioMode: AspectRatioMode,
    playbackOrientationMode: PlaybackOrientationMode,
    introSkipSeconds: Int,
    canShuffleQueue: Boolean,
    shuffleEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenIntroSkip: () -> Unit,
    onSelectStreamSource: (Int) -> Unit,
    onSelectStreamPreference: (String) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectAspectRatioMode: (AspectRatioMode) -> Unit,
    onSelectPlaybackOrientationMode: (PlaybackOrientationMode) -> Unit,
    onSelectShuffleEnabled: (Boolean) -> Unit,
    subtitleLanguage: SubtitleLanguagePreference = SubtitleLanguagePreference.default,
    subtitleFontScale: Float = SUBTITLE_FONT_SCALE_DEFAULT,
    subtitlePosition: SubtitlePosition = SubtitlePosition.default,
    subtitleTextAlignment: SubtitleTextAlignment = SubtitleTextAlignment.default,
    onSelectSubtitleLanguage: (SubtitleLanguagePreference) -> Unit = {},
    onSelectSubtitleFontScale: (Float) -> Unit = {},
    onSelectSubtitlePosition: (SubtitlePosition) -> Unit = {},
    onSelectSubtitleTextAlignment: (SubtitleTextAlignment) -> Unit = {},
) {
    val optionsScrollState = rememberScrollState()
    val sheetSubtitle = when (sheet) {
        PlayerSeparatedPlaybackOptionSheet.Stream -> currentStreamInfoText
        PlayerSeparatedPlaybackOptionSheet.Speed -> stashString(R.string.auto_kr_0459, playerPlaybackSpeedLabel(playbackSpeed))
        PlayerSeparatedPlaybackOptionSheet.AspectRatio -> stashString(R.string.auto_kr_0460, playerAspectRatioLabel(aspectRatioMode))
        PlayerSeparatedPlaybackOptionSheet.PlaybackMode -> stashString(R.string.auto_kr_0461, playerPlaybackModeLabel(shuffleEnabled))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        StashBottomSheetContainer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .heightIn(max = playerPlaybackMenuMaxHeightDp().dp)
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(optionsScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StashSheetHeader(
                    title = if (sheet == PlayerSeparatedPlaybackOptionSheet.Stream) stashString(R.string.player_playback_settings_title) else playerSeparatedPlaybackOptionSheetTitle(sheet),
                    subtitle = sheetSubtitle,
                    contentDescription = if (sheet == PlayerSeparatedPlaybackOptionSheet.Stream) stashString(R.string.player_playback_settings_title) else stashString(R.string.auto_kr_0462, playerSeparatedPlaybackOptionSheetTitle(sheet)),
                )
                when (sheet) {
                    PlayerSeparatedPlaybackOptionSheet.Stream -> {
                        Text(stashString(R.string.player_screen_size_section), style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            buildPlayerAspectRatioQuickOptions(aspectRatioMode).forEach { option ->
                                StashActionPill(label = option.label, selected = option.selected, onClick = { onSelectAspectRatioMode(option.mode) })
                            }
                        }
                        Text(stashString(R.string.player_orientation_section), style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                PlaybackOrientationMode.Off to R.string.settings_playback_orientation_off_label,
                                PlaybackOrientationMode.Sensor to R.string.settings_playback_orientation_sensor_label,
                                PlaybackOrientationMode.Landscape to R.string.settings_playback_orientation_landscape_label,
                            ).forEach { (mode, label) ->
                                StashActionPill(label = stashString(label), selected = playbackOrientationMode == mode, onClick = { onSelectPlaybackOrientationMode(mode) })
                            }
                        }
                        StashSheetOptionRow(
                            title = stashString(R.string.player_intro_skip_title),
                            trailingLabel = stashString(R.string.player_intro_skip_badge, introSkipSeconds),
                            selected = introSkipSeconds > 0,
                            contentDescription = stashString(R.string.player_intro_skip_button, introSkipSeconds),
                            onClick = onOpenIntroSkip,
                        )
                        PlayerSubtitleSettingsSection(
                            subtitleLanguage = subtitleLanguage,
                            subtitleFontScale = subtitleFontScale,
                            subtitlePosition = subtitlePosition,
                            subtitleTextAlignment = subtitleTextAlignment,
                            onSelectSubtitleLanguage = onSelectSubtitleLanguage,
                            onSelectSubtitleFontScale = onSelectSubtitleFontScale,
                            onSelectSubtitlePosition = onSelectSubtitlePosition,
                            onSelectSubtitleTextAlignment = onSelectSubtitleTextAlignment,
                        )
                        Text(stashString(R.string.player_stream_section), style = MaterialTheme.typography.titleMedium)
                        streamPreferenceOptions.forEach { option ->
                            StashSheetOptionRow(
                                title = option.title,
                                subtitle = option.subtitle,
                                selected = option.selected,
                                enabled = option.enabled,
                                onClick = { onSelectStreamPreference(option.id) },
                            )
                        }
                        if (canChoosePlayerStreamSource(streamSourceOptions.size)) {
                            Text(stashString(R.string.auto_kr_0186), style = MaterialTheme.typography.titleMedium)
                            streamSourceOptions.forEach { option ->
                                StashSheetOptionRow(
                                    title = option.title,
                                    subtitle = option.subtitle,
                                    leadingLabel = "#${option.index + 1}",
                                    selected = option.selected,
                                    onClick = { onSelectStreamSource(option.index) },
                                )
                            }
                        }
                    }
                    PlayerSeparatedPlaybackOptionSheet.Speed -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            buildPlayerPlaybackSpeedQuickOptions(playbackSpeed).forEach { option ->
                                StashActionPill(
                                    label = option.label,
                                    selected = option.selected,
                                    onClick = { onSelectPlaybackSpeed(option.speed) },
                                )
                            }
                        }
                    }
                    PlayerSeparatedPlaybackOptionSheet.AspectRatio -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            buildPlayerAspectRatioQuickOptions(aspectRatioMode).forEach { option ->
                                StashActionPill(
                                    label = option.label,
                                    selected = option.selected,
                                    onClick = { onSelectAspectRatioMode(option.mode) },
                                )
                            }
                        }
                    }
                    PlayerSeparatedPlaybackOptionSheet.PlaybackMode -> {
                        StashSheetOptionRow(
                            title = stashString(R.string.auto_kr_0216),
                            subtitle = stashString(R.string.auto_kr_0463),
                            selected = !shuffleEnabled,
                            enabled = true,
                            onClick = { onSelectShuffleEnabled(false) },
                        )
                        StashSheetOptionRow(
                            title = stashString(R.string.auto_kr_0215),
                            subtitle = if (canShuffleQueue) {
                                stashString(R.string.auto_kr_0464)
                            } else {
                                stashString(R.string.auto_kr_0465)
                            },
                            selected = shuffleEnabled,
                            enabled = canShuffleQueue,
                            onClick = { onSelectShuffleEnabled(true) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerSubtitleSettingsSection(
    subtitleLanguage: SubtitleLanguagePreference,
    subtitleFontScale: Float,
    subtitlePosition: SubtitlePosition,
    subtitleTextAlignment: SubtitleTextAlignment,
    onSelectSubtitleLanguage: (SubtitleLanguagePreference) -> Unit,
    onSelectSubtitleFontScale: (Float) -> Unit,
    onSelectSubtitlePosition: (SubtitlePosition) -> Unit,
    onSelectSubtitleTextAlignment: (SubtitleTextAlignment) -> Unit,
) {
    var sliderValue by remember { mutableFloatStateOf(coerceSubtitleFontScale(subtitleFontScale)) }
    LaunchedEffect(subtitleFontScale) {
        sliderValue = coerceSubtitleFontScale(subtitleFontScale)
    }
    val previewPercent = (coerceSubtitleFontScale(sliderValue) * 100f).roundToInt()

    Text(stashString(R.string.settings_subtitle_language_title), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            StashActionPill(
                label = stashString(labelRes),
                selected = subtitleLanguage == language,
                onClick = { onSelectSubtitleLanguage(language) },
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stashString(R.string.settings_subtitle_font_scale_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stashString(R.string.settings_subtitle_font_scale_value_format, previewPercent),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (coerceSubtitleFontScale(subtitleFontScale) != SUBTITLE_FONT_SCALE_DEFAULT) {
            TextButton(
                onClick = {
                    sliderValue = SUBTITLE_FONT_SCALE_DEFAULT
                    onSelectSubtitleFontScale(SUBTITLE_FONT_SCALE_DEFAULT)
                },
            ) {
                Text(stashString(R.string.settings_subtitle_font_scale_reset_button))
            }
        }
    }
    Slider(
        value = sliderValue,
        onValueChange = { raw ->
            val snapped = snapSubtitleFontScale(raw, step = 0.05f)
            if (snapped != sliderValue) {
                sliderValue = snapped
                onSelectSubtitleFontScale(snapped)
            }
        },
        valueRange = SUBTITLE_FONT_SCALE_MIN..SUBTITLE_FONT_SCALE_MAX,
        steps = 24,
    )

    Text(stashString(R.string.settings_subtitle_position_title), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            SubtitlePosition.Bottom to R.string.settings_subtitle_position_bottom_label,
            SubtitlePosition.Middle to R.string.settings_subtitle_position_middle_label,
            SubtitlePosition.Top to R.string.settings_subtitle_position_top_label,
        ).forEach { (position, labelRes) ->
            StashActionPill(
                label = stashString(labelRes),
                selected = subtitlePosition == position,
                onClick = { onSelectSubtitlePosition(position) },
            )
        }
    }

    Text(stashString(R.string.settings_subtitle_text_alignment_title), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            SubtitleTextAlignment.Start to R.string.settings_subtitle_text_alignment_start_label,
            SubtitleTextAlignment.Center to R.string.settings_subtitle_text_alignment_center_label,
            SubtitleTextAlignment.End to R.string.settings_subtitle_text_alignment_end_label,
        ).forEach { (alignment, labelRes) ->
            StashActionPill(
                label = stashString(labelRes),
                selected = subtitleTextAlignment == alignment,
                onClick = { onSelectSubtitleTextAlignment(alignment) },
            )
        }
    }
}
