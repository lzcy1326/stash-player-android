package gomeng.dev.stashplayer.feature.home

import gomeng.dev.stashplayer.core.model.SceneCardModel
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeHeroSubtitleTest {

    @Test
    fun homeHeroSubtitle_prefersStudioCodeOverStashPlaceholder() {
        val scene = SceneCardModel(
            id = "1",
            title = "Sample",
            durationText = "3:45:56",
            studio = "Stash",
            progress = 0.2f,
            studioCode = "SNOS-325",
        )
        assertEquals("SNOS-325 · 3:45:56", homeHeroSubtitle(scene))
    }

    @Test
    fun homeHeroSubtitle_omitsMeaninglessStashFallbackWhenNoCode() {
        val scene = SceneCardModel(
            id = "2",
            title = "Sample",
            durationText = "3:45:56",
            studio = "Stash",
            progress = 0f,
            studioCode = null,
        )
        assertEquals("3:45:56", homeHeroSubtitle(scene))
    }

    @Test
    fun homeHeroSubtitle_fallsBackToRealStudioWhenNoCode() {
        val scene = SceneCardModel(
            id = "3",
            title = "Sample",
            durationText = "1:20:00",
            studio = "S1 NO.1 STYLE",
            progress = 0f,
            studioCode = null,
        )
        assertEquals("S1 NO.1 STYLE · 1:20:00", homeHeroSubtitle(scene))
    }

    @Test
    fun enrichHomeHeroScene_fillsStudioCodeFromServerScenes() {
        val historyHero = SceneCardModel(
            id = "42",
            title = "Sample",
            durationText = "3:45:56",
            studio = "Stash",
            progress = 0.5f,
            studioCode = null,
        )
        val serverScene = historyHero.copy(studio = "S1", studioCode = "SNOS-325")
        val enriched = enrichHomeHeroScene(historyHero, listOf(serverScene))

        assertEquals("SNOS-325", enriched.studioCode)
        assertEquals("S1", enriched.studio)
        assertEquals("SNOS-325 · 3:45:56", homeHeroSubtitle(enriched))
    }
}
