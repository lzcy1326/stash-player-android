package gomeng.dev.stashplayer.core.player

const val TV_AUTO_ADVANCE_COUNTDOWN_SECONDS = 5

enum class TvAutoAdvanceStartKind {
    FromBeginning,
    Resume,
    SkipIntro,
}

data class TvAutoAdvanceStartPlan(
    val startPositionMs: Long,
    val kind: TvAutoAdvanceStartKind,
)

fun resolveTvAutoAdvanceStartPlan(
    rawStartPositionMs: Long,
    durationSeconds: Double?,
    resumeEnabled: Boolean,
    introSkipSeconds: Int,
    forceStartFromBeginning: Boolean = false,
): TvAutoAdvanceStartPlan {
    if (forceStartFromBeginning) {
        return TvAutoAdvanceStartPlan(
            startPositionMs = 0L,
            kind = TvAutoAdvanceStartKind.FromBeginning,
        )
    }
    val resumeMs = resolvePlayerResumeStartPositionMs(
        startPositionMs = rawStartPositionMs,
        durationSeconds = durationSeconds,
        resumeEnabled = resumeEnabled,
    )
    if (resumeMs > 0L) {
        return TvAutoAdvanceStartPlan(
            startPositionMs = resumeMs,
            kind = TvAutoAdvanceStartKind.Resume,
        )
    }
    val openingMs = resolvePlayerOpeningPositionMs(
        resumePositionMs = 0L,
        introSkipSeconds = introSkipSeconds,
        durationSeconds = durationSeconds,
    )
    if (openingMs > 0L) {
        return TvAutoAdvanceStartPlan(
            startPositionMs = openingMs,
            kind = TvAutoAdvanceStartKind.SkipIntro,
        )
    }
    return TvAutoAdvanceStartPlan(
        startPositionMs = 0L,
        kind = TvAutoAdvanceStartKind.FromBeginning,
    )
}
