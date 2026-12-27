package gomeng.dev.stashplayer.core.player

data class PlayerSubtitleLayoutMetrics(
    val visible: Boolean,
    val baseFontSizeSp: Float,
    val horizontalPaddingDp: Float,
    val topPaddingDp: Float,
    val bottomPaddingDp: Float,
)

fun resolvePhoneSubtitleLayoutMetrics(
    pictureInPictureActive: Boolean,
    seekPreviewActive: Boolean,
    isFullscreenOrLandscape: Boolean,
    showBottomControls: Boolean,
    showTopControls: Boolean,
    measuredBottomControlsHeightDp: Float,
): PlayerSubtitleLayoutMetrics {
    val visible = !pictureInPictureActive && !seekPreviewActive
    val baseFontSizeSp = if (isFullscreenOrLandscape) 18f else 14f
    val horizontalPaddingDp = if (isFullscreenOrLandscape) 40f else 16f
    val topPaddingDp = when {
        showTopControls && isFullscreenOrLandscape -> 76f
        showTopControls -> 56f
        isFullscreenOrLandscape -> 24f
        else -> 12f
    }
    val bottomPaddingDp = if (showBottomControls) {
        val marginDp = if (isFullscreenOrLandscape) 12f else 8f
        val minClearanceDp = if (isFullscreenOrLandscape) 108f else 52f
        val measured = measuredBottomControlsHeightDp.coerceAtLeast(0f)
        if (measured > 0f) maxOf(measured + marginDp, minClearanceDp) else minClearanceDp
    } else {
        if (isFullscreenOrLandscape) 24f else 12f
    }
    return PlayerSubtitleLayoutMetrics(
        visible = visible,
        baseFontSizeSp = baseFontSizeSp,
        horizontalPaddingDp = horizontalPaddingDp,
        topPaddingDp = topPaddingDp,
        bottomPaddingDp = bottomPaddingDp,
    )
}

fun resolveTvSubtitleLayoutMetrics(
    previewActive: Boolean,
    hasError: Boolean,
    closing: Boolean,
    showBottomControls: Boolean,
    showTopControls: Boolean,
    showStartupHint: Boolean,
    measuredBottomControlsHeightDp: Float,
): PlayerSubtitleLayoutMetrics {
    val visible = !previewActive && !hasError && !closing
    val topPaddingDp = if (showTopControls) 84f else 36f
    val bottomPaddingDp = when {
        showBottomControls -> {
            val minClearanceDp = 140f
            val measured = measuredBottomControlsHeightDp.coerceAtLeast(0f)
            if (measured > 0f) maxOf(measured + 16f, minClearanceDp) else minClearanceDp
        }
        showStartupHint -> 96f
        else -> 36f
    }
    return PlayerSubtitleLayoutMetrics(
        visible = visible,
        baseFontSizeSp = 22f,
        horizontalPaddingDp = 56f,
        topPaddingDp = topPaddingDp,
        bottomPaddingDp = bottomPaddingDp,
    )
}
