package gomeng.dev.stashplayer.feature.tv

import android.view.KeyEvent
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import coil.ImageLoader
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.network.GraphQlStashStreamResolver
import gomeng.dev.stashplayer.core.network.ResolvedStashStreamCandidate
import gomeng.dev.stashplayer.core.network.StashCaptionPrefetcher
import gomeng.dev.stashplayer.core.network.StashCaptionTrack
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashHttpClient
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.network.StashStream
import gomeng.dev.stashplayer.core.network.buildSimilarScenesRepository
import gomeng.dev.stashplayer.core.network.findStashSpriteAtTime
import gomeng.dev.stashplayer.core.player.AspectRatioMode
import gomeng.dev.stashplayer.core.player.PLAYER_PLAYBACK_SPEED_OPTIONS
import gomeng.dev.stashplayer.core.player.PlaybackEndAction
import gomeng.dev.stashplayer.core.player.StashPlayerController
import gomeng.dev.stashplayer.core.player.TV_AUTO_ADVANCE_COUNTDOWN_SECONDS
import gomeng.dev.stashplayer.core.player.TvAutoAdvanceStartKind
import gomeng.dev.stashplayer.core.player.TvAutoAdvanceStartPlan
import gomeng.dev.stashplayer.core.player.formatPlayerPlaybackSpeed
import gomeng.dev.stashplayer.core.player.formatPlayerPosition
import gomeng.dev.stashplayer.core.player.TV_HOLD_THRESHOLD_MS
import gomeng.dev.stashplayer.core.player.TV_REPEAT_WINDOW_MS
import gomeng.dev.stashplayer.core.player.nextTvScrubTarget
import gomeng.dev.stashplayer.core.player.resolvePlayerOpeningPositionMs
import gomeng.dev.stashplayer.core.player.resolvePlayerResumeActivitySavePayload
import gomeng.dev.stashplayer.core.player.resolveTvAutoAdvanceStartPlan
import gomeng.dev.stashplayer.core.player.resolveTvSubtitleLayoutMetrics
import gomeng.dev.stashplayer.core.player.shouldDisableSubtitleTrack
import gomeng.dev.stashplayer.core.player.subtitleTrackLanguageCode
import gomeng.dev.stashplayer.core.player.tvSeekStepMs
import gomeng.dev.stashplayer.feature.player.PlayerSubtitleOverlay
import gomeng.dev.stashplayer.feature.player.PlayerSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TV_CONTROLS_AUTO_HIDE_MS = 5_000L

private data class TvAutoAdvancePrompt(
    val target: SceneCardModel,
    val startPlan: TvAutoAdvanceStartPlan,
    val remainingSeconds: Int,
)

