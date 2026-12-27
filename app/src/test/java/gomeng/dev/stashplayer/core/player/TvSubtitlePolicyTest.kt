package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TvSubtitlePolicyTest {
    @Test
    fun `cycles Auto to Chinese to Off and back to Auto`() {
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
    fun `any other saved language preference resets to Auto`() {
        val otherLanguages = listOf(
            SubtitleLanguagePreference.Korean,
            SubtitleLanguagePreference.English,
            SubtitleLanguagePreference.Japanese,
            SubtitleLanguagePreference.Russian,
            SubtitleLanguagePreference.Spanish,
        )
        otherLanguages.forEach { preference ->
            assertEquals(
                "Expected $preference to cycle to Auto",
                SubtitleLanguagePreference.Auto,
                nextTvSubtitleLanguagePreference(preference),
            )
        }
    }

    @Test
    fun `every SubtitleLanguagePreference enum entry maps into the TV cycle`() {
        val tvCycleStates = setOf(
            SubtitleLanguagePreference.Auto,
            SubtitleLanguagePreference.Chinese,
            SubtitleLanguagePreference.Off,
        )
        SubtitleLanguagePreference.entries.forEach { preference ->
            val next = nextTvSubtitleLanguagePreference(preference)
            assertEquals(true, next in tvCycleStates)
        }
    }
}
