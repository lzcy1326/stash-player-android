package gomeng.dev.stashplayer.core.ui.components

import android.graphics.Matrix
import android.graphics.drawable.Animatable
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.onAnimationEnd
import coil.request.repeatCount
import coil.size.Precision
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.network.StashHttpClient
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.buildStashThumbnailRequestSpec
import kotlinx.coroutines.delay

internal enum class ScenePreviewSourceKind { Video, Webp }

internal fun resolveScenePreviewSourceOrder(
    hasVideoUrl: Boolean,
    hasWebpUrl: Boolean,
): List<ScenePreviewSourceKind> = buildList {
    if (hasVideoUrl) add(ScenePreviewSourceKind.Video)
    if (hasWebpUrl) add(ScenePreviewSourceKind.Webp)
}

@Composable
internal fun ScenePreviewMedia(
    scene: SceneCardModel,
    profile: StashServerProfile,
    turn: ScenePreviewTurn,
    modifier: Modifier,
    sharedPlayer: SharedScenePreviewPlayer? = null,
) {
    key(turn) {
        val context = LocalContext.current
        val video = remember(scene.previewVideoUrl, profile) { buildStashThumbnailRequestSpec(scene.previewVideoUrl, profile) }
        val webp = remember(scene.previewWebpUrl, profile) { buildStashThumbnailRequestSpec(scene.previewWebpUrl, profile) }
        val sources = remember(video, webp) {
            resolveScenePreviewSourceOrder(hasVideoUrl = video != null, hasWebpUrl = webp != null)
        }
        var sourceIndex by remember { mutableIntStateOf(0) }
        var boxSize by remember { mutableStateOf(IntSize.Zero) }
        val finish = { turn.finished.complete(Unit); Unit }
        val fallbackOrFinish = {
            if (sourceIndex + 1 < sources.size) {
                sourceIndex += 1
            } else {
                finish()
            }
        }

        Box(modifier.onSizeChanged { boxSize = it }) {
            when (sources.getOrNull(sourceIndex)) {
                ScenePreviewSourceKind.Video -> if (video != null) {
                    ScenePreviewVideo(
                        sharedPlayer = sharedPlayer,
                        url = video.url,
                        headers = video.requestHeaders,
                        onEnded = finish,
                        onFailed = fallbackOrFinish,
                    )
                } else {
                    LaunchedEffect(sourceIndex) { fallbackOrFinish() }
                }
                ScenePreviewSourceKind.Webp -> if (webp != null) {
                    var imageReady by remember { mutableStateOf(false) }
                    val targetWidth = boxSize.width.takeIf { it > 0 }?.coerceAtMost(480) ?: 480
                    val targetHeight = boxSize.height.takeIf { it > 0 }?.coerceAtMost(360) ?: 360
                    val request = remember(context, webp, turn, targetWidth, targetHeight) {
                        ImageRequest.Builder(context)
                            .data(webp.url)
                            .size(targetWidth, targetHeight)
                            .precision(Precision.INEXACT)
                            .repeatCount(0)
                            .onAnimationEnd(finish)
                            .apply { webp.requestHeaders.forEach { (name, value) -> setHeader(name, value) } }
                            .build()
                    }
                    LaunchedEffect(imageReady) {
                        if (!imageReady) {
                            delay(4_000)
                            fallbackOrFinish()
                        }
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { result ->
                            imageReady = result.result.drawable is Animatable
                            if (!imageReady) fallbackOrFinish()
                        },
                        onError = { fallbackOrFinish() },
                    )
                } else {
                    LaunchedEffect(sourceIndex) { fallbackOrFinish() }
                }
                null -> LaunchedEffect(Unit) { finish() }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ScenePreviewVideo(
    sharedPlayer: SharedScenePreviewPlayer?,
    url: String,
    headers: Map<String, String>,
    onEnded: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val ownsHolder = sharedPlayer == null
    val holder = remember(sharedPlayer, context) {
        sharedPlayer ?: SharedScenePreviewPlayer(context.applicationContext)
    }
    DisposableEffect(holder, ownsHolder) {
        onDispose { if (ownsHolder) holder.release() }
    }
    val player = remember(holder) { holder.acquire() }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var ready by remember(url, headers) { mutableStateOf(false) }
    var frameSize by remember(url, headers) { mutableStateOf(VideoSize.UNKNOWN) }

    DisposableEffect(player, url, headers) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { ready = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) { frameSize = videoSize }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) onEnded()
            }
            override fun onPlayerError(error: PlaybackException) = onFailed()
        }
        val factory = OkHttpDataSource.Factory(StashHttpClient.shared).setDefaultRequestProperties(headers)
        player.addListener(listener)
        player.setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(url)))
        player.prepare()
        player.playWhenReady = true
        onDispose {
            player.removeListener(listener)
            holder.stopAndClear(textureView)
        }
    }

    DisposableEffect(player, textureView) {
        val view = textureView
        if (view != null) {
            player.setVideoTextureView(view)
        }
        onDispose {
            if (view != null) {
                player.clearVideoTextureView(view)
            }
        }
    }

    LaunchedEffect(ready, url, headers) {
        if (!ready) {
            delay(4_000)
            onFailed()
        }
    }

    AndroidView(
        factory = { context ->
            TextureView(context).also { created ->
                textureView = created
            }
        },
        modifier = Modifier.fillMaxSize().alpha(if (ready) 1f else 0f),
        update = { view ->
            if (textureView !== view) {
                textureView = view
            }
            if (frameSize.width > 0 && frameSize.height > 0 && view.width > 0 && view.height > 0) {
                val aspect = frameSize.width * frameSize.pixelWidthHeightRatio / frameSize.height
                val frameRatio = aspect / (view.width.toFloat() / view.height)
                view.setTransform(
                    Matrix().apply {
                        setScale(maxOf(1f, frameRatio), maxOf(1f, 1f / frameRatio), view.width / 2f, view.height / 2f)
                    },
                )
            }
        },
    )
}
