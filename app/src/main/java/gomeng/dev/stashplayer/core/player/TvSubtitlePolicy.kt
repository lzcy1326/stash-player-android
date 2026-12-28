package gomeng.dev.stashplayer.core.player

import kotlin.math.roundToInt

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

fun snapSubtitleFontScale(
    rawScale: Float,
    step: Float = 0.05f,
): Float {
    val safeStep = if (step > 0f) step else 0.05f
    val coerced = coerceSubtitleFontScale(rawScale)
    val snapped = ((coerced / safeStep).roundToInt() * safeStep)
    return coerceSubtitleFontScale((snapped * 100f).roundToInt() / 100f)
}

fun stepSubtitleFontScale(
    current: Float,
    delta: Float,
): Float {
    val next = coerceSubtitleFontScale(current) + delta
    return snapSubtitleFontScale(next, step = 0.05f)
}
