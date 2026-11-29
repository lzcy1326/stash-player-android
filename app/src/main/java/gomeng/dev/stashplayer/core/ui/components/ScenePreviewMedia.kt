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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.onAnimationEnd
import coil.request.repeatCount
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.network.StashHttpClient
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.buildStashThumbnailRequestSpec
import kotlinx.coroutines.delay

@Composable
internal fun ScenePreviewMedia(scene: SceneCardModel, profile: StashServerProfile, turn: ScenePreviewTurn, modifier: Modifier) {
    key(turn) {
        val context = LocalContext.current
        val webp = remember(scene.previewWebpUrl, profile) { buildStashThumbnailRequestSpec(scene.previewWebpUrl, profile) }
        val video = remember(scene.previewVideoUrl, profile) { buildStashThumbnailRequestSpec(scene.previewVideoUrl, profile) }
        var useVideo by remember { mutableStateOf(webp == null) }
        var imageReady by remember { mutableStateOf(false) }
        val finish = { turn.finished.complete(Unit); Unit }

        Box(modifier) {
            if (!useVideo && webp != null) {
                val request = remember(context, webp, turn) {
                    ImageRequest.Builder(context).data(webp.url).repeatCount(0).onAnimationEnd(finish)
                        .apply { webp.requestHeaders.forEach { (name, value) -> setHeader(name, value) } }
                        .build()
                }
                LaunchedEffect(imageReady) {
                    if (!imageReady) {
                        delay(4_000)
                        useVideo = true
                    }
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { result ->
                        imageReady = result.result.drawable is Animatable
                        if (!imageReady) useVideo = true
                    },
                    onError = { useVideo = true },
                )
            } else if (video != null) {
                ScenePreviewVideo(video.url, video.requestHeaders, finish)
            } else {
                LaunchedEffect(Unit) { finish() }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ScenePreviewVideo(url: String, headers: Map<String, String>, finish: () -> Unit) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var frameSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    val player = remember(context, url, headers) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            val factory = OkHttpDataSource.Factory(StashHttpClient.shared).setDefaultRequestProperties(headers)
            setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(url)))
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { ready = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) { frameSize = videoSize }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }
            override fun onPlayerError(error: PlaybackException) = finish()
        }
        player.addListener(listener)
        player.prepare()
        player.playWhenReady = true
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(ready) {
        if (!ready) {
            delay(5_000)
            finish()
        }
    }
    AndroidView(
        factory = { TextureView(it).also(player::setVideoTextureView) },
        modifier = Modifier.fillMaxSize().alpha(if (ready) 1f else 0f),
        update = { view ->
            fun crop() {
                if (frameSize.width <= 0 || frameSize.height <= 0 || view.width <= 0 || view.height <= 0) return
                val aspect = frameSize.width * frameSize.pixelWidthHeightRatio / frameSize.height
                val frameRatio = aspect / (view.width.toFloat() / view.height)
                view.setTransform(Matrix().apply {
                    setScale(maxOf(1f, frameRatio), maxOf(1f, 1f / frameRatio), view.width / 2f, view.height / 2f)
                })
            }
            crop()
        },
    )
}
