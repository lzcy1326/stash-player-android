package gomeng.dev.stashplayer.core.player

import gomeng.dev.stashplayer.core.network.StashCaptionTrack
import java.util.Locale

fun shouldPausePlayerForLifecycleStop(backgroundPlaybackEnabled: Boolean): Boolean =
    !backgroundPlaybackEnabled

fun shouldExposePictureInPictureButton(
    pictureInPictureEnabled: Boolean,
    pictureInPictureSupported: Boolean,
): Boolean = pictureInPictureEnabled && pictureInPictureSupported

fun shouldEnterPictureInPictureOnUserLeave(
    pictureInPictureEnabled: Boolean,
    pictureInPictureSupported: Boolean,
    playerRouteActive: Boolean,
    playbackReady: Boolean,
    locked: Boolean,
    modalSurfaceOpen: Boolean,
    playing: Boolean = true,
): Boolean =
    pictureInPictureEnabled &&
        pictureInPictureSupported &&
        playerRouteActive &&
        playbackReady &&
        playing &&
        !locked &&
        !modalSurfaceOpen

enum class PictureInPictureActionType {
    Previous,
    PlayPause,
    Next,
}

fun buildPictureInPictureActionTypes(
    canPlayPrevious: Boolean,
    canPlayNext: Boolean,
): List<PictureInPictureActionType> = buildList {
    if (canPlayPrevious) add(PictureInPictureActionType.Previous)
    add(PictureInPictureActionType.PlayPause)
    if (canPlayNext) add(PictureInPictureActionType.Next)
}

fun subtitleTrackLanguageCode(
    preference: SubtitleLanguagePreference,
    locale: Locale = Locale.getDefault(),
): String? = when (preference) {
    SubtitleLanguagePreference.Auto -> locale.language.takeIf { it.isNotBlank() }
    SubtitleLanguagePreference.Off -> null
    else -> preference.mediaLanguageCode
}

fun shouldDisableSubtitleTrack(preference: SubtitleLanguagePreference): Boolean =
    preference == SubtitleLanguagePreference.Off

fun buildStashCaptionTrackId(
    index: Int,
    track: StashCaptionTrack,
): String = "stash-caption:$index:${track.languageCode}:${track.captionType}"

fun StashCaptionTrack.normalizedMediaLanguageOrNull(): String? =
    normalizeCaptionLanguageCode(languageCode)

fun resolvePreferredStashCaptionTrack(
    tracks: List<StashCaptionTrack>,
    preference: SubtitleLanguagePreference,
    locale: Locale = Locale.getDefault(),
): StashCaptionTrack? {
    if (preference == SubtitleLanguagePreference.Off || tracks.isEmpty()) return null
    return when (preference) {
        SubtitleLanguagePreference.Auto -> {
            val systemLanguage = normalizeCaptionLanguageCode(locale.language)
            systemLanguage?.let { selectBestTrackForLanguage(tracks, it) }
                ?: (if (systemLanguage != "zh") selectBestTrackForLanguage(tracks, "zh") else null)
                ?: tracks.first()
        }
        SubtitleLanguagePreference.Off -> null
        else -> {
            val requestedLanguage = preference.mediaLanguageCode
            requestedLanguage?.let { selectBestTrackForLanguage(tracks, it) }
                ?: tracks.first()
        }
    }
}

private fun selectBestTrackForLanguage(
    tracks: List<StashCaptionTrack>,
    targetLanguage: String,
): StashCaptionTrack? {
    val normalizedTarget = normalizeCaptionLanguageCode(targetLanguage) ?: return null
    val matches = tracks.withIndex().filter { (_, track) ->
        track.normalizedMediaLanguageOrNull() == normalizedTarget
    }
    if (matches.isEmpty()) return null
    return matches.minWith(
        compareBy<IndexedValue<StashCaptionTrack>>(
            { (_, track) ->
                if (normalizedTarget == "zh") {
                    chineseLanguageSubTier(track.languageCode)
                } else {
                    0
                }
            },
            { (_, track) -> captionFormatRank(track.captionType) },
            { (index, _) -> index },
        ),
    ).value
}

private fun extractPrimaryLanguageToken(rawCode: String?): String? {
    val trimmed = rawCode?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (trimmed.isEmpty() || trimmed == "00") return null
    val primary = trimmed.substringBefore('-').substringBefore('_')
    if (primary.isEmpty() || primary == "00") return null
    return primary
}

private fun normalizeCaptionLanguageCode(rawCode: String?): String? {
    val primary = extractPrimaryLanguageToken(rawCode) ?: return null
    return when (primary) {
        "zh", "chi", "zho", "chs", "cht" -> "zh"
        "en", "eng" -> "en"
        "ja", "jpn", "jp" -> "ja"
        "ko", "kor", "kr" -> "ko"
        "ru", "rus" -> "ru"
        "es", "spa" -> "es"
        else -> primary
    }
}

private fun chineseLanguageSubTier(rawCode: String?): Int = when (extractPrimaryLanguageToken(rawCode)) {
    "zh", "chi", "zho" -> 0
    "chs", "cht" -> 1
    else -> 2
}

private fun captionFormatRank(captionType: String): Int = when (captionType.trim().lowercase(Locale.ROOT)) {
    "vtt" -> 0
    "srt" -> 1
    else -> 2
}
