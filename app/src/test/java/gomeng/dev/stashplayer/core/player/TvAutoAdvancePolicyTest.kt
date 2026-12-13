package gomeng.dev.stashplayer.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TvAutoAdvancePolicyTest {
    @Test fun `existing mid-video resume progress takes priority over intro skip`() {
        val plan = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 754_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = true,
            introSkipSeconds = 15,
        )
        assertEquals(TvAutoAdvanceStartKind.Resume, plan.kind)
        assertEquals(754_000L, plan.startPositionMs)
    }

    @Test fun `watched near end resets resume and falls back to intro skip or zero`() {
        val withSkip = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 1_795_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = true,
            introSkipSeconds = 15,
        )
        assertEquals(TvAutoAdvanceStartKind.SkipIntro, withSkip.kind)
        assertEquals(15_000L, withSkip.startPositionMs)

        val withoutSkip = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 1_795_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = true,
            introSkipSeconds = 0,
        )
        assertEquals(TvAutoAdvanceStartKind.FromBeginning, withoutSkip.kind)
        assertEquals(0L, withoutSkip.startPositionMs)
    }

    @Test fun `disabled resume ignores saved progress and respects intro skip or zero`() {
        val withSkip = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 754_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = false,
            introSkipSeconds = 10,
        )
        assertEquals(TvAutoAdvanceStartKind.SkipIntro, withSkip.kind)
        assertEquals(10_000L, withSkip.startPositionMs)

        val withoutSkip = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 754_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = false,
            introSkipSeconds = 0,
        )
        assertEquals(TvAutoAdvanceStartKind.FromBeginning, withoutSkip.kind)
        assertEquals(0L, withoutSkip.startPositionMs)
    }

    @Test fun `no resume progress with intro skip starts at intro skip position`() {
        val plan = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 0L,
            durationSeconds = 1_800.0,
            resumeEnabled = true,
            introSkipSeconds = 12,
        )
        assertEquals(TvAutoAdvanceStartKind.SkipIntro, plan.kind)
        assertEquals(12_000L, plan.startPositionMs)
    }

    @Test fun `forceStartFromBeginning strictly starts at zero ignoring resume and intro skip`() {
        val plan = resolveTvAutoAdvanceStartPlan(
            rawStartPositionMs = 754_000L,
            durationSeconds = 1_800.0,
            resumeEnabled = true,
            introSkipSeconds = 15,
            forceStartFromBeginning = true,
        )
        assertEquals(TvAutoAdvanceStartKind.FromBeginning, plan.kind)
        assertEquals(0L, plan.startPositionMs)
    }
}
