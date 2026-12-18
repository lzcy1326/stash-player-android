package gomeng.dev.stashplayer.feature.tv

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.local.RecentSearchTerm
import gomeng.dev.stashplayer.core.local.StashLocalLibraryRepository
import gomeng.dev.stashplayer.core.model.SceneCardModel
import gomeng.dev.stashplayer.core.model.StashPlaybackState
import gomeng.dev.stashplayer.core.model.StashVideoFilterState
import gomeng.dev.stashplayer.core.model.freshStashRandomServerSort
import gomeng.dev.stashplayer.core.model.normalizeStashDiscoveryQuery
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.ui.components.ScenePreviewMedia
import gomeng.dev.stashplayer.core.ui.components.ScenePreviewTurn
import gomeng.dev.stashplayer.core.ui.components.SharedScenePreviewPlayer
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.random.Random

private enum class TvLibrarySort(val serverSort: String, val labelRes: Int) {
    Updated("updated_at", R.string.tv_sort_updated),
    Date("date", R.string.tv_sort_date),
    Rating("rating", R.string.tv_sort_rating),
    PlayCount("play_count", R.string.tv_sort_plays),
    Random("random", R.string.tv_sort_random),
}

@Composable
internal fun TvLibrary(
    profile: StashServerProfile,
    navigation: @Composable (() -> Unit)? = null,
    scope: TvEntityScope? = null,
    onExitScope: (() -> Unit)? = null,
    entityHeader: @Composable (() -> Unit)? = null,
) {
    val client = remember(profile) { StashGraphQlClient(profile) }
    val gridState = rememberLazyGridState()
    // One page is a whole number of rows, so no row is left half filled on any TV width.
    val configuration = LocalConfiguration.current
    val columns = remember(configuration.screenWidthDp) {
        tvGridColumnCount(configuration.screenWidthDp.dp - TvSideInset * 2 - TvGridContentPadding)
    }
    val pageSize = columns * TvGridRowsPerPage
    val spotlightHeight = (configuration.screenHeightDp * TvSpotlightHeightFraction).dp
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchButton = remember { FocusRequester() }
    val historyButton = remember { FocusRequester() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember(context) { StashLocalLibraryRepository(context) }
    val history = remember(repository) {
        repository.recentSearchTerms.catch { error ->
            if (error is IOException) emit(emptyList()) else throw error
        }
    }
    var showSearchHistory by remember { mutableStateOf(false) }
    val searchWriteError = stringResource(R.string.search_history_write_failed)
    var draft by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var resumable by remember { mutableStateOf(false) }
    var sortMode by remember(scope) { mutableStateOf(TvLibrarySort.Updated) }
    var randomSortKey by remember(scope) { mutableStateOf<String?>(null) }
    var favoritesOnly by remember(scope) { mutableStateOf(false) }
    val favoriteScenes by repository.favoriteScenes.collectAsState(initial = emptyList())
    var scenes by remember(scope) { mutableStateOf(emptyList<SceneCardModel>()) }
    var total by remember(scope) { mutableIntStateOf(0) }
    var page by remember(scope) { mutableIntStateOf(1) }
    var reload by remember(scope) { mutableIntStateOf(0) }
    var busy by remember(scope) { mutableStateOf(true) }
    var failed by remember(scope) { mutableStateOf(false) }
    var selected by remember { mutableStateOf<SceneCardModel?>(null) }
    var playing by remember { mutableStateOf(false) }
    var startFromBeginning by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var focusScene by remember { mutableStateOf<String?>(null) }
    var highlightedScene by remember { mutableStateOf<String?>(null) }
    var focusedSceneId by remember(scope) { mutableStateOf<String?>(null) }
    var previewTurn by remember(scope) { mutableStateOf<ScenePreviewTurn?>(null) }
    var initialRelatedFocus by remember { mutableStateOf(true) }

    fun loadFirstPage(
        newQuery: String,
        resumeOnly: Boolean,
        nextFavoritesOnly: Boolean = favoritesOnly,
        nextSortMode: TvLibrarySort = sortMode,
        nextRandomKey: String? = randomSortKey,
    ) {
        query = newQuery
        resumable = resumeOnly
        favoritesOnly = nextFavoritesOnly
        sortMode = nextSortMode
        randomSortKey = nextRandomKey
        scenes = emptyList()
        total = 0
        page = 1
        reload++
        focusScene = null
        highlightedScene = null
        previewTurn = null
        busy = true
    }

    fun recordSearch(text: String, favorite: Boolean? = null) {
        if (text.isBlank()) return
        coroutineScope.launch {
            try {
                repository.recordSearchTerm(text, favorite)
            } catch (_: IOException) {
                Toast.makeText(context, searchWriteError, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun submitSearch(text: String) {
        val normalized = normalizeStashDiscoveryQuery(text)
        draft = normalized
        loadFirstPage(normalized, false)
        recordSearch(normalized)
    }

    val effectiveFavorites = if (favoritesOnly && scope == null) favoriteScenes else null
    LaunchedEffect(scope, page, reload, pageSize, effectiveFavorites) {
        busy = true
        failed = false
        if (effectiveFavorites != null) {
            val trimmed = query.trim()
            val filtered = if (trimmed.isEmpty()) {
                effectiveFavorites
            } else {
                effectiveFavorites.filter { scene ->
                    scene.title.contains(trimmed, ignoreCase = true) ||
                        scene.studio.contains(trimmed, ignoreCase = true) ||
                        (scene.studioCode?.contains(trimmed, ignoreCase = true) == true)
                }
            }
            val ordered = if (sortMode == TvLibrarySort.Random) {
                val seed = randomSortKey?.substringAfter("random_", "")?.toIntOrNull() ?: 0
                filtered.shuffled(Random(seed))
            } else {
                filtered
            }
            scenes = ordered
            total = ordered.size
            if (initialRelatedFocus) {
                ordered.firstOrNull()?.let {
                    focusScene = it.id
                    initialRelatedFocus = false
                }
            }
            busy = false
            return@LaunchedEffect
        }
        try {
            val effectiveSort = when {
                resumable -> "last_played_at"
                sortMode == TvLibrarySort.Random -> randomSortKey ?: freshStashRandomServerSort("random", null)
                else -> sortMode.serverSort
            }
            val result = client.findSceneCardsPage(
                perPage = pageSize,
                page = page,
                query = query.ifBlank { null },
                sort = effectiveSort,
                videoFilter = StashVideoFilterState(
                    playbackState = if (resumable) StashPlaybackState.Resumable else null,
                ),
                performerId = scope?.id?.takeIf { scope.section == TvSection.Performers },
                studioId = scope?.id?.takeIf { scope.section == TvSection.Studios },
                includeStudioChildren = scope?.includeChildren == true,
            )
            val previousIds = scenes.mapTo(mutableSetOf()) { it.id }
            val newItems = result.scenes.filter { previousIds.add(it.id) }
            scenes = scenes + newItems
            total = if (newItems.isEmpty() || result.scenes.size < pageSize) scenes.size else result.totalCount
            if (page == 1) gridState.scrollToItem(0)
            if (scope == null || page > 1 || initialRelatedFocus) {
                newItems.firstOrNull()?.let {
                    focusScene = it.id
                    initialRelatedFocus = false
                }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (profile.baseUrl == TvDemoServerUrl) {
                Log.w("StashTvDemo", "Could not load example videos", failure)
            }
            failed = true
        } finally {
            busy = false
        }
    }

    val video = selected
    if (video != null) {
        fun closeVideo() {
            focusScene = video.id
            selected = null
            playing = false
            startFromBeginning = false
        }
        if (playing) {
            val nextScene = scenes.indexOfFirst { it.id == video.id }
                .takeIf { it >= 0 }
                ?.let { scenes.getOrNull(it + 1) }
            key(video.id) {
                TvPlayer(
                    client = client,
                    profile = profile,
                    scene = video,
                    nextScene = nextScene,
                    startFromBeginning = startFromBeginning,
                    initialPlaybackSpeed = playbackSpeed,
                    onPlaybackSpeedChange = { playbackSpeed = it },
                    onSwitchScene = { next, restartFromZero ->
                        selected = next
                        startFromBeginning = restartFromZero
                        playing = true
                    },
                    onClose = ::closeVideo,
                )
            }
        } else {
            TvSceneDetail(
                client = client,
                profile = profile,
                scene = video,
                onPlay = {
                    startFromBeginning = false
                    playing = true
                },
                onBack = ::closeVideo,
            )
        }
        return
    }

    val appContext = remember(context) { context.applicationContext }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val sharedPreviewPlayer = remember(profile, scope, resumed, appContext) {
        if (resumed) SharedScenePreviewPlayer(appContext) else null
    }
    DisposableEffect(sharedPreviewPlayer) {
        onDispose { sharedPreviewPlayer?.release() }
    }

    LaunchedEffect(focusScene) {
        val target = focusScene ?: return@LaunchedEffect
        val index = scenes.indexOfFirst { it.id == target }
        if (index >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.key == "scene-$target" }) {
            // The library's first page already shows the spotlight above the card, and scrolling it
            // into view before the grid has been measured would push the banner off screen.
            if (scope == null && page == 1) return@LaunchedEffect
            // Leading full-span items: the spotlight on the library page and/or the entity header.
            val leading = (if (scope == null && scenes.isNotEmpty()) 1 else 0) +
                (if (entityHeader == null) 0 else 1)
            gridState.scrollToItem(index + leading)
        }
    }
    // The focused first card drags the grid up before the first layout is measured, which cuts the
    // spotlight. Re-anchor once when the first page arrives; returning from playback keeps the
    // viewer's scroll position.
    var topAnchored by remember(scope) { mutableStateOf(false) }
    LaunchedEffect(scenes.isNotEmpty(), topAnchored) {
        if (!topAnchored && scenes.isNotEmpty()) {
            delay(200)
            gridState.scrollToItem(0)
            topAnchored = true
        }
    }
    LaunchedEffect(focusedSceneId, selected, showSearchHistory, scenes, resumed) {
        previewTurn = null
        if (selected != null || showSearchHistory || !resumed) return@LaunchedEffect
        val scene = scenes.firstOrNull { it.id == focusedSceneId } ?: return@LaunchedEffect
        if (scene.previewWebpUrl.isNullOrBlank() && scene.previewVideoUrl.isNullOrBlank()) return@LaunchedEffect
        delay(900)
        val turn = ScenePreviewTurn(scene.id)
        previewTurn = turn
        try {
            turn.finished.await()
        } finally {
            if (previewTurn === turn) previewTurn = null
        }
    }

    BackHandler(enabled = onExitScope != null) { onExitScope?.invoke() }
    BackHandler(enabled = query.isNotBlank() || resumable || favoritesOnly) {
        draft = ""
        loadFirstPage("", resumeOnly = false, nextFavoritesOnly = false)
    }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val metadataStyle = MaterialTheme.typography.labelMedium
    val titleStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    // All cards use the tallest caption on this page, so wrapped dates do not stagger the grid.
    val captionHeight = remember(scenes, columns, configuration.screenWidthDp, density, measurer, metadataStyle, titleStyle) {
        with(density) {
            val gridWidth = configuration.screenWidthDp.dp - TvSideInset * 2 - TvGridContentPadding
            val textWidth = ((gridWidth - TvTileSpacing * (columns - 1)) / columns - 20.dp)
                .toPx().toInt().coerceAtLeast(1)
            val gap = 8.dp.roundToPx()
            val titleHeight = measurer.measure("影片", titleStyle, maxLines = 1).size.height
            val baselineHeight = measurer.measure("2024-03-29", metadataStyle, maxLines = 1).size.height
            val metadataHeight = scenes.maxOfOrNull { scene ->
                val code = scene.studioCode?.let {
                    measurer.measure(it, metadataStyle.copy(fontWeight = FontWeight.SemiBold),
                        constraints = Constraints(maxWidth = textWidth)).size
                }
                val date = scene.releaseDate?.let { measurer.measure(it, metadataStyle, maxLines = 1).size }
                when {
                    code == null -> date?.height ?: baselineHeight
                    date == null -> code.height
                    code.width + gap + date.width <= textWidth -> maxOf(code.height, date.height)
                    else -> code.height + date.height
                }
            } ?: baselineHeight
            ((titleHeight + metadataHeight).toDp() + 8.dp).coerceAtLeast(54.dp)
        }
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = TvSideInset, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        navigation?.invoke()
        if (scope == null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (resumable) R.string.tv_resume else R.string.tv_library),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.tv_search)) },
                    modifier = Modifier.widthIn(max = 232.dp).onTvTextFieldKeys(
                        onEdit = { keyboard?.show() },
                        onDown = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        searchButton.requestFocus()
                        submitSearch(draft)
                    }),
                )
                TvButton(stringResource(R.string.tv_submit_search), {
                    keyboard?.hide()
                    submitSearch(draft)
                }, Modifier.focusRequester(searchButton))
                TvButton(stringResource(R.string.tv_search_history), {
                    keyboard?.hide()
                    showSearchHistory = true
                }, Modifier.focusRequester(historyButton))
                TvButton(
                    stringResource(if (favoritesOnly) R.string.tv_favorites_only_on else R.string.tv_favorites_only_off),
                    {
                        val nextFavorites = !favoritesOnly
                        loadFirstPage(query, resumeOnly = false, nextFavoritesOnly = nextFavorites)
                    },
                )
                TvButton(
                    stringResource(R.string.tv_sort_label, stringResource(sortMode.labelRes)),
                    {
                        val nextSort = TvLibrarySort.entries[(sortMode.ordinal + 1) % TvLibrarySort.entries.size]
                        val nextSeed = if (nextSort == TvLibrarySort.Random) {
                            freshStashRandomServerSort("random", randomSortKey)
                        } else {
                            null
                        }
                        loadFirstPage(
                            query,
                            resumeOnly = false,
                            nextFavoritesOnly = favoritesOnly,
                            nextSortMode = nextSort,
                            nextRandomKey = nextSeed,
                        )
                    },
                )
                TvButton(stringResource(if (resumable) R.string.tv_library else R.string.tv_resume), {
                    draft = ""
                    loadFirstPage("", resumeOnly = !resumable, nextFavoritesOnly = false)
                })
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(TvTileSpacing),
            horizontalArrangement = Arrangement.spacedBy(TvTileSpacing),
        ) {
            if (scope == null) {
                // The spotlight is the first row of the grid, so it scrolls away with the list
                // instead of staying pinned above it.
                val spotlight = scenes.firstOrNull { it.id == highlightedScene } ?: scenes.firstOrNull()
                if (spotlight != null) {
                    item(key = "spotlight", span = { GridItemSpan(maxLineSpan) }) {
                        TvSceneSpotlight(profile, spotlight, spotlightHeight) {
                            selected = spotlight
                            startFromBeginning = false
                        }
                    }
                }
            }
            if (entityHeader != null) item(key = "entity-header", span = { GridItemSpan(maxLineSpan) }) {
                entityHeader()
            }
            items(scenes, key = { "scene-${it.id}" }) { scene ->
                val activeTurn = previewTurn?.takeIf { it.card == scene.id }
                TvBrowseTile(
                    profile = profile,
                    image = scene.thumbnailUrl,
                    title = scene.title,
                    subtitle = scene.studio,
                    studioCode = scene.studioCode,
                    releaseDate = scene.releaseDate,
                    captionHeight = captionHeight,
                    duration = scene.durationText,
                    progress = scene.progress,
                    playable = true,
                    requestFocus = focusScene == scene.id,
                    onFocused = {
                        highlightedScene = scene.id
                        focusedSceneId = scene.id
                        if (focusScene == scene.id) focusScene = null
                    },
                    onOpen = {
                        selected = scene
                        startFromBeginning = false
                        playing = true
                    },
                    isPreviewing = activeTurn != null && sharedPreviewPlayer != null,
                    previewContent = activeTurn?.let { turn ->
                        sharedPreviewPlayer?.let { player ->
                            { ScenePreviewMedia(scene, profile, turn, Modifier.fillMaxSize(), sharedPlayer = player) }
                        }
                    },
                )
            }
            item(key = "tv-library-footer", span = { GridItemSpan(maxLineSpan) }) {
                val footerFocus = remember { FocusRequester() }
                LaunchedEffect(failed, busy, scenes.isEmpty()) {
                    if (failed && scenes.isEmpty()) footerFocus.requestFocus()
                    else if (!busy && scenes.isEmpty() && scope == null) searchButton.requestFocus()
                }
                Row(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when {
                        failed -> {
                            Text(stringResource(R.string.tv_list_error))
                            TvButton(stringResource(R.string.tv_retry), { reload++ }, Modifier.focusRequester(footerFocus))
                        }
                        busy -> Text(stringResource(R.string.tv_loading))
                        scenes.isEmpty() -> Text(stringResource(R.string.tv_empty))
                        scenes.size < total -> TvButton(stringResource(R.string.tv_load_more), { page++ })
                    }
                }
            }
        }
    }
    if (showSearchHistory && scope == null) {
        val terms by history.collectAsState(initial = emptyList())
        TvSearchHistoryDialog(
            terms = terms,
            onDismiss = {
                showSearchHistory = false
                historyButton.requestFocus()
            },
            onSearch = { term ->
                showSearchHistory = false
                searchButton.requestFocus()
                submitSearch(term)
            },
            onFavorite = { term -> recordSearch(term.query, !term.favorite) },
        )
    }
}

@Composable
private fun TvSearchHistoryDialog(
    terms: List<RecentSearchTerm>,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onFavorite: (RecentSearchTerm) -> Unit,
) {
    val closeFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.tv_search_history), style = MaterialTheme.typography.titleLarge)
                    TvButton(stringResource(R.string.tv_back), onDismiss, Modifier.focusRequester(closeFocus))
                }
                if (terms.isEmpty()) {
                    Text(stringResource(R.string.tv_search_history_empty))
                } else {
                    LazyColumn(Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(terms.size, key = { terms[it].query }) { index ->
                            val term = terms[index]
                            val favoriteAction = stringResource(
                                if (term.favorite) R.string.search_history_unfavorite else R.string.search_history_favorite,
                                term.query,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TvButton(term.query, { onSearch(term.query) }, Modifier.weight(1f))
                                TvButton(if (term.favorite) "★" else "☆", { onFavorite(term) },
                                    Modifier.semantics { contentDescription = favoriteAction })
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { closeFocus.requestFocus() }
    }
}