@Composable
internal fun TvPlayer(
    client: StashGraphQlClient,
    profile: StashServerProfile,
    scene: SceneCardModel,
    nextScene: SceneCardModel? = null,
    startFromBeginning: Boolean = false,
    initialPlaybackSpeed: Float = 1f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    onSwitchScene: ((SceneCardModel, Boolean) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settingsRepository = remember(context) { StashSettingsRepository(context.applicationContext) }
    val similarScenesRepository = remember(client, profile) { buildSimilarScenesRepository(client, profile) }
    val resumePlaybackEnabled by settingsRepository.resumePlaybackEnabled.collectAsState(initial = null)
    val introSkipSeconds by settingsRepository.introSkipSeconds.collectAsState(initial = null)
    val playbackEndAction by settingsRepository.playbackEndAction.collectAsState(
        initial = StashSettingsRepository.DEFAULT_PLAYBACK_END_ACTION,
    )
    val subtitleLanguage by settingsRepository.subtitleLanguage.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_LANGUAGE,
    )
    val subtitleFontScale by settingsRepository.subtitleFontScale.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_FONT_SCALE,
    )
    val subtitlePosition by settingsRepository.subtitlePosition.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_POSITION,
    )
    val subtitleTextAlignment by settingsRepository.subtitleTextAlignment.collectAsState(
        initial = StashSettingsRepository.DEFAULT_SUBTITLE_TEXT_ALIGNMENT,
    )
    val latestSubtitleLanguage by rememberUpdatedState(subtitleLanguage)
    val controller = remember(scene.id, profile) { StashPlayerController(context, profile) }
    val player = controller.player
    val scope = rememberCoroutineScope()
    val saveMutex = remember { Mutex() }
    val surfaceFocus = remember { FocusRequester() }
    val controlsFocus = remember { FocusRequester() }
    val speedButtonFocus = remember { FocusRequester() }
    val settingsButtonFocus = remember { FocusRequester() }
    val autoAdvanceFocus = remember { FocusRequester() }
    val speedOptionFocuses = remember { List(PLAYER_PLAYBACK_SPEED_OPTIONS.size) { FocusRequester() } }
    var stream by remember { mutableStateOf<StashStream?>(null) }
    var candidate by remember { mutableStateOf<ResolvedStashStreamCandidate?>(null) }
    var prefetchedCaptions by remember(scene.id) { mutableStateOf<List<StashCaptionTrack>>(emptyList()) }
    var subtitleCueText by remember(scene.id) { mutableStateOf<String?>(null) }
    var bottomControlsHeightPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    var controlsVisible by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var wasSpeedMenuOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var wasSettingsOpen by remember { mutableStateOf(false) }
    var autoAdvancePrompt by remember(scene.id) { mutableStateOf<TvAutoAdvancePrompt?>(null) }
    var hadAutoAdvancePrompt by remember(scene.id) { mutableStateOf(false) }
    var lastControlInteractionAt by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var loadFailed by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var request by remember { mutableIntStateOf(0) }
    var resolvedRequest by remember(scene.id) { mutableIntStateOf(-1) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playRequested by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var playbackEnded by remember(scene.id) { mutableStateOf(false) }
    var endedHandled by remember(scene.id) { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(initialPlaybackSpeed) }
    var aspectRatioMode by remember { mutableStateOf(AspectRatioMode.Fit) }
    var showHint by remember { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    var savedPosition by remember { mutableLongStateOf(-1L) }
    var heldDirection by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubResume by remember { mutableStateOf(false) }
    var previewTarget by remember { mutableStateOf<Long?>(null) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var hidePreviewJob by remember { mutableStateOf<Job?>(null) }
    var holdStartedAt by remember { mutableLongStateOf(0L) }
    var pressCount by remember { mutableIntStateOf(0) }
    var lastPressAt by remember { mutableLongStateOf(0L) }
    val spriteLoader = remember(context) {
        ImageLoader.Builder(context)
            .okHttpClient {
                StashHttpClient.shared.newBuilder()
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()
            }
            .build()
    }
    DisposableEffect(spriteLoader) { onDispose { spriteLoader.shutdown() } }
    val sources = remember(stream) { stream?.resolvedCandidates.orEmpty().distinctBy { it.uri } }
    var spriteFrames by remember(stream) { mutableStateOf(stream?.spriteFrames.orEmpty()) }

    LaunchedEffect(stream, client) {
        val media = stream ?: return@LaunchedEffect
        val vtt = media.spriteVttUrl ?: return@LaunchedEffect
        if (spriteFrames.isNotEmpty()) return@LaunchedEffect
        try {
            spriteFrames = client.fetchSpriteFrames(vtt)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            // A missing sprite must not block seeking or playback.
        }
    }

    fun cancelScrub(resume: Boolean) {
        val shouldResume = scrubbing && scrubResume && resume
        heldDirection = 0
        holdJob?.cancel()
        holdJob = null
        hidePreviewJob?.cancel()
        hidePreviewJob = null
        scrubbing = false
        previewTarget = null
        if (shouldResume) controller.resumePlaybackIfDesired(true)
    }

    fun prepare(
        media: StashStream,
        source: ResolvedStashStreamCandidate?,
        startMs: Long,
        autoplay: Boolean = true,
        captions: List<StashCaptionTrack> = prefetchedCaptions,
    ) {
        playbackError = null
        subtitleCueText = null
        ready = false
        candidate = source
        position = startMs
        controller.setPlaybackSpeed(playbackSpeed)
        controller.prepare(
            uri = source?.uri ?: media.uri,
            title = media.title,
            startPositionMs = startMs,
            playWhenReady = autoplay && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
            captionTracks = captions,
            mimeType = if (source?.isHlsManifest ?: media.sourceIsHlsManifest) MimeTypes.APPLICATION_M3U8 else null,
        )
    }

    fun saveProgress(afterSave: (() -> Unit)? = null) {
        val currentPosition = player.currentPosition
        val currentDuration = player.duration
        val canSave = loadedOnce && currentPosition > 0L
        if (!canSave) {
            afterSave?.invoke()
            return
        }
        val payload = resolvePlayerResumeActivitySavePayload(currentPosition, currentDuration, 0.0)
        scope.launch {
            saveMutex.withLock {
                if (savedPosition != currentPosition) {
                    try {
                        client.saveActivity(scene.id, payload.resumeTimeSeconds)
                        savedPosition = currentPosition
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.tv_progress_not_saved, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            afterSave?.invoke()
        }
    }

    fun closePlayer() {
        if (closing) return
        autoAdvancePrompt = null
        closing = true
        cancelScrub(resume = false)
        controller.pause()
        saveProgress(onClose)
    }

    fun confirmAutoAdvance(target: SceneCardModel, forceStartFromBeginning: Boolean) {
        autoAdvancePrompt = null
        val switchScene = onSwitchScene ?: return
        saveProgress { switchScene(target, forceStartFromBeginning) }
    }

    fun togglePlayback() {
        lastControlInteractionAt = SystemClock.uptimeMillis()
        if (controller.playbackRequested) {
            previewTarget = null
            hidePreviewJob?.cancel()
            controller.pause()
            controlsVisible = true
        } else {
            player.play()
        }
    }

    fun seekWithPreview(deltaMs: Long) {
        if (!ready) return
        val base = previewTarget ?: player.currentPosition.coerceAtLeast(0L)
        val target = if (duration > 0L) (base + deltaMs).coerceIn(0L, duration) else (base + deltaMs).coerceAtLeast(0L)
        controller.seekTo(target, resumePlayback = controller.playbackRequested)
        previewTarget = target
        hidePreviewJob?.cancel()
        hidePreviewJob = scope.launch {
            delay(1_800)
            previewTarget = null
        }
    }

    fun switchStream() {
        val media = stream ?: return
        if (sources.size < 2) return
        val index = sources.indexOfFirst { it.uri == (candidate?.uri ?: media.uri) }
        val next = sources[(index + 1) % sources.size]
        prepare(media, next, player.currentPosition.coerceAtLeast(0L), autoplay = playbackError != null || controller.playbackRequested)
    }

    fun selectPlaybackSpeed(speed: Float) {
        playbackSpeed = speed
        controller.setPlaybackSpeed(speed)
        onPlaybackSpeedChange(speed)
        speedMenuOpen = false
        lastControlInteractionAt = SystemClock.uptimeMillis()
    }

    LaunchedEffect(controller, subtitleLanguage) {
        controller.applySubtitleLanguagePreference(
            preference = subtitleLanguage,
            languageCode = subtitleTrackLanguageCode(subtitleLanguage),
        )
        if (shouldDisableSubtitleTrack(subtitleLanguage)) {
            subtitleCueText = null
        }
    }

    LaunchedEffect(request, resumePlaybackEnabled, introSkipSeconds) {
        val resumeEnabled = resumePlaybackEnabled ?: return@LaunchedEffect
        val skipSeconds = introSkipSeconds ?: return@LaunchedEffect
        if (resolvedRequest == request) return@LaunchedEffect
        resolvedRequest = request
        loadFailed = false
        try {
            val media = GraphQlStashStreamResolver(client, profile).resolve(scene.id)
            stream = media
            val localCaptions = StashCaptionPrefetcher.prefetch(
                context = context.applicationContext,
                profile = profile,
                sceneId = media.sceneId,
                tracks = media.captionTracks,
            )
            prefetchedCaptions = localCaptions
            val startMs = resolveTvAutoAdvanceStartPlan(
                rawStartPositionMs = media.startPositionMs,
                durationSeconds = media.durationSeconds,
                resumeEnabled = resumeEnabled,
                introSkipSeconds = skipSeconds,
                forceStartFromBeginning = startFromBeginning,
            ).startPositionMs
            prepare(media, null, startMs, captions = localCaptions)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                ready = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                if (ready) loadedOnce = true
                playbackEnded = playbackState == Player.STATE_ENDED
                if (playbackState != Player.STATE_ENDED) {
                    endedHandled = false
                    autoAdvancePrompt = null
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playRequested = playWhenReady
            }

            override fun onPlayerError(error: PlaybackException) {
                if (controller.isRecovering(error)) return
                cancelScrub(resume = false)
                playbackError = error.errorCodeName
            }

            override fun onCues(cueGroup: CueGroup) {
                if (shouldDisableSubtitleTrack(latestSubtitleLanguage)) {
                    subtitleCueText = null
                    return
                }
                subtitleCueText = cueGroup.cues
                    .mapNotNull { cue -> cue.text?.toString()?.trim()?.takeIf { it.isNotBlank() } }
                    .joinToString("\n")
                    .takeIf { it.isNotBlank() }
            }
        }
        player.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !closing) {
                autoAdvancePrompt = null
                cancelScrub(resume = false)
                controller.pause()
                saveProgress()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            controller.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            delay(250)
        }
    }
    LaunchedEffect(loadedOnce) {
        if (loadedOnce) {
            delay(4_000)
            showHint = false
        }
    }
    val hasError = loadFailed || playbackError != null
    LaunchedEffect(playbackEnded, playbackEndAction, closing, hasError) {
        if (!playbackEnded || endedHandled || closing || hasError) return@LaunchedEffect
        endedHandled = true
        when (playbackEndAction) {
            PlaybackEndAction.Stop -> Unit
            PlaybackEndAction.Repeat -> {
                val restartMs = resolvePlayerOpeningPositionMs(0L, introSkipSeconds ?: 0, duration / 1000.0)
                controller.seekTo(restartMs, resumePlayback = true)
            }
            PlaybackEndAction.PlayNext -> {
                if (onSwitchScene == null) return@LaunchedEffect
                val target = nextScene ?: similarScenesRepository.getSimilarScenes(scene.id, limit = 5)
                    .getOrNull()
                    ?.firstOrNull { it.sceneId != scene.id }
                    ?.let { rec ->
                        SceneCardModel(
                            id = rec.sceneId,
                            title = rec.scene.title,
                            durationText = rec.scene.durationSeconds?.let { seconds ->
                                formatPlayerPosition((seconds * 1000.0).toLong())
                            }.orEmpty(),
                            studio = "",
                            progress = 0f,
                            thumbnailUrl = rec.scene.thumbnailUrl?.let(profile::authenticatedUrl),
                        )
                    }
                if (target != null && !closing && !hasError && playbackEnded) {
                    val targetMedia = try {
                        GraphQlStashStreamResolver(client, profile).resolve(target.id)
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        null
                    }
                    if (closing || hasError || !playbackEnded) return@LaunchedEffect
                    val startPlan = resolveTvAutoAdvanceStartPlan(
                        rawStartPositionMs = targetMedia?.startPositionMs ?: 0L,
                        durationSeconds = targetMedia?.durationSeconds,
                        resumeEnabled = resumePlaybackEnabled ?: StashSettingsRepository.DEFAULT_RESUME_PLAYBACK_ENABLED,
                        introSkipSeconds = introSkipSeconds ?: 0,
                    )
                    controlsVisible = false
                    speedMenuOpen = false
                    settingsOpen = false
                    previewTarget = null
                    autoAdvancePrompt = TvAutoAdvancePrompt(
                        target = target,
                        startPlan = startPlan,
                        remainingSeconds = TV_AUTO_ADVANCE_COUNTDOWN_SECONDS,
                    )
                }
            }
        }
    }

    LaunchedEffect(autoAdvancePrompt?.target?.id, closing, hasError) {
        val initialPrompt = autoAdvancePrompt ?: return@LaunchedEffect
        if (closing || hasError) return@LaunchedEffect
        while (true) {
            delay(1_000)
            val current = autoAdvancePrompt ?: return@LaunchedEffect
            if (current.target.id != initialPrompt.target.id || closing || hasError) return@LaunchedEffect
            val nextRemaining = current.remainingSeconds - 1
            if (nextRemaining <= 0) {
                confirmAutoAdvance(current.target, forceStartFromBeginning = false)
                return@LaunchedEffect
            }
            autoAdvancePrompt = current.copy(remainingSeconds = nextRemaining)
        }
    }

    val showControls = (controlsVisible && !scrubbing && autoAdvancePrompt == null) || hasError
    LaunchedEffect(showControls, hasError) {
        if (showControls) {
            lastControlInteractionAt = SystemClock.uptimeMillis()
            if (!speedMenuOpen && !settingsOpen) controlsFocus.requestFocus()
        } else {
            speedMenuOpen = false
            wasSpeedMenuOpen = false
            settingsOpen = false
            wasSettingsOpen = false
            if (autoAdvancePrompt == null) surfaceFocus.requestFocus()
        }
    }
    LaunchedEffect(autoAdvancePrompt != null) {
        if (autoAdvancePrompt != null) {
            hadAutoAdvancePrompt = true
            autoAdvanceFocus.requestFocus()
        } else if (hadAutoAdvancePrompt) {
            hadAutoAdvancePrompt = false
            if (!showControls && !closing) surfaceFocus.requestFocus()
        }
    }
    LaunchedEffect(speedMenuOpen, showControls, hasError) {
        if (speedMenuOpen && showControls && !hasError) {
            wasSpeedMenuOpen = true
            val selectedIndex = PLAYER_PLAYBACK_SPEED_OPTIONS.indexOf(playbackSpeed).coerceAtLeast(0)
            speedOptionFocuses[selectedIndex].requestFocus()
        } else if (!speedMenuOpen && wasSpeedMenuOpen && showControls && !hasError) {
            wasSpeedMenuOpen = false
            if (!settingsOpen) speedButtonFocus.requestFocus()
        }
    }
    LaunchedEffect(settingsOpen, showControls, hasError) {
        if (settingsOpen && showControls && !hasError) {
            wasSettingsOpen = true
        } else if (!settingsOpen && wasSettingsOpen && showControls && !hasError) {
            wasSettingsOpen = false
            if (!speedMenuOpen) settingsButtonFocus.requestFocus()
        }
    }
    LaunchedEffect(controlsVisible, playRequested, speedMenuOpen, settingsOpen, hasError, lastControlInteractionAt) {
        if (!controlsVisible || !playRequested || speedMenuOpen || settingsOpen || hasError) return@LaunchedEffect
        delay(TV_CONTROLS_AUTO_HIDE_MS)
        if (SystemClock.uptimeMillis() - lastControlInteractionAt >= TV_CONTROLS_AUTO_HIDE_MS) {
            controlsVisible = false
        }
    }
    BackHandler {
        if (autoAdvancePrompt != null) {
            autoAdvancePrompt = null
        } else if (settingsOpen) {
            settingsOpen = false
            lastControlInteractionAt = SystemClock.uptimeMillis()
        } else if (speedMenuOpen) {
            speedMenuOpen = false
            lastControlInteractionAt = SystemClock.uptimeMillis()
        } else if (scrubbing || heldDirection != 0) {
            cancelScrub(resume = true)
        } else if (controlsVisible && !hasError) {
            controlsVisible = false
        } else {
            closePlayer()
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            val code = native.keyCode
            if (showControls) {
                lastControlInteractionAt = SystemClock.uptimeMillis()
            }
            if (settingsOpen || autoAdvancePrompt != null) {
                return@onPreviewKeyEvent false
            }
            val direction = when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> 0
            }
            if (speedMenuOpen && direction != 0) {
                return@onPreviewKeyEvent true
            }
            if (direction != 0 && !closing && !hasError && !showControls) {
                when (native.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (native.repeatCount == 0 && heldDirection == 0) {
                            heldDirection = direction
                            holdStartedAt = SystemClock.uptimeMillis()
                            hidePreviewJob?.cancel()
                            holdJob = scope.launch {
                                delay(TV_HOLD_THRESHOLD_MS)
                                if (heldDirection != direction || !ready || duration <= 0L) return@launch
                                // Both directions scrub with the timeline and sprite preview; the
                                // rate keeps growing with the hold time (see tvScrubStepMs).
                                scrubResume = controller.playbackRequested
                                previewTarget = previewTarget ?: player.currentPosition.coerceAtLeast(0L)
                                controller.pause()
                                scrubbing = true
                                while (heldDirection == direction && scrubbing) {
                                    previewTarget = nextTvScrubTarget(
                                        previewTarget ?: 0L, direction,
                                        SystemClock.uptimeMillis() - holdStartedAt, duration,
                                    )
                                    delay(120)
                                }
                            }
                        }
                    }
                    KeyEvent.ACTION_UP -> {
                        if (heldDirection == direction) {
                            holdJob?.cancel()
                            holdJob = null
                            heldDirection = 0
                            if (native.isCanceled) {
                                cancelScrub(resume = true)
                            } else if (scrubbing) {
                                val target = previewTarget ?: player.currentPosition
                                scrubbing = false
                                controller.seekTo(target, resumePlayback = scrubResume)
                                hidePreviewJob = scope.launch {
                                    delay(1_800)
                                    previewTarget = null
                                }
                            } else {
                                // Quick repeated presses escalate 10s → 20s → 30s → 60s and open the same seek preview.
                                val now = SystemClock.uptimeMillis()
                                pressCount = if (now - lastPressAt <= TV_REPEAT_WINDOW_MS) pressCount + 1 else 1
                                lastPressAt = now
                                seekWithPreview(direction * tvSeekStepMs(pressCount))
                            }
                        }
                    }
                }
                return@onPreviewKeyEvent true
            }
            val action = when {
                closing || hasError -> null
                code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> ::togglePlayback
                code == KeyEvent.KEYCODE_MEDIA_PLAY -> ({ player.play() })
                code == KeyEvent.KEYCODE_MEDIA_PAUSE -> ({
                    previewTarget = null
                    hidePreviewJob?.cancel()
                    controller.pause()
                    controlsVisible = true
                    lastControlInteractionAt = SystemClock.uptimeMillis()
                })
                code == KeyEvent.KEYCODE_MEDIA_REWIND -> ({ seekWithPreview(-10_000) })
                code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> ({ seekWithPreview(10_000) })
                showControls -> null
                code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER -> ::togglePlayback
                code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN -> ({
                    lastControlInteractionAt = SystemClock.uptimeMillis()
                    controlsVisible = true
                })
                else -> null
            }
            if (action != null && event.nativeKeyEvent.action == KeyEvent.ACTION_UP) action()
            action != null
        },
    ) {
        PlayerSurface(
            controller = controller,
            aspectRatioMode = aspectRatioMode,
            modifier = Modifier.fillMaxSize(),
            thumbnailUrl = stream?.thumbnailUrl ?: scene.thumbnailUrl,
            profile = profile,
        )
        val tvControlsBarsVisible = showControls && !hasError && !settingsOpen
        val tvStartupHintVisible = !showControls && autoAdvancePrompt == null && loadedOnce && showHint
        val tvSubtitleLayout = resolveTvSubtitleLayoutMetrics(
            previewActive = previewTarget != null,
            hasError = hasError,
            closing = closing,
            showBottomControls = tvControlsBarsVisible,
            showTopControls = tvControlsBarsVisible,
            showStartupHint = tvStartupHintVisible,
            measuredBottomControlsHeightDp = with(density) { bottomControlsHeightPx.toDp().value },
        )
        if (tvSubtitleLayout.visible) {
            PlayerSubtitleOverlay(
                cueText = subtitleCueText,
                fontScale = subtitleFontScale,
                position = subtitlePosition,
                alignment = subtitleTextAlignment,
                baseFontSizeSp = tvSubtitleLayout.baseFontSizeSp,
                bottomPadding = tvSubtitleLayout.bottomPaddingDp.dp,
                topPadding = tvSubtitleLayout.topPaddingDp.dp,
                horizontalPadding = tvSubtitleLayout.horizontalPaddingDp.dp,
            )
        }
        if (!showControls && autoAdvancePrompt == null) {
            Box(Modifier.fillMaxSize().focusRequester(surfaceFocus).focusable())
            if (loadedOnce && showHint) {
                Text(
                    stringResource(R.string.tv_player_hint),
                    Modifier.align(Alignment.BottomCenter).padding(24.dp)
                        .background(Color(0xD91B1725)).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        when {
            hasError -> Column(
                Modifier.align(Alignment.Center).background(MaterialTheme.colorScheme.surface).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    if (loadFailed) stringResource(R.string.tv_stream_unavailable)
                    else stringResource(R.string.tv_player_error, playbackError.orEmpty()),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton(stringResource(R.string.tv_retry), {
                        val media = stream
                        if (media == null) request++ else prepare(media, candidate, position)
                    }, Modifier.focusRequester(controlsFocus))
                    if (sources.size > 1) {
                        TvButton(stringResource(R.string.tv_switch_stream), ::switchStream)
                    }
                    TvButton(stringResource(R.string.tv_back), ::closePlayer)
                }
            }
            stream == null || !ready || closing ->
                Text(stringResource(R.string.tv_loading), Modifier.align(Alignment.Center), color = Color.White)
        }
        if (showControls && !hasError && !settingsOpen) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.58f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 42.dp, vertical = 22.dp),
            ) {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        bottomControlsHeightPx = coordinates.size.height.toFloat()
                    }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        ),
                    )
                    .padding(horizontal = 42.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TvSeekProgressBar(
                    fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvPlayerControlPill(
                        label = stringResource(if (playRequested) R.string.tv_status_playing else R.string.tv_status_paused),
                        icon = if (playRequested) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        onClick = ::togglePlayback,
                        modifier = Modifier.focusRequester(controlsFocus),
                        selected = !playRequested,
                    )
                    val speedValueLabel = if (playbackSpeed == 1f) {
                        stringResource(R.string.tv_speed_normal)
                    } else {
                        "${formatPlayerPlaybackSpeed(playbackSpeed)}x"
                    }
                    TvPlayerControlPill(
                        label = stringResource(R.string.tv_speed_button, speedValueLabel),
                        icon = null,
                        onClick = {
                            settingsOpen = false
                            speedMenuOpen = !speedMenuOpen
                            lastControlInteractionAt = SystemClock.uptimeMillis()
                        },
                        modifier = Modifier.focusRequester(speedButtonFocus),
                        selected = speedMenuOpen || playbackSpeed != 1f,
                    )
                    TvPlayerControlPill(
                        label = stringResource(R.string.tv_playback_settings),
                        icon = Icons.Outlined.Settings,
                        onClick = {
                            speedMenuOpen = false
                            settingsOpen = true
                            lastControlInteractionAt = SystemClock.uptimeMillis()
                        },
                        modifier = Modifier.focusRequester(settingsButtonFocus),
                        selected = settingsOpen,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatPlayerPosition(position)} / ${formatPlayerPosition(duration)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
            }
        }
        if (showControls && !hasError && speedMenuOpen && !settingsOpen) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 156.dp, bottom = 84.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xE6141822),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PLAYER_PLAYBACK_SPEED_OPTIONS.forEachIndexed { index, speed ->
                        val selected = speed == playbackSpeed
                        val optionLabel = if (speed == 1f) {
                            stringResource(R.string.tv_speed_normal_option)
                        } else {
                            "${formatPlayerPlaybackSpeed(speed)}x"
                        }
                        TvButton(
                            label = optionLabel,
                            onClick = { selectPlaybackSpeed(speed) },
                            modifier = Modifier.width(148.dp).focusRequester(speedOptionFocuses[index]),
                            selected = selected,
                            translucent = true,
                        )
                    }
                }
            }
        }
        if (showControls && !hasError && settingsOpen) {
            TvPlaybackSettings(
                repository = settingsRepository,
                aspectRatioMode = aspectRatioMode,
                onCycleAspectRatio = {
                    aspectRatioMode = aspectRatioMode.next()
                    lastControlInteractionAt = SystemClock.uptimeMillis()
                },
                currentSourceLabel = candidate?.sourceLabel ?: stream?.sourceLabel,
                canSwitchStream = sources.size > 1,
                onSwitchStream = {
                    switchStream()
                    lastControlInteractionAt = SystemClock.uptimeMillis()
                },
                onBack = {
                    settingsOpen = false
                    lastControlInteractionAt = SystemClock.uptimeMillis()
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        previewTarget?.takeUnless { showControls }?.let { target ->
            TvSeekPreview(
                targetMs = target,
                durationMs = duration,
                frame = findStashSpriteAtTime(spriteFrames, target / 1000.0),
                profile = profile,
                imageLoader = spriteLoader,
                scrubbing = scrubbing,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        autoAdvancePrompt?.takeUnless { hasError || closing }?.let { prompt ->
            val startLabel = when (prompt.startPlan.kind) {
                TvAutoAdvanceStartKind.Resume -> stringResource(
                    R.string.tv_auto_next_from_resume,
                    formatPlayerPosition(prompt.startPlan.startPositionMs),
                )
                TvAutoAdvanceStartKind.SkipIntro -> stringResource(
                    R.string.tv_auto_next_from_intro_skip,
                    formatPlayerPosition(prompt.startPlan.startPositionMs),
                )
                TvAutoAdvanceStartKind.FromBeginning -> stringResource(R.string.tv_auto_next_from_beginning)
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 42.dp, bottom = 36.dp)
                    .widthIn(min = 340.dp, max = 520.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xE6141822),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tv_auto_next_countdown, prompt.remainingSeconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = prompt.target.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = startLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton(
                            label = stringResource(R.string.tv_auto_next_play_now),
                            onClick = { confirmAutoAdvance(prompt.target, forceStartFromBeginning = false) },
                            modifier = Modifier.focusRequester(autoAdvanceFocus),
                            translucent = true,
                        )
                        if (prompt.startPlan.startPositionMs > 0L) {
                            TvButton(
                                label = stringResource(R.string.tv_auto_next_restart),
                                onClick = { confirmAutoAdvance(prompt.target, forceStartFromBeginning = true) },
                                translucent = true,
                            )
                        }
                        TvButton(
                            label = stringResource(R.string.tv_auto_next_cancel),
                            onClick = { autoAdvancePrompt = null },
                            translucent = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPlayerControlPill(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val colors = MaterialTheme.colorScheme
    val borderColor = when {
        focused -> Color.White
        selected -> colors.primary
        else -> Color.White.copy(alpha = 0.2f)
    }
    val containerColor = when {
        focused -> colors.primary
        selected -> colors.primary.copy(alpha = 0.24f)
        else -> Color.Black.copy(alpha = 0.48f)
    }
    val contentColor = when {
        focused -> colors.onPrimary
        selected -> colors.primary
        else -> Color.White
    }
    Button(
        onClick = onClick,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 1.dp, borderColor, shape),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label)
    }
}
