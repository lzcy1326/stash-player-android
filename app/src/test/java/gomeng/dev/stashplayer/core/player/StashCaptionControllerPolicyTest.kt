package gomeng.dev.stashplayer.core.player

import androidx.media3.common.MimeTypes
import gomeng.dev.stashplayer.core.network.StashCaptionTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StashCaptionControllerPolicyTest {

    @Test
    fun stashCaptionMimeTypeReturnsTextVttForAnyNonBlankCaptionType() {
        assertEquals(MimeTypes.TEXT_VTT, stashCaptionMimeType("srt"))
        assertEquals(MimeTypes.TEXT_VTT, stashCaptionMimeType("SRT"))
        assertEquals(MimeTypes.TEXT_VTT, stashCaptionMimeType("vtt"))
        assertEquals(MimeTypes.TEXT_VTT, stashCaptionMimeType(" VTT "))
        assertNull(stashCaptionMimeType(""))
        assertNull(stashCaptionMimeType("   "))
        assertNull(stashCaptionMimeType(null))
    }

    @Test
    fun matchesStashCaptionTrackIdentifierSupportsExactPrefixedIdAndLabel() {
        val targetId = "stash-caption:0:zh:srt"

        assertTrue(
            matchesStashCaptionTrackIdentifier(
                formatId = targetId,
                formatLabel = null,
                targetTrackId = targetId,
            ),
        )
        assertTrue(
            matchesStashCaptionTrackIdentifier(
                formatId = "1:$targetId",
                formatLabel = null,
                targetTrackId = targetId,
            ),
        )
        assertTrue(
            matchesStashCaptionTrackIdentifier(
                formatId = "different-id",
                formatLabel = targetId,
                targetTrackId = targetId,
            ),
        )

        assertFalse(
            matchesStashCaptionTrackIdentifier(
                formatId = "1:stash-caption:1:zh:srt",
                formatLabel = "stash-caption:1:zh:srt",
                targetTrackId = targetId,
            ),
        )
        assertFalse(
            matchesStashCaptionTrackIdentifier(
                formatId = "x$targetId",
                formatLabel = null,
                targetTrackId = targetId,
            ),
        )
        assertFalse(
            matchesStashCaptionTrackIdentifier(
                formatId = null,
                formatLabel = null,
                targetTrackId = targetId,
            ),
        )
        assertFalse(
            matchesStashCaptionTrackIdentifier(
                formatId = targetId,
                formatLabel = targetId,
                targetTrackId = "",
            ),
        )
    }

    @Test
    fun normalizedMediaLanguageOrNullMapsUnspecified00ToNullAndChineseToZh() {
        val unspecified = StashCaptionTrack(
            languageCode = "00",
            captionType = "srt",
            url = "file:///cache/0.vtt",
        )
        val chinese = StashCaptionTrack(
            languageCode = "zh",
            captionType = "srt",
            url = "file:///cache/1.vtt",
        )

        assertNull(unspecified.normalizedMediaLanguageOrNull())
        assertEquals("zh", chinese.normalizedMediaLanguageOrNull())
    }
}
