package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPresentationRouteStateTest {
    @Test
    fun deviceLandscapePromotesWatchPageToFullscreen() {
        val state = PlayerPresentationRouteState
            .initial(PlayerPresentationMode.WatchPage)
            .forDeviceLandscape(isLandscape = true)

        assertEquals(PlayerPresentationMode.Fullscreen, state.targetMode)
        assertTrue(state.landscapeAutoFullscreen)
    }

    @Test
    fun returningToPortraitRestoresWatchPageForAutomaticFullscreen() {
        val state = PlayerPresentationRouteState
            .initial(PlayerPresentationMode.WatchPage)
            .forDeviceLandscape(isLandscape = true)
            .forDeviceLandscape(isLandscape = false)

        assertEquals(PlayerPresentationMode.WatchPage, state.targetMode)
        assertFalse(state.landscapeAutoFullscreen)
    }

    @Test
    fun fullscreenBackAlwaysReturnsToWatchPageInsteadOfExitingPlayer() {
        assertFalse(shouldExitPlayerFromFullscreenBack(fullscreenPlayerActive = true, isLandscape = true))
        assertFalse(shouldExitPlayerFromFullscreenBack(fullscreenPlayerActive = true, isLandscape = false))
        assertFalse(shouldExitPlayerFromFullscreenBack(fullscreenPlayerActive = false, isLandscape = false))
    }

    @Test
    fun buildPlayerOverlayTitleOmitsStreamSourceAndFoldLayout() {
        assertEquals(
            "Sample Title",
            buildPlayerOverlayTitle(
                streamTitle = "Sample Title",
                sourceLabel = "Direct stream",
                isFoldLikeLayout = true,
            ),
        )
    }

    @Test
    fun settledWatchPageOverlayHasZeroVerticalTranslation() {
        val motion = buildPlayerPresentationMotionState(
            transitionProgress = 0f,
            maxWatchPageContentTranslationYPx = 360f,
        )
        assertTrue(motion.fullscreenChromeTranslationYPx > 0f)
        assertEquals(
            0f,
            resolvePlayerPresentationOverlayTranslationYPx(
                motionState = motion,
                fullscreenPlayerActive = false,
                presentationDragActive = false,
            ),
            0.001f,
        )
        assertEquals(
            motion.fullscreenChromeTranslationYPx,
            resolvePlayerPresentationOverlayTranslationYPx(
                motionState = motion,
                fullscreenPlayerActive = false,
                presentationDragActive = true,
            ),
            0.001f,
        )
    }
}
