package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlayerResumeSettingTest {
    @Test fun `disabled resume starts from zero for saved queues and ordinary videos`() {
        assertEquals(0L, resolvePlayerResumeStartPositionMs(45_000L, 120.0, resumeEnabled = false))
        assertEquals(0L, resolvePlayerResumeStartPositionMs(45_000L, 120.0, savedQueuePositionMs = 30_000L, resumeEnabled = false))
        assertFalse(shouldPromptForPlayerResumePosition(0L))
    }

    @Test fun `enabled resume uses saved queue position with duration boundaries`() {
        assertEquals(30_000L, resolvePlayerResumeStartPositionMs(45_000L, 120.0, savedQueuePositionMs = 30_000L))
        assertEquals(0L, resolvePlayerResumeStartPositionMs(45_000L, 120.0, savedQueuePositionMs = 120_000L))
        assertEquals(0L, resolvePlayerResumeStartPositionMs(45_000L, 120.0, savedQueuePositionMs = -1L))
        assertEquals(45_000L, resolvePlayerResumeStartPositionMs(45_000L, 120.0))
    }

    @Test fun `opening position prioritizes resume position over intro skip`() {
        assertEquals(45_000L, resolvePlayerOpeningPositionMs(45_000L, introSkipSeconds = 15, durationSeconds = 120.0))
    }

    @Test fun `opening position applies intro skip when no resume position and within duration`() {
        assertEquals(15_000L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 15, durationSeconds = 120.0))
    }

    @Test fun `opening position returns zero when intro skip disabled or out of bounds`() {
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 0, durationSeconds = 120.0))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = -5, durationSeconds = 120.0))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 15, durationSeconds = null))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 15, durationSeconds = Double.NaN))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 15, durationSeconds = Double.POSITIVE_INFINITY))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 120, durationSeconds = 120.0))
        assertEquals(0L, resolvePlayerOpeningPositionMs(0L, introSkipSeconds = 150, durationSeconds = 120.0))
    }
}
