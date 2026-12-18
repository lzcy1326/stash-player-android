package gomeng.dev.stashplayer.core.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class ScenePreviewFocusTest {
    private val viewport = Rect(0f, 0f, 320f, 480f)

    @Test
    fun closestRowPreviewsLeftThenRightEvenWhenRegisteredInReverseOrder() {
        assertEquals(
            listOf("left", "right"),
            focusedScenePreviewRow(
                viewport,
                linkedMapOf("right" to card(165f, 190f), "top" to card(0f, 40f), "left" to card(0f, 190f)),
            ),
        )
    }

    @Test
    fun anUnavailableCoverDoesNotBlockTheOtherCoverInTheSameRow() {
        assertEquals(
            listOf("right"),
            focusedScenePreviewRow(
                viewport,
                mapOf("left" to card(0f, 190f, false), "right" to card(165f, 190f)),
            ),
        )
    }

    @Test
    fun clippedCoversAndOtherRowsDoNotTakeOverTheFocusedRow() {
        val clipped = card(165f, 190f).copy(visible = Rect(165f, 190f, 215f, 290f))
        assertEquals(
            emptyList<String>(),
            focusedScenePreviewRow(
                viewport,
                mapOf("left" to card(0f, 190f, false), "clipped" to clipped, "top" to card(0f, 40f)),
            ),
        )
    }

    private fun card(left: Float, top: Float, canPreview: Boolean = true): ScenePreviewBounds {
        val bounds = Rect(left, top, left + 150f, top + 100f)
        return ScenePreviewBounds(bounds, bounds, canPreview)
    }

    @Test
    fun sourceOrderPrefersHardwareVideoThenWebpFallback() {
        assertEquals(
            listOf(ScenePreviewSourceKind.Video, ScenePreviewSourceKind.Webp),
            resolveScenePreviewSourceOrder(hasVideoUrl = true, hasWebpUrl = true),
        )
        assertEquals(
            listOf(ScenePreviewSourceKind.Video),
            resolveScenePreviewSourceOrder(hasVideoUrl = true, hasWebpUrl = false),
        )
        assertEquals(
            listOf(ScenePreviewSourceKind.Webp),
            resolveScenePreviewSourceOrder(hasVideoUrl = false, hasWebpUrl = true),
        )
        assertEquals(
            emptyList<ScenePreviewSourceKind>(),
            resolveScenePreviewSourceOrder(hasVideoUrl = false, hasWebpUrl = false),
        )
    }
}
