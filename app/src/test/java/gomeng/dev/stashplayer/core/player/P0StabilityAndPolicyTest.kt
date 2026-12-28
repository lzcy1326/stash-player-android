package gomeng.dev.stashplayer.core.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Consumer
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import gomeng.dev.stashplayer.core.model.sceneResolutionLabel
import gomeng.dev.stashplayer.core.network.SingleSendBody
import gomeng.dev.stashplayer.core.network.isStashGraphQlMutation
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class P0StabilityAndPolicyTest {

    @Test
    fun videoDecoderRecovery_fallsBackOnceToSoftwareAndResets() {
        val recovery = VideoDecoderRecovery()
        recovery.offered(
            mime = MimeTypes.VIDEO_H265,
            names = listOf("c2.qti.hevc.decoder", "c2.android.hevc.decoder"),
            software = listOf("c2.android.hevc.decoder"),
        )

        assertTrue(recovery.retry(MimeTypes.VIDEO_H265, "c2.qti.hevc.decoder"))
        assertEquals("c2.android.hevc.decoder", recovery.selected(MimeTypes.VIDEO_H265))
        // Must not loop on a second failure.
        assertFalse(recovery.retry(MimeTypes.VIDEO_H265, "c2.android.hevc.decoder"))

        recovery.reset()
        assertNull(recovery.selected(MimeTypes.VIDEO_H265))
    }

    @Test
    fun seekResumeGate_waitsForFrameWhenVisibleAndAllowsTimeoutWhenHidden() {
        val gate = SeekResumeGate(requestedAtMs = 1_000L)

        // Visible video must wait for an actual rendered frame even after timeout.
        assertFalse(gate.canResume(playerReady = true, waitForVideo = true, timedOut = true, visibleVideo = true))
        // Background/hidden playback may proceed after timeout.
        assertTrue(gate.canResume(playerReady = true, waitForVideo = true, timedOut = true, visibleVideo = false))
        // Older frame from before seek does not satisfy gate.
        gate.onFrame(renderTimeMs = 999L)
        assertFalse(gate.canResume(playerReady = true, waitForVideo = true, timedOut = false, visibleVideo = true))
        // New frame satisfies gate.
        gate.onFrame(renderTimeMs = 1_000L)
        assertTrue(gate.canResume(playerReady = true, waitForVideo = true, timedOut = false, visibleVideo = true))
    }

    @Test
    fun playbackSourceIntent_preservesPlayIntentAfterFailedSeekButHonorsPause() {
        val intent = PlaybackSourceIntent()
        intent.failed(isPlaying = false, playWhenReady = false, pendingSeek = true)
        assertTrue(intent.replacement(requested = false))

        intent.clear()
        assertFalse(intent.replacement(requested = false))
        assertTrue(intent.replacement(requested = true))
    }

    @Test
    fun preloadPolicy_scalesTargetBufferWithHeapAndPlayerCount() {
        val mib = 1024L * 1024L
        val smallSingle = stashPlayerPreloadPolicy(maxHeapBytes = 48L * mib, playerCount = 1)
        val smallThreeShorts = stashPlayerPreloadPolicy(maxHeapBytes = 48L * mib, playerCount = 3)
        val largeSingle = stashPlayerPreloadPolicy(maxHeapBytes = 2048L * mib, playerCount = 1)

        assertEquals((6L * mib).toInt(), smallSingle.targetBufferBytes)
        assertFalse(smallSingle.prioritizeTimeOverSizeThresholds)
        assertEquals((2L * mib).toInt(), smallThreeShorts.targetBufferBytes)
        assertEquals((192L * mib).toInt(), largeSingle.targetBufferBytes)
        assertTrue(largeSingle.prioritizeTimeOverSizeThresholds)
    }

    @Test
    fun subtitleParserFactory_indexesEndTimeForExternalVttCaptionsOnly() {
        assertTrue(isExternalStashCaptionFormatId("stash-caption:0:zh:vtt"))
        assertTrue(isExternalStashCaptionFormatId("1:stash-caption:0:zh:vtt"))
        assertFalse(isExternalStashCaptionFormatId("embedded-track-1"))
        assertFalse(isExternalStashCaptionFormatId(null))

        val fakeParser = object : SubtitleParser {
            override fun parse(
                data: ByteArray,
                offset: Int,
                length: Int,
                outputOptions: SubtitleParser.OutputOptions,
                output: Consumer<CuesWithTiming>,
            ) {
                output.accept(CuesWithTiming(emptyList(), 1_000_000L, 4_000_000L))
            }

            override fun getCueReplacementBehavior(): Int = Format.CUE_REPLACEMENT_BEHAVIOR_MERGE
        }
        val fakeDelegate = object : SubtitleParser.Factory {
            override fun supportsFormat(format: Format): Boolean = true
            override fun getCueReplacementBehavior(format: Format): Int = Format.CUE_REPLACEMENT_BEHAVIOR_MERGE
            override fun create(format: Format): SubtitleParser = fakeParser
        }

        val factory = StashSubtitleParserFactory(delegate = fakeDelegate)

        val externalFormat = Format.Builder()
            .setId("stash-caption:0:zh:vtt")
            .setSampleMimeType(MimeTypes.TEXT_VTT)
            .build()
        val externalEmitted = mutableListOf<CuesWithTiming>()
        factory.create(externalFormat).parse(ByteArray(0), 0, 0, SubtitleParser.OutputOptions.allCues()) {
            externalEmitted.add(it)
        }
        assertEquals(2, externalEmitted.size)
        assertEquals(1_000_000L, externalEmitted[0].startTimeUs)
        assertEquals(5_000_000L, externalEmitted[1].startTimeUs)
        assertEquals(0L, externalEmitted[1].durationUs)
        assertTrue(externalEmitted[1].cues.isEmpty())

        val embeddedFormat = Format.Builder()
            .setId("embedded-track-1")
            .setSampleMimeType(MimeTypes.TEXT_VTT)
            .build()
        val embeddedEmitted = mutableListOf<CuesWithTiming>()
        factory.create(embeddedFormat).parse(ByteArray(0), 0, 0, SubtitleParser.OutputOptions.allCues()) {
            embeddedEmitted.add(it)
        }
        assertEquals(1, embeddedEmitted.size)
    }

    @Test
    fun singleSendBodyAndMutationDetection_protectWriteOperations() {
        val body = SingleSendBody("{}".toRequestBody("application/json".toMediaType()))
        assertTrue(body.isOneShot())

        assertTrue(isStashGraphQlMutation("mutation ScenesDestroy(\$input: ScenesDestroyInput!) { scenesDestroy(input: \$input) }"))
        assertTrue(isStashGraphQlMutation("  mutation { metadataScan(input: {}) }"))
        assertTrue(isStashGraphQlMutation("mutation(\$id: ID!) { sceneAddPlay(id: \$id) }"))
        assertFalse(isStashGraphQlMutation("query FindScene { findScene(id: 1) { id } }"))
        assertFalse(isStashGraphQlMutation("query mutationHelper { version { version } }"))
    }

    @Test
    fun sceneResolutionLabel_usesShortEdgeForPortraitVideos() {
        assertEquals("1080p", sceneResolutionLabel(width = 1080, height = 1920))
        assertEquals("720p", sceneResolutionLabel(width = 720, height = 1280))
        assertEquals("4K", sceneResolutionLabel(width = 2160, height = 3840))
        assertEquals("1440p", sceneResolutionLabel(width = 2560, height = 1440))
        assertEquals("480p", sceneResolutionLabel(width = 480, height = 854))
        assertNull(sceneResolutionLabel(width = null, height = null))
    }

    @Test
    fun resumeSyncPolicy_blocksBackwardClockAndAllowsRepeatSegmentElapsedSave() {
        val acknowledged = PlayerResumeSaveEffectState(
            lastAttempt = PlayerResumeSaveAttempt(positionMs = 60_000L, attemptedAtMs = 100_000L),
            acknowledgedPlaySeconds = 30.0,
        )

        val backwardClock = PlayerResumeSyncPolicy.resolveResumeSave(
            state = acknowledged,
            reason = PlayerResumeSaveReason.Final,
            playbackPrepared = true,
            isPlaying = false,
            positionMs = 65_000L,
            durationMs = 300_000L,
            accumulatedPlaySeconds = 25.0,
            nowMs = 105_000L,
        )
        assertFalse(backwardClock.shouldSave)

        val samePositionNewWatchTime = PlayerResumeSyncPolicy.resolveResumeSave(
            state = acknowledged,
            reason = PlayerResumeSaveReason.Final,
            playbackPrepared = true,
            isPlaying = false,
            positionMs = 60_000L,
            durationMs = 300_000L,
            accumulatedPlaySeconds = 35.0,
            nowMs = 105_000L,
        )
        assertTrue(samePositionNewWatchTime.shouldSave)
        assertEquals(5.0, samePositionNewWatchTime.payload?.playDurationSeconds ?: 0.0, 0.001)
    }

    @Test
    fun pictureInPicturePolicy_requiresPlayingForAutoUserLeave() {
        assertFalse(
            shouldEnterPictureInPictureOnUserLeave(
                pictureInPictureEnabled = true,
                pictureInPictureSupported = true,
                playerRouteActive = true,
                playbackReady = true,
                locked = false,
                modalSurfaceOpen = false,
                playing = false,
            ),
        )
        assertTrue(
            shouldEnterPictureInPictureOnUserLeave(
                pictureInPictureEnabled = true,
                pictureInPictureSupported = true,
                playerRouteActive = true,
                playbackReady = true,
                locked = false,
                modalSurfaceOpen = false,
                playing = true,
            ),
        )
    }
}
