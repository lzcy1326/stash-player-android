package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPlaybackSpeedTest {
    @Test
    fun speedOptionsAreOrderedDescendingFourSteps() {
        assertEquals(listOf(2.0f, 1.5f, 1.0f, 0.5f), PLAYER_PLAYBACK_SPEED_OPTIONS)
    }

    @Test
    fun speedFormatterUsesOneDecimalPlaceForStandardSteps() {
        assertEquals("2.0", formatPlayerPlaybackSpeed(2.0f))
        assertEquals("1.5", formatPlayerPlaybackSpeed(1.5f))
        assertEquals("1.0", formatPlayerPlaybackSpeed(1.0f))
        assertEquals("0.5", formatPlayerPlaybackSpeed(0.5f))
    }

    @Test
    fun autoHideRequiresPlayingUnlockedAndNoTransientOverlay() {
        assertTrue(
            shouldAutoHidePlayerControls(
                controlsVisible = true,
                locked = false,
                isPlaying = true,
                hasTransientOverlay = false,
                elapsedSinceInteractionMs = PLAYER_CONTROLS_AUTO_HIDE_MS,
            ),
        )
        assertFalse(
            shouldAutoHidePlayerControls(
                controlsVisible = true,
                locked = false,
                isPlaying = true,
                hasTransientOverlay = true,
                elapsedSinceInteractionMs = PLAYER_CONTROLS_AUTO_HIDE_MS + 1_000L,
            ),
        )
        assertFalse(
            shouldAutoHidePlayerControls(
                controlsVisible = true,
                locked = true,
                isPlaying = true,
                hasTransientOverlay = false,
                elapsedSinceInteractionMs = PLAYER_CONTROLS_AUTO_HIDE_MS + 1_000L,
            ),
        )
    }
}
