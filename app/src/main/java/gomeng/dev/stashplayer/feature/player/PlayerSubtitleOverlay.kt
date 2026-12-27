package gomeng.dev.stashplayer.feature.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gomeng.dev.stashplayer.core.player.SubtitlePosition
import gomeng.dev.stashplayer.core.player.SubtitleTextAlignment

@Composable
fun BoxScope.PlayerSubtitleOverlay(
    cueText: String?,
    fontScale: Float,
    position: SubtitlePosition,
    alignment: SubtitleTextAlignment,
    modifier: Modifier = Modifier,
    baseFontSizeSp: Float = 18f,
    bottomPadding: Dp = 40.dp,
    topPadding: Dp = 40.dp,
    horizontalPadding: Dp = 24.dp,
) {
    val normalizedCueText = cueText?.trim()?.takeIf { it.isNotBlank() } ?: return
    val animatedTopPadding by animateDpAsState(
        targetValue = topPadding,
        animationSpec = tween(durationMillis = 140),
        label = "subtitleTopPadding",
    )
    val animatedBottomPadding by animateDpAsState(
        targetValue = bottomPadding,
        animationSpec = tween(durationMillis = 140),
        label = "subtitleBottomPadding",
    )
    val density = LocalDensity.current
    val resolvedFontSizeSp = baseFontSizeSp * fontScale
    val outlineWidthPx = with(density) { (resolvedFontSizeSp * 0.16f).coerceIn(2.2f, 5.0f).dp.toPx() }
    val shadowOffsetPx = with(density) { 1.dp.toPx() }
    val shadowBlurPx = with(density) { 3.dp.toPx() }
    val baseStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = resolvedFontSizeSp.sp,
        lineHeight = (resolvedFontSizeSp * 1.28f).sp,
        fontWeight = FontWeight.SemiBold,
    )
    val textAlign = alignment.toTextAlign()

    Box(
        modifier = modifier
            .align(position.toBoxAlignment())
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = animatedTopPadding,
                bottom = animatedBottomPadding,
            ),
    ) {
        Text(
            text = normalizedCueText,
            modifier = Modifier.fillMaxWidth(),
            color = Color.Black.copy(alpha = 0.92f),
            style = baseStyle.copy(
                drawStyle = Stroke(
                    width = outlineWidthPx,
                    join = StrokeJoin.Round,
                ),
            ),
            textAlign = textAlign,
        )
        Text(
            text = normalizedCueText,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            style = baseStyle.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, shadowOffsetPx),
                    blurRadius = shadowBlurPx,
                ),
            ),
            textAlign = textAlign,
        )
    }
}

private fun SubtitlePosition.toBoxAlignment(): Alignment = when (this) {
    SubtitlePosition.Bottom -> Alignment.BottomCenter
    SubtitlePosition.Middle -> Alignment.Center
    SubtitlePosition.Top -> Alignment.TopCenter
}

private fun SubtitleTextAlignment.toTextAlign(): TextAlign = when (this) {
    SubtitleTextAlignment.Start -> TextAlign.Start
    SubtitleTextAlignment.Center -> TextAlign.Center
    SubtitleTextAlignment.End -> TextAlign.End
}
