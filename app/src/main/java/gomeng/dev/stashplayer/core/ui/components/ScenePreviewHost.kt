package gomeng.dev.stashplayer.core.ui.components

import android.content.Context
import android.view.TextureView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.network.StashServerProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

internal data class ScenePreviewBounds(val full: Rect, val visible: Rect, val canPreview: Boolean = true)

internal fun <T> focusedScenePreviewRow(viewport: Rect, cards: Map<T, ScenePreviewBounds>): List<T> {
    val visible = cards.entries.filter { (_, bounds) ->
        val full = bounds.full
        if (full.width <= 0 || full.height <= 0) return@filter false
        val clip = bounds.visible.intersect(viewport)
        clip.width > 0 && clip.height > 0 && clip.width * clip.height >= full.width * full.height * 0.6f
    }
    val closest = visible.minWithOrNull(compareBy({ abs(it.value.full.center.y - viewport.center.y) }, { it.value.full.top }))
        ?: return emptyList()
    return visible.filter { abs(it.value.full.top - closest.value.full.top) <= 2f }
        .filter { it.value.canPreview }
        .sortedBy { it.value.full.left }
        .map { it.key }
}

internal class ScenePreviewTurn(val card: Any) {
    val finished = CompletableDeferred<Unit>()
}

internal class SharedScenePreviewPlayer(private val appContext: Context) {
    private var instance: ExoPlayer? = null

    @androidx.annotation.OptIn(UnstableApi::class)
    fun acquire(): ExoPlayer = instance ?: ExoPlayer.Builder(appContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(1_500, 6_000, 250, 500)
                .build(),
        )
        .build()
        .apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
        }
        .also { instance = it }

    fun stopAndClear(textureView: TextureView?) {
        val player = instance ?: return
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        player.clearVideoTextureView(textureView)
    }

    fun release() {
        instance?.release()
        instance = null
    }
}

private class ScenePreviewState(
    val profile: StashServerProfile,
    appContext: Context,
) {
    val sharedPlayer = SharedScenePreviewPlayer(appContext)
    val cards = mutableStateMapOf<Any, ScenePreviewBounds>()
    var viewport by mutableStateOf(Rect.Zero)
    var armed by mutableStateOf(true)
    var pressed by mutableStateOf(false)
    var scrolling by mutableStateOf(0L)
    var active by mutableStateOf<ScenePreviewTurn?>(null)

    val scrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available != Offset.Zero) {
                active = null
                armed = true
                scrolling++
            }
            return Offset.Zero
        }
    }
}

private val LocalScenePreviewState = compositionLocalOf<ScenePreviewState?> { null }

@Composable
internal fun ScenePreviewHost(
    routeKey: Any?,
    profile: StashServerProfile?,
    enabled: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val state = remember(routeKey, profile, enabled, resumed, appContext) {
        if (enabled && resumed && profile != null) ScenePreviewState(profile, appContext) else null
    }
    DisposableEffect(state) {
        onDispose { state?.sharedPlayer?.release() }
    }
    LaunchedEffect(state) {
        if (state == null) return@LaunchedEffect
        snapshotFlow {
            if (state.pressed || !state.armed) null
            else state.scrolling to focusedScenePreviewRow(state.viewport, state.cards.toMap())
        }.collectLatest { selection ->
            state.active = null
            if (selection == null || selection.second.isEmpty()) return@collectLatest
            delay(300)
            try {
                for (card in selection.second) {
                    val turn = ScenePreviewTurn(card)
                    state.active = turn
                    withTimeoutOrNull(30_000) { turn.finished.await() }
                }
            } finally {
                state.active = null
            }
        }
    }
    val modifier = if (state == null) Modifier else Modifier
        .onGloballyPositioned { state.viewport = it.boundsInWindow() }
        .nestedScroll(state.scrollConnection)
        .pointerInput(state) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                state.pressed = true
                state.armed = false
                state.active = null
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                } finally {
                    state.pressed = false
                }
            }
        }
    CompositionLocalProvider(LocalScenePreviewState provides state) {
        Box(Modifier.fillMaxSize().then(modifier), content = content)
    }
}

internal class SceneCardPreview(
    val modifier: Modifier = Modifier,
    val playing: Boolean = false,
    private val render: @Composable (Modifier) -> Unit = {},
) {
    @Composable
    fun Render(modifier: Modifier) = render(modifier)
}

@Composable
internal fun rememberSceneCardPreview(scene: SceneCardModel, enabled: Boolean): SceneCardPreview {
    val state = LocalScenePreviewState.current
    if (!enabled || state == null) {
        return SceneCardPreview()
    }
    val card = remember(state, scene.id) { Any() }
    DisposableEffect(state, card) {
        onDispose { state.cards.remove(card) }
    }
    val modifier = Modifier.onGloballyPositioned { coordinates ->
        val start = coordinates.localToWindow(Offset.Zero)
        state.cards[card] = ScenePreviewBounds(
            Rect(start.x, start.y, start.x + coordinates.size.width, start.y + coordinates.size.height),
            coordinates.boundsInWindow(),
            canPreview = scene.previewWebpUrl != null || scene.previewVideoUrl != null,
        )
    }
    val turn = state.active?.takeIf { it.card === card }
    return SceneCardPreview(modifier, playing = turn != null) { placement ->
        if (turn != null) ScenePreviewMedia(scene, state.profile, turn, placement, state.sharedPlayer)
    }
}
