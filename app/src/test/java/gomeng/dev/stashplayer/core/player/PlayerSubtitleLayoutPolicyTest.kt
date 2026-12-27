package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSubtitleLayoutPolicyTest {
    @Test
    fun portraitWatchPageHidesOnSeekPreviewAndClearsCompactControls() {
        val withControls = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = false,
            isFullscreenOrLandscape = false,
            showBottomControls = true,
            showTopControls = true,
            measuredBottomControlsHeightDp = 42f,
        )
        assertTrue(withControls.visible)
        assertEquals(14f, withControls.baseFontSizeSp, 0.01f)
        assertEquals(16f, withControls.horizontalPaddingDp, 0.01f)
        assertEquals(56f, withControls.topPaddingDp, 0.01f)
        assertEquals(52f, withControls.bottomPaddingDp, 0.01f)

        val cleanWatch = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = false,
            isFullscreenOrLandscape = false,
            showBottomControls = false,
            showTopControls = false,
            measuredBottomControlsHeightDp = 42f,
        )
        assertTrue(cleanWatch.visible)
        assertEquals(12f, cleanWatch.bottomPaddingDp, 0.01f)
        assertEquals(12f, cleanWatch.topPaddingDp, 0.01f)

        val seeking = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = true,
            isFullscreenOrLandscape = false,
            showBottomControls = true,
            showTopControls = true,
            measuredBottomControlsHeightDp = 42f,
        )
        assertFalse(seeking.visible)
    }

    @Test
    fun landscapeUsesMeasuredBottomControlsHeightPlusMargin() {
        val tallerNavBar = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = false,
            isFullscreenOrLandscape = true,
            showBottomControls = true,
            showTopControls = true,
            measuredBottomControlsHeightDp = 124f,
        )
        assertTrue(tallerNavBar.visible)
        assertEquals(18f, tallerNavBar.baseFontSizeSp, 0.01f)
        assertEquals(40f, tallerNavBar.horizontalPaddingDp, 0.01f)
        assertEquals(76f, tallerNavBar.topPaddingDp, 0.01f)
        assertEquals(136f, tallerNavBar.bottomPaddingDp, 0.01f)

        val beforeMeasure = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = false,
            isFullscreenOrLandscape = true,
            showBottomControls = true,
            showTopControls = true,
            measuredBottomControlsHeightDp = 0f,
        )
        assertEquals(108f, beforeMeasure.bottomPaddingDp, 0.01f)

        val cleanLandscape = resolvePhoneSubtitleLayoutMetrics(
            pictureInPictureActive = false,
            seekPreviewActive = false,
            isFullscreenOrLandscape = true,
            showBottomControls = false,
            showTopControls = false,
            measuredBottomControlsHeightDp = 124f,
        )
        assertEquals(24f, cleanLandscape.bottomPaddingDp, 0.01f)
    }

    @Test
    fun tvClearsControlsAndStartupHintAndHidesDuringPreview() {
        val withControls = resolveTvSubtitleLayoutMetrics(
            previewActive = false,
            hasError = false,
            closing = false,
            showBottomControls = true,
            showTopControls = true,
            showStartupHint = false,
            measuredBottomControlsHeightDp = 132f,
        )
        assertTrue(withControls.visible)
        assertEquals(22f, withControls.baseFontSizeSp, 0.01f)
        assertEquals(148f, withControls.bottomPaddingDp, 0.01f)
        assertEquals(84f, withControls.topPaddingDp, 0.01f)

        val withHint = resolveTvSubtitleLayoutMetrics(
            previewActive = false,
            hasError = false,
            closing = false,
            showBottomControls = false,
            showTopControls = false,
            showStartupHint = true,
            measuredBottomControlsHeightDp = 0f,
        )
        assertEquals(96f, withHint.bottomPaddingDp, 0.01f)

        val cleanWatch = resolveTvSubtitleLayoutMetrics(
            previewActive = false,
            hasError = false,
            closing = false,
            showBottomControls = false,
            showTopControls = false,
            showStartupHint = false,
            measuredBottomControlsHeightDp = 0f,
        )
        assertEquals(36f, cleanWatch.bottomPaddingDp, 0.01f)

        val previewing = resolveTvSubtitleLayoutMetrics(
            previewActive = true,
            hasError = false,
            closing = false,
            showBottomControls = false,
            showTopControls = false,
            showStartupHint = false,
            measuredBottomControlsHeightDp = 0f,
        )
        assertFalse(previewing.visible)
    }
}
