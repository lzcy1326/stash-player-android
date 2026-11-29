package gomeng.dev.stashplayer.core.model

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StashExploreFavoritesSortTest {
    @Test
    fun randomSortRefreshesFavoritesWhileKeepingTheFilter() {
        val options = defaultStashExploreSortOptions()
        val random = options.first { it.sort == "random" }
        val regular = options.first { it.sort != "random" }
        val favorites = (1..6).map { SceneCardModel(it.toString(), "Scene $it", "", "", 0f) }
        val state = StashExplorePageState.initial(regular)
            .withVideoFilter(StashVideoFilterState(localFavoriteOnly = true))
        assertEquals(favorites, state.withLocalFavorites(favorites).results)

        val sorted = state.forSort(random, randomSeed = 42).withLocalFavorites(favorites)
        assertEquals(favorites.shuffled(Random(42)), sorted.results)
        assertTrue(sorted.videoFilter.localFavoriteOnly)
        assertFalse(sorted.hasMore)

        val sortedAgain = sorted.forSort(random, randomSeed = 42).withLocalFavorites(favorites)
        assertEquals("random_43", sortedAgain.sortOption.sort)
        assertEquals(favorites.shuffled(Random(43)), sortedAgain.results)
    }
}
