package gomeng.dev.stashplayer.core.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import gomeng.dev.stashplayer.core.network.StashCaptionTrack
import gomeng.dev.stashplayer.core.network.StashHttpClient
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.localStorageScope
import gomeng.dev.stashplayer.core.network.withStashOriginGuard
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.util.Locale

@OptIn(UnstableApi::class)
class StashPlayerController(
    context: Context,
    profile: StashServerProfile,
) {
    private val preloadPolicy = stashPlayerPreloadPolicy()
    private val appContext = context.applicationContext
    private val cacheScope = profile.localStorageScope()
    private val origin = profile.normalizedBaseUrl().toHttpUrl()
    private val client = StashHttpClient.shared.withStashOriginGuard(origin, profile.authHeadersFor(origin.toString()))
    private val httpCacheDataSource = CacheDataSource.Factory()
        .setCache(StashPlayerMediaCache.get(appContext, preloadPolicy))
        .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(client))
        .setCacheKeyFactory { spec -> "$cacheScope:" + sanitizedStashMediaCacheKey(spec.uri.toString()) }
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    private val dataSource = DefaultDataSource.Factory(appContext, httpCacheDataSource)
    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            preloadPolicy.minBufferMs,
            preloadPolicy.maxBufferMs,
            preloadPolicy.bufferForPlaybackMs,
            preloadPolicy.bufferForPlaybackAfterRebufferMs,
        )
        .setTargetBufferBytes(preloadPolicy.targetBufferBytes)
        .setPrioritizeTimeOverSizeThresholds(preloadPolicy.prioritizeTimeOverSizeThresholds)
        .build()

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource, PlayerExtractorsFactory()))
        .build()

    var lastError: PlaybackException? = null
        private set

    private val handler = Handler(player.applicationLooper)
    private var pendingResume: SeekResumeGate? = null
    private var waitingForFrameSinceMs: Long? = null
    private var activeCaptionTracks: List<StashCaptionTrack> = emptyList()
    private var subtitlePreference: SubtitleLanguagePreference = SubtitleLanguagePreference.default
    private var subtitleLocale: Locale = Locale.getDefault()
    val seekPlaybackConfirmed: Boolean
        get() = player.playbackState == Player.STATE_READY &&
            (waitingForFrameSinceMs == null || !player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO))

    private val frameTimeout = Runnable { resumeIfReady(timedOut = true) }

    val playbackRequested: Boolean
        get() = hasPlaybackIntent(player.isPlaying, player.playWhenReady, pendingResume != null)

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            cancelResume()
            lastError = error
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> resumeIfReady()
                Player.STATE_BUFFERING -> handler.removeCallbacks(frameTimeout)
                Player.STATE_ENDED, Player.STATE_IDLE -> cancelResume()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            reconcileSubtitleTrackSelection()
        }
    }

    private val videoListener = object : AnalyticsListener {
        override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
            if (renderTimeMs >= (waitingForFrameSinceMs ?: Long.MAX_VALUE)) waitingForFrameSinceMs = null
            val pending = pendingResume ?: return
            pending.onFrame(renderTimeMs)
            resumeIfReady()
        }
    }

    init {
        player.setSeekParameters(SeekParameters.EXACT)
        player.addListener(listener)
        player.addAnalyticsListener(videoListener)
    }

    fun prepare(
        uri: Uri,
        title: String,
        startPositionMs: Long = C.TIME_UNSET,
        playWhenReady: Boolean = true,
        captionTracks: List<StashCaptionTrack> = emptyList(),
        mimeType: String? = null,
    ) {
        lastError = null
        waitingForFrameSinceMs = null
        cancelResume()
        val mountableCaptionTracks = captionTracks.filter {
            it.url.isNotBlank() && stashCaptionMimeType(it.captionType) != null
        }
        activeCaptionTracks = mountableCaptionTracks
        val preferred = resolvePreferredStashCaptionTrack(
            tracks = mountableCaptionTracks,
            preference = subtitlePreference,
            locale = subtitleLocale,
        )
        val preferredIndex = if (preferred == null) {
            -1
        } else {
            mountableCaptionTracks.indexOfFirst { it === preferred }
        }
        val subtitleConfigurations = mountableCaptionTracks.mapIndexedNotNull { index, track ->
            track.toSubtitleConfigurationOrNull(
                trackId = buildStashCaptionTrackId(index, track),
                isPreferred = index == preferredIndex,
            )
        }
        val item = MediaItem.Builder()
            .setUri(uri)
            .setMimeType(mimeType)
            .setSubtitleConfigurations(subtitleConfigurations)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(title)
                    .build(),
            )
            .build()
        player.setMediaItem(item)
        reconcileSubtitleTrackSelection()
        player.setSeekParameters(SeekParameters.EXACT)
        if (startPositionMs != C.TIME_UNSET && startPositionMs > 0L) {
            player.seekTo(startPositionMs)
        }
        player.prepare()
        player.playWhenReady = playWhenReady
    }

    fun playPause() {
        if (playbackRequested) pause() else player.play()
    }

    fun pause() {
        cancelResume()
        player.pause()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun seekTo(positionMs: Long, resumePlayback: Boolean = playbackRequested) {
        val target = coerceSeekRequestPosition(positionMs, player.duration)
        if (target == player.currentPosition && player.playbackState == Player.STATE_READY) {
            if (resumePlayback) resumePlaybackIfDesired(true) else pause()
            return
        }
        pause()
        val requestedAt = SystemClock.elapsedRealtime()
        waitingForFrameSinceMs = requestedAt
        if (resumePlayback) pendingResume = SeekResumeGate(requestedAt)
        player.seekTo(target)
        resumeIfReady()
    }

    fun resumePlaybackIfDesired(resumePlayback: Boolean) {
        if (resumePlayback && pendingResume == null) player.play()
    }

    private fun resumeIfReady(timedOut: Boolean = false) {
        val pending = pendingResume ?: return
        val ready = player.playbackState == Player.STATE_READY
        if (pending.canResume(ready, player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO), timedOut)) {
            cancelResume()
            player.play()
        } else if (ready && !handler.hasCallbacks(frameTimeout)) {
            // A detached surface or coalesced seek may not produce a first-frame callback.
            handler.postDelayed(frameTimeout, 750L)
        }
    }

    private fun cancelResume() {
        pendingResume = null
        handler.removeCallbacks(frameTimeout)
    }

    fun clearLastError() {
        lastError = null
    }

    fun setPlaybackSpeed(speed: Float) {
        player.playbackParameters = PlaybackParameters(coercePlayerPlaybackSpeed(speed))
    }

    private fun StashCaptionTrack.toSubtitleConfigurationOrNull(
        trackId: String,
        isPreferred: Boolean,
    ): MediaItem.SubtitleConfiguration? {
        val mimeType = stashCaptionMimeType(captionType) ?: return null
        return MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
            .setId(trackId)
            .setLabel(trackId)
            .setMimeType(mimeType)
            .setLanguage(normalizedMediaLanguageOrNull())
            .setSelectionFlags(if (isPreferred) C.SELECTION_FLAG_DEFAULT else 0)
            .build()
    }

    fun applySubtitleLanguagePreference(
        preference: SubtitleLanguagePreference,
        languageCode: String?,
    ) {
        subtitlePreference = preference
        val defaultLocale = Locale.getDefault()
        subtitleLocale = if (
            preference == SubtitleLanguagePreference.Auto &&
            !languageCode.isNullOrBlank() &&
            !languageCode.equals(defaultLocale.language, ignoreCase = true)
        ) {
            Locale.forLanguageTag(languageCode)
        } else {
            defaultLocale
        }
        reconcileSubtitleTrackSelection()
    }

    private fun reconcileSubtitleTrackSelection() {
        val currentParameters = player.trackSelectionParameters
        val updated = if (shouldDisableSubtitleTrack(subtitlePreference)) {
            currentParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setPreferredTextLanguage(null)
                .build()
        } else {
            val preferred = resolvePreferredStashCaptionTrack(
                tracks = activeCaptionTracks,
                preference = subtitlePreference,
                locale = subtitleLocale,
            )
            val preferredIndex = if (preferred == null) {
                -1
            } else {
                activeCaptionTracks.indexOfFirst { it === preferred }
            }
            val targetTrackId = if (preferred != null && preferredIndex >= 0) {
                buildStashCaptionTrackId(preferredIndex, preferred)
            } else {
                null
            }
            val builder = currentParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setIgnoredTextSelectionFlags(0)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setPreferredTextLanguage(
                    preferred?.normalizedMediaLanguageOrNull()
                        ?: subtitleTrackLanguageCode(subtitlePreference, subtitleLocale),
                )
            if (targetTrackId != null) {
                findSupportedTextTrackOverride(player.currentTracks, targetTrackId)?.let { override ->
                    builder.addOverride(override)
                }
            }
            builder.build()
        }
        if (updated != currentParameters) {
            player.trackSelectionParameters = updated
        }
    }

    private fun findSupportedTextTrackOverride(
        tracks: Tracks,
        targetTrackId: String,
    ): TrackSelectionOverride? {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_TEXT) continue
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                if (matchesStashCaptionTrackIdentifier(format.id, format.label, targetTrackId)) {
                    return TrackSelectionOverride(group.mediaTrackGroup, trackIndex)
                }
            }
        }
        return null
    }

    fun release() {
        cancelResume()
        player.removeAnalyticsListener(videoListener)
        player.removeListener(listener)
        player.release()
    }
}

fun coercePlayerPlaybackSpeed(speed: Float): Float = speed.coerceIn(0.25f, 4f)

fun stashCaptionMimeType(captionType: String?): String? =
    captionType?.trim()?.takeIf { it.isNotEmpty() }?.let { MimeTypes.TEXT_VTT }

fun matchesStashCaptionTrackIdentifier(
    formatId: String?,
    formatLabel: String?,
    targetTrackId: String,
): Boolean {
    if (targetTrackId.isBlank()) return false
    return formatId == targetTrackId ||
        formatId?.endsWith(":$targetTrackId") == true ||
        formatLabel == targetTrackId
}

@OptIn(UnstableApi::class)
private object StashPlayerMediaCache {
    private var sharedCache: SimpleCache? = null

    fun get(context: Context, policy: StashPlayerPreloadPolicy): SimpleCache = synchronized(this) {
        sharedCache ?: SimpleCache(
            File(context.cacheDir, policy.cacheDirectoryName),
            LeastRecentlyUsedCacheEvictor(policy.cacheSizeBytes),
            StandaloneDatabaseProvider(context),
        ).also { sharedCache = it }
    }
}
