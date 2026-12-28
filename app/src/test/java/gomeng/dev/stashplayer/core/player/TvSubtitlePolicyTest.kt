package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TvSubtitlePolicyTest {
    @Test
    fun cyclesAutoToChineseToOffAndBackToAuto() {
        assertEquals(
            SubtitleLanguagePreference.Chinese,
            nextTvSubtitleLanguagePreference(SubtitleLanguagePreference.Auto),
        )
        assertEquals(
            SubtitleLanguagePreference.Off,
            nextTvSubtitleLanguagePreference(SubtitleLanguagePreference.Chinese),
        )
        assertEquals(
            SubtitleLanguagePreference.Auto,
            nextTvSubtitleLanguagePreference(SubtitleLanguagePreference.Off),
        )
    }

    @Test
    fun otherSavedLanguagesCycleBackToAuto() {
        val otherLanguages = listOf(
            SubtitleLanguagePreference.Korean,
            SubtitleLanguagePreference.English,
            SubtitleLanguagePreference.Japanese,
            SubtitleLanguagePreference.Russian,
            SubtitleLanguagePreference.Spanish,
        )
        otherLanguages.forEach { language ->
            assertEquals(
                SubtitleLanguagePreference.Auto,
                nextTvSubtitleLanguagePreference(language),
            )
        }
    }

    @Test
    fun snapsAndStepsSubtitleFontScaleWithinBounds() {
        assertEquals(1.0f, snapSubtitleFontScale(1.01f), 0.001f)
        assertEquals(1.15f, snapSubtitleFontScale(1.14f), 0.001f)
        assertEquals(1.10f, stepSubtitleFontScale(1.0f, 0.10f), 0.001f)
        assertEquals(0.90f, stepSubtitleFontScale(1.0f, -0.10f), 0.001f)
        assertEquals(SUBTITLE_FONT_SCALE_MIN, stepSubtitleFontScale(0.75f, -0.10f), 0.001f)
        assertEquals(SUBTITLE_FONT_SCALE_MAX, stepSubtitleFontScale(1.95f, 0.10f), 0.001f)
    }
}
