package gomeng.dev.stashplayer.feature.tv

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.local.StashLocalLibraryRepository
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashScene
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.player.formatPlayerPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvSceneDetail(
    client: StashGraphQlClient,
    profile: StashServerProfile,
    scene: SceneCardModel,
    onPlay: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localRepository = remember(context) { StashLocalLibraryRepository(context.applicationContext) }
    val favoriteIds by localRepository.favoriteSceneIds.collectAsState(initial = emptySet())
    val isFavorite = scene.id in favoriteIds
    val playFocus = remember { FocusRequester() }
    var detail by remember(scene.id) { mutableStateOf<StashScene?>(null) }
    var loading by remember(scene.id) { mutableStateOf(true) }
    var failed by remember(scene.id) { mutableStateOf(false) }
    var mutating by remember(scene.id) { mutableStateOf(false) }
    var request by remember(scene.id) { mutableIntStateOf(0) }

    fun updateRating(nextRating: Int?) {
        if (mutating || loading || detail == null) return
        mutating = true
        scope.launch {
            try {
                if (client.updateSceneRating(scene.id, nextRating)) {
                    detail = detail?.copy(rating100 = nextRating)
                } else {
                    Toast.makeText(context, R.string.tv_detail_mutation_failed, Toast.LENGTH_SHORT).show()
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                Toast.makeText(context, R.string.tv_detail_mutation_failed, Toast.LENGTH_SHORT).show()
            } finally {
                mutating = false
            }
        }
    }

    LaunchedEffect(scene.id, request) {
        loading = true
        failed = false
        try {
            detail = client.findScene(scene.id) ?: error("Scene not found")
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    LaunchedEffect(scene.id) { playFocus.requestFocus() }
    BackHandler(onBack = onBack)

    // Full-bleed artwork with the metadata anchored to the bottom, so the page uses the whole
    // screen instead of a small top-left block with an empty lower half.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        TvArtwork(
            profile = profile,
            url = detail?.screenshotUrl ?: scene.thumbnailUrl,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF20B0A10),
                    0.45f to Color(0xB30B0A10),
                    0.78f to Color(0x1A0B0A10),
                    1f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.42f to Color.Transparent,
                    1f to Color(0xF20B0A10),
                ),
            ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.68f)
                .padding(start = 52.dp, end = 24.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                detail?.title ?: scene.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                detail?.studioName?.takeIf { it.isNotBlank() } ?: scene.studio.takeIf { it.isNotBlank() },
                detail?.date,
                scene.durationText.takeIf { it.isNotBlank() },
                detail?.let { if (it.width != null && it.height != null) "${it.width} × ${it.height}" else null },
                detail?.rating100?.let { stringResource(R.string.tv_detail_rating, it) },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvButton(stringResource(R.string.tv_play), onPlay, Modifier.focusRequester(playFocus))
                TvButton(
                    stringResource(if (isFavorite) R.string.tv_unfavorite else R.string.tv_favorite),
                    onClick = {
                        if (!mutating) {
                            mutating = true
                            scope.launch {
                                try {
                                    localRepository.setFavorite(scene, !isFavorite)
                                } catch (_: IOException) {
                                    Toast.makeText(context, R.string.tv_detail_mutation_failed, Toast.LENGTH_SHORT).show()
                                } finally {
                                    mutating = false
                                }
                            }
                        }
                    },
                    enabled = !mutating,
                )
                val currentRating = detail?.rating100
                TvButton(
                    stringResource(R.string.tv_rating_down),
                    onClick = { updateRating(((currentRating ?: 0) - 10).coerceAtLeast(0)) },
                    enabled = !mutating && !loading && detail != null,
                )
                TvButton(
                    stringResource(R.string.tv_rating_up),
                    onClick = { updateRating(((currentRating ?: 0) + 10).coerceAtMost(100)) },
                    enabled = !mutating && !loading && detail != null,
                )
                TvButton(
                    stringResource(R.string.tv_rating_clear),
                    onClick = { updateRating(null) },
                    enabled = !mutating && !loading && currentRating != null,
                )
                TvButton(stringResource(R.string.tv_back), onBack)
                if (failed) TvButton(stringResource(R.string.tv_retry), { request++ })
            }
            when {
                loading -> Text(stringResource(R.string.tv_loading))
                failed -> Text(stringResource(R.string.tv_detail_error), color = MaterialTheme.colorScheme.error)
                else -> {
                    detail?.resumeTimeSeconds?.takeIf { it > 0 }?.let {
                        Text(stringResource(R.string.tv_detail_resume, formatPlayerPosition((it * 1000).toLong())))
                    }
                    detail?.performers?.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            stringResource(R.string.tv_detail_performers, it.joinToString("、")),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    detail?.tags?.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            stringResource(R.string.tv_detail_tags, it.joinToString("、") { tag -> tag.label }),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    detail?.details?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
