package gomeng.dev.stashplayer.core.player

fun nextTvSubtitleLanguagePreference(
    current: SubtitleLanguagePreference,
): SubtitleLanguagePreference = when (current) {
    SubtitleLanguagePreference.Auto -> SubtitleLanguagePreference.Chinese
    SubtitleLanguagePreference.Chinese -> SubtitleLanguagePreference.Off
    SubtitleLanguagePreference.Off -> SubtitleLanguagePreference.Auto
    SubtitleLanguagePreference.Korean,
    SubtitleLanguagePreference.English,
    SubtitleLanguagePreference.Japanese,
    SubtitleLanguagePreference.Russian,
    SubtitleLanguagePreference.Spanish,
    -> SubtitleLanguagePreference.Auto
}
