package gomeng.dev.stashplayer.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashSpriteFrame
import gomeng.dev.stashplayer.core.player.formatPlayerPosition
import gomeng.dev.stashplayer.feature.player.PlayerSpriteThumbnail

@Composable
internal fun TvSeekProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val coerced = fraction.coerceIn(0f, 1f)
    val accentColor = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbSize = 12.dp
        val thumbOffset = ((maxWidth - thumbSize) * coerced).coerceIn(0.dp, (maxWidth - thumbSize).coerceAtLeast(0.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.28f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(coerced)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
        }
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.dp, accentColor, CircleShape),
        )
    }
}

@Composable
internal fun TvSeekPreview(
    targetMs: Long,
    durationMs: Long,
    frame: StashSpriteFrame?,
    profile: StashServerProfile,
    imageLoader: ImageLoader,
    scrubbing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0) (targetMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
                ),
            )
            .padding(horizontal = 42.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (frame != null) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(114.dp)) {
                val thumbWidth = minOf(200.dp, maxWidth)
                val offset = (maxWidth * fraction - thumbWidth / 2).coerceIn(0.dp, maxWidth - thumbWidth)
                val shape = RoundedCornerShape(8.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = offset)
                        .size(thumbWidth, 112.dp)
                        .clip(shape)
                        .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
                ) {
                    PlayerSpriteThumbnail(frame, profile, imageLoader, Modifier.fillMaxSize())
                    Text(
                        text = formatPlayerPosition(targetMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth().height(30.dp)) {
                val pillWidth = minOf(76.dp, maxWidth)
                val offset = (maxWidth * fraction - pillWidth / 2).coerceIn(0.dp, maxWidth - pillWidth)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = offset)
                        .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = formatPlayerPosition(targetMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        TvSeekProgressBar(fraction = fraction)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (scrubbing) {
                Text(
                    text = stringResource(R.string.tv_seek_scrub_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }
            Text(
                text = "${formatPlayerPosition(targetMs)} / ${formatPlayerPosition(durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
    }
}
