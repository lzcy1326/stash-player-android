package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerV5PolicyTest {

    @Test
    fun precisionSeek_appliesThreeTierDivisorsAndClampsFraction() {
        assertEquals(1, precisionDivisor(0f))
        assertEquals(1, precisionDivisor(39.9f))
        assertEquals(4, precisionDivisor(40f))
        assertEquals(4, precisionDivisor(87.9f))
        assertEquals(16, precisionDivisor(88f))

        assertEquals(0.6f, precisionSeek(0.5f, 0.1f, liftDp = 0f), 0.0001f)
        assertEquals(0.525f, precisionSeek(0.5f, 0.1f, liftDp = 45f), 0.0001f)
        assertEquals(0.50625f, precisionSeek(0.5f, 0.1f, liftDp = 100f), 0.0001f)
        assertEquals(1f, precisionSeek(0.95f, 0.5f, liftDp = 0f), 0.0001f)
        assertEquals(0f, precisionSeek(0.05f, -0.5f, liftDp = 0f), 0.0001f)
    }

    @Test
    fun shouldOfferSeekUndo_triggersAtThirtySecondsOrMore() {
        assertFalse(shouldOfferSeekUndo(fromMs = 10_000L, targetMs = 39_999L))
        assertTrue(shouldOfferSeekUndo(fromMs = 10_000L, targetMs = 40_000L))
        assertTrue(shouldOfferSeekUndo(fromMs = 90_000L, targetMs = 60_000L))
    }

    @Test
    fun videoZoom_clampsScaleAndPanWithinFittedBoundsAndResetsAtOne() {
        val zoomed = VideoZoom().transform(
            factor = 2f,
            dx = 5_000f,
            dy = -5_000f,
            focusX = 0f,
            focusY = 0f,
            width = 1_000f,
            height = 500f,
            contentAspect = 16f / 9f,
            mode = AspectRatioMode.Fit,
        )
        assertEquals(2f, zoomed.scale, 0.0001f)
        // fittedWidth = min(1000, 500 * 16/9) = 888.8889; maxX = (2 * 888.8889 - 1000) / 2 = 388.8889
        assertEquals(388.8889f, zoomed.x, 0.5f)
        // fittedHeight = 500; maxY = (2 * 500 - 500) / 2 = 250
        assertEquals(-250f, zoomed.y, 0.5f)

        val capped = zoomed.transform(
            factor = 10f,
            dx = 0f,
            dy = 0f,
            focusX = 0f,
            focusY = 0f,
            width = 1_000f,
            height = 500f,
            contentAspect = 16f / 9f,
            mode = AspectRatioMode.Stretch,
        )
        assertEquals(4f, capped.scale, 0.0001f)

        val reset = zoomed.transform(
            factor = 0.5f,
            dx = 20f,
            dy = 20f,
            focusX = 0f,
            focusY = 0f,
            width = 1_000f,
            height = 500f,
            contentAspect = 16f / 9f,
            mode = AspectRatioMode.Fit,
        )
        assertEquals(VideoZoom(), reset)
    }
}
