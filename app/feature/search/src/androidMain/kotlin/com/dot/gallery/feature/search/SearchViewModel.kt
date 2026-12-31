package com.dot.gallery.feature.search

import android.content.Context
import com.dot.gallery.core.smart.VideoFrameSampler
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dot.gallery.cloud.data.repository.CloudRepository
import com.dot.gallery.core.MediaDistributor
import com.dot.gallery.core.Settings
import com.dot.gallery.core.ml.ModelStatus
import com.dot.gallery.data.dao.SmartScanDao
import com.dot.gallery.domain.model.LocationMedia
import com.dot.gallery.domain.model.Media
import com.dot.gallery.data.entity.MediaMetadata
import com.dot.gallery.data.model.MediaMetadataState
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.data.repository.MediaRepository
import com.dot.gallery.domain.util.MediaGroupType
import com.dot.gallery.domain.util.MediaOrder
import com.dot.gallery.domain.util.getUri
import com.dot.gallery.feature.help.domain.HelpSearchIndex
import com.dot.gallery.feature.help.domain.HelpSearchItem
import com.dot.gallery.feature.help.domain.HelpTipMatch
import com.dot.gallery.feature.help.search.HelpFuzzyMatcher
import com.dot.gallery.feature.library.CategoryMedia
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.cloud.core.matches
import com.dot.gallery.core.presentation.util.selectedMedia
import com.dot.gallery.cloud.offline.OfflineModeManager
import com.dot.gallery.core.ml.ModelManager
import com.dot.gallery.feature.classifier.ui.search.RemoteSearchProvider
import com.dot.gallery.feature.classifier.ui.search.SearchHelper
import com.dot.gallery.feature.classifier.ui.search.SearchIndexerState
import com.dot.gallery.feature.classifier.ui.search.SearchMediaItem
import com.dot.gallery.feature.classifier.ui.search.SearchResultsState
import com.dot.gallery.feature.classifier.ui.search.SearchSourceKind
import com.dot.gallery.core.ocr.repository.OcrRepository
import com.dot.gallery.core.logging.printWarn
import com.dot.gallery.feature.classifier.ui.search.TypedSearchSuggestion
import com.dot.gallery.feature.classifier.ui.search.matchTypedSuggestions
import com.dot.gallery.feature.classifier.ui.components.CategoryCarouselItem
import com.dot.gallery.feature.library.location.MapGeoMediaSource
import com.dot.gallery.domain.util.isCloud
import com.dot.gallery.domain.util.isFavorite
import com.dot.gallery.domain.uri.query
import com.dot.gallery.feature.classifier.ui.search.deriveSearchIndexerState
import com.dot.gallery.feature.classifier.ui.search.toReadableMimeType
import com.dot.gallery.domain.util.mapMediaToItem
import com.dot.gallery.domain.model.definedTimestamp
import com.dot.gallery.domain.util.groupKey
import com.dot.gallery.domain.util.classifyGroupType
import com.dot.gallery.feature.search.generated.resources.Res
import com.dot.gallery.feature.search.generated.resources.ai_models_not_installed
import com.dot.gallery.feature.search.generated.resources.group_type_bursts
import com.dot.gallery.feature.search.generated.resources.group_type_edits
import com.dot.gallery.feature.search.generated.resources.group_type_raw_jpg
import com.dot.gallery.feature.search.generated.resources.long_exposures
import com.dot.gallery.feature.search.generated.resources.motion_photos
import com.dot.gallery.feature.search.generated.resources.night_mode
import com.dot.gallery.feature.search.generated.resources.panoramas
import com.dot.gallery.feature.search.generated.resources.photospheres
import com.dot.gallery.feature.search.generated.resources.search_failed
import com.dot.gallery.feature.search.generated.resources.visual_search_failed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString




/** A query such as "image/png" or "video/…" filters by file type. */
private val MIME_TYPE_QUERY = Regex("^[a-zA-Z0-9!#$&^_.+-]+/[a-zA-Z0-9!#$&-^_.+*]*$")

fun <T, K> reconcileSearchResults(
    previousResults: List<T>,
    currentMedia: List<T>,
    identity: (T) -> K,
): List<T> {
    val currentById = currentMedia.associateBy(identity)
    return previousResults.mapNotNull { currentById[identity(it)] }
}

fun <T> dateOrderedSearchResults(
    results: List<T>,
    timestamp: (T) -> Long,
): List<T> = results.sortedByDescending(timestamp)

/**
 * Scores for ordered provider hits that carry no relevance value of their own
 * (e.g. Immich smart search): the first hit scores 0.95 and the last 0.5, so
 * remote results interleave with local cosine hits without outranking exact
 * local matches.
 */
fun <T> rankedRemoteHits(remote: List<T>): List<Pair<Float, T>> =
    remote.mapIndexed { index, item ->
        val score = if (remote.size <= 1) 0.95f
        else 0.95f - 0.45f * index / (remote.size - 1)
        score to item
    }

fun <T, K> smartSearchMediaPool(
    timelineMedia: List<T>,
    completeLocalMedia: List<T>,
    includeIgnoredAlbums: Boolean,
    identity: (T) -> K,
    isSearchableIgnoredMedia: (T) -> Boolean,
    sort: (List<T>) -> List<T>
): List<T> {
    if (!includeIgnoredAlbums) return timelineMedia
    val includedIds = timelineMedia.mapTo(hashSetOf(), identity)
    val ignoredMedia = completeLocalMedia.filter { item ->
        identity(item) !in includedIds && isSearchableIgnoredMedia(item)
    }
    return sort(timelineMedia + ignoredMedia)
}

/**
 * Album-name match for search queries. Local items match [albumLabel] exactly;
 * cloud items also match the remote folder name inside [relativePath]
 * ("<Provider>/<remote folder path>"), so a remote `Screenshots/` folder
 * answers the Screenshots chip even though the item's albumLabel is the
 * provider name. Immich items carry just "<Provider>" and never folder-match.
 */
fun matchesAlbumQuery(albumLabel: String, relativePath: String, isCloud: Boolean, query: String): Boolean {
    if (albumLabel == query) return true
    if (!isCloud) return false
    val folder = relativePath.substringAfter('/', "").substringAfterLast('/')
    return folder.isNotEmpty() && folder == query
}

/** Manufacturer and model, as shown on a camera chip. */
private val MediaMetadata.cameraName: String
    get() = "${manufacturerName.orEmpty()} ${modelName.orEmpty()}".trim()

class SearchViewModel @Inject constructor(
    mediaDistributor: MediaDistributor,
    mapGeoMediaSource: MapGeoMediaSource,
    smartScanDao: SmartScanDao,
    private val searchHelper: SearchHelper,
    repository: MediaRepository,
    private val modelManager: ModelManager,
    private val cloudRepository: CloudRepository,
    private val offlineModeManager: OfflineModeManager,
    private val videoFrameSampler: VideoFrameSampler,
    private val remoteSearchProvider: RemoteSearchProvider,
    private val ocrRepository: OcrRepository,
    private val context: Context
) : ViewModel() {

    val isModelAvailable: StateFlow<Boolean> = modelManager.activeSearchModelStatus()
        .map { it == ModelStatus.READY }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = modelManager.isReady(modelManager.activeSearchModel)
        )

    private val imageRecords = mediaDistributor.imageEmbeddingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private var _query = MutableStateFlow("")
    val query = _query.asStateFlow()

    /** In-memory help/tips index backing the inline "Help" search section. */
    private var helpSearchItemsCache: List<HelpSearchItem>? = null
    private suspend fun helpSearchItems(): List<HelpSearchItem> =
        helpSearchItemsCache ?: HelpSearchIndex.buildTips().also { helpSearchItemsCache = it }

    /**
     * Tips that strongly match the current query ([HelpTipMatch]), resolved instantly and
     * independently of the media search pipeline ([searchJob]). Cancelling the media search
     * never clears these, so both result kinds coexist over one query string. The fuzzy
     * ranking only orders them; a loose fuzzy hit alone no longer puts a tip in photo search.
     */
    val tipResults: StateFlow<List<HelpSearchItem>> = _query
        .map { q ->
            if (q.isBlank()) emptyList()
            else HelpTipMatch.strongMatches(HelpFuzzyMatcher.search(helpSearchItems(), q, limit = 50), q).take(8)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _selectedImageMedia = MutableStateFlow<UriMedia?>(null)
    val selectedImageMedia = _selectedImageMedia.asStateFlow()

    private val _searchResultsState = MutableStateFlow(SearchResultsState())

    private val dateFormats = mediaDistributor.dateFormatsFlow

    // Top categories for the search screen carousel (matching LibraryScreen style)
    val topCategories: StateFlow<ImmutableList<CategoryMedia>> = combine(
        repository.getTopCategories(8),
        mediaDistributor.timelineMediaFlow
    ) { categories, mediaState ->
        val mediaMap = mediaState.media.associateBy { it.id }
        categories.map { category ->
            CategoryMedia(
                category = category,
                thumbnailMedia = category.thumbnailMediaId?.let { mediaMap[it] }
            )
        }.toImmutableList()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = persistentListOf()
    )

    // Top locations for the search screen carousel (matching LibraryScreen style)
    private val geoMedia = mapGeoMediaSource.mergedGeoMedia(
        localGeoMedia = mediaDistributor.geoMediaFlow,
        timelineMedia = mediaDistributor.timelineMediaFlow,
    )
    private val allLocations: StateFlow<List<LocationMedia>> = mapGeoMediaSource.mergedLocations(
        localLocations = mediaDistributor.locationsMediaFlow,
        geoMedia = geoMedia,
        timelineMedia = mediaDistributor.timelineMediaFlow,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val topLocations: StateFlow<ImmutableList<LocationMedia>> = allLocations
        .map { it.take(10).toImmutableList() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = persistentListOf()
        )

    private val allCategories: StateFlow<List<CategoryCarouselItem>> = combine(
        repository.getCategoriesWithMediaCount(),
        mediaDistributor.timelineMediaFlow
    ) { categories, mediaState ->
        val mediaMap = mediaState.media.associateBy { it.id }
        categories.filter { it.mediaCount > 0 }.map { category ->
            CategoryCarouselItem(
                id = category.id,
                name = category.name,
                mediaCount = category.mediaCount,
                thumbnailMedia = category.thumbnailMediaId?.let { mediaMap[it] },
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Categories, places and albums matching what is being typed, before a search runs. */
    val typedSuggestions: StateFlow<List<TypedSearchSuggestion>> = combine(
        _query,
        allCategories,
        allLocations,
        mediaDistributor.albumsFlow
    ) { query, categories, locations, albumState ->
        matchTypedSuggestions(
            query = query,
            categories = categories,
            locations = locations,
            albums = albumState.albums,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ignoredMediaSource = Settings.SmartFeatures.includeIgnoredAlbums(context)
        .flatMapLatest { includeIgnoredAlbums ->
            if (includeIgnoredAlbums) {
                repository.getCompleteMedia().map { includeIgnoredAlbums to it.data.orEmpty() }
            } else {
                flowOf(includeIgnoredAlbums to emptyList())
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val allMedia = combine(
        mediaDistributor.timelineMediaFlow,
        ignoredMediaSource,
        mediaDistributor.blacklistedAlbumsFlow,
        repository.getLockedAlbums()
    ) { timelineState, (includeIgnoredAlbums, completeLocalMedia), ignoredAlbums, lockedAlbums ->
        val lockedAlbumIds = lockedAlbums.mapTo(hashSetOf()) { it.id }
        val unlockedTimelineMedia = timelineState.media.filterNot { it.albumID in lockedAlbumIds }
        timelineState.copy(
            media = smartSearchMediaPool(
                timelineMedia = unlockedTimelineMedia,
                completeLocalMedia = completeLocalMedia,
                includeIgnoredAlbums = includeIgnoredAlbums,
                identity = { it.id },
                isSearchableIgnoredMedia = { item ->
                    item.albumID !in lockedAlbumIds && ignoredAlbums.any { it.matchesMedia(item) }
                },
                sort = MediaOrder.Default::sortMedia
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MediaState()
    )

    private val _scope = MutableStateFlow<SearchScope?>(null)

    /** The page whose photos alone are searched, or null when everything is. */
    val scope = _scope.asStateFlow()

    /** What the current [scope] makes searchable. */
    private class Pool(val scope: SearchScope?, val isLoading: Boolean, val library: SearchLibrary)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pool: StateFlow<Pool> = _scope
        .flatMapLatest { scope -> (scope?.media ?: allMedia).map { scope to it } }
        .mapLatest { (scope, state) ->
            updateQueriedMedia(state)
            Pool(scope, state.isLoading, SearchLibrary(state.media))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Pool(null, true, SearchLibrary(emptyList())))

    /** Waits for the photos of the current scope, so a search never runs on the previous ones. */
    private suspend fun library(): SearchLibrary =
        pool.first { it.scope === _scope.value && !it.isLoading }.library

    val searchableMediaIds: StateFlow<Set<Long>> = pool
        .map { it.library.byId.keys }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // --- What the search home offers to browse, counted within the current scope ---

    private val browsableMedia: Flow<List<UriMedia>> = pool.map { it.library.media }

    private fun <T> Flow<ImmutableList<T>>.asHomeSection(): StateFlow<ImmutableList<T>> =
        flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    // File types, readable labels
    val topMimeTypes: StateFlow<ImmutableList<SearchMediaItem>> = browsableMedia
        .map { media ->
            media.groupBy { it.mimeType }
                .map { (mimeType, matching) ->
                    SearchMediaItem(
                        key = mimeType,
                        label = mimeType.toReadableMimeType(),
                        media = matching.firstOrNull(),
                        count = matching.size
                    )
                }
                .sortedByDescending { it.count }
                .take(10)
                .toImmutableList()
        }
        .asHomeSection()

    // Camera/lens models, by manufacturer + model
    val topLensModels: StateFlow<ImmutableList<SearchMediaItem>> = combine(
        mediaDistributor.metadataFlow,
        pool
    ) { metadataState, pool ->
        metadataState.metadata
            .filter { !it.modelName.isNullOrEmpty() && it.mediaId in pool.library.byId }
            .groupBy { it.cameraName }
            .map { (lensModel, matching) ->
                SearchMediaItem(
                    key = lensModel,
                    label = lensModel,
                    media = pool.library.byId[matching.first().mediaId],
                    count = matching.size
                )
            }
            .sortedByDescending { it.count }
            .take(10)
            .toImmutableList()
    }.asHomeSection()

    // Media modes: night mode, panorama, photosphere, long exposure, motion photo
    private class MediaModeSpec(
        val key: String,
        val labelRes: StringResource,
        val predicate: (MediaMetadata) -> Boolean
    )

    private val mediaModeSpecs = listOf(
        MediaModeSpec("night_mode", Res.string.night_mode) { it.isNightMode },
        MediaModeSpec("panorama", Res.string.panoramas) { it.isPanorama },
        MediaModeSpec("photosphere", Res.string.photospheres) { it.isPhotosphere },
        MediaModeSpec("long_exposure", Res.string.long_exposures) { it.isLongExposure },
        MediaModeSpec("motion_photo", Res.string.motion_photos) { it.isMotionPhoto },
    )

    val topMediaModes: StateFlow<ImmutableList<SearchMediaItem>> = combine(
        mediaDistributor.metadataFlow,
        pool
    ) { metadataState, pool ->
        mediaModeSpecs.mapNotNull { spec ->
            val matching = metadataState.metadata.filter { spec.predicate(it) && it.mediaId in pool.library.byId }
            if (matching.isEmpty()) null
            else SearchMediaItem(
                key = spec.key,
                label = getString(spec.labelRes),
                media = pool.library.byId[matching.first().mediaId],
                count = matching.size
            )
        }.toImmutableList()
    }.asHomeSection()

    // Media groupings: bursts, RAW+JPG pairs, edits
    private class GroupTypeSpec(
        val type: MediaGroupType,
        val key: String,
        val labelRes: StringResource
    )

    private val groupTypeSpecs = listOf(
        GroupTypeSpec(MediaGroupType.BURST, "bursts", Res.string.group_type_bursts),
        GroupTypeSpec(MediaGroupType.RAW_JPG, "raw_jpg", Res.string.group_type_raw_jpg),
        GroupTypeSpec(MediaGroupType.EDITS, "edits", Res.string.group_type_edits),
    )

    val topGroupTypes: StateFlow<ImmutableList<SearchMediaItem>> = browsableMedia
        .map { media ->
            val groups = media.groupBy { it.groupKey }.values.filter { it.size > 1 }
            groupTypeSpecs.mapNotNull { spec ->
                val matching = groups.filter { it.classifyGroupType() == spec.type }.flatten()
                if (matching.isEmpty()) null
                else SearchMediaItem(
                    key = spec.key,
                    label = getString(spec.labelRes),
                    media = matching.first(),
                    count = matching.size
                )
            }.toImmutableList()
        }
        .asHomeSection()

    val searchResultsState: StateFlow<SearchResultsState> = combine(
        _searchResultsState,
        searchableMediaIds,
        dateFormats
    ) { state, searchableIds, formats ->
        val filteredMedia = state.results.media.filter { it.id in searchableIds }
        if (filteredMedia.size == state.results.media.size) state else if (state.isRelevanceSearch) {
            val filteredIds = filteredMedia.mapTo(hashSetOf()) { it.id }
            val (filteredResults, filteredDateResults) = mapRelevanceResults(
                media = filteredMedia,
                error = state.results.error,
                groupSimilarMedia = state.results.mediaGroups.isNotEmpty(),
                cloudBackups = state.results.cloudBackups.filterKeys { it in filteredIds },
                formats = formats
            )
            state.copy(
                results = filteredResults.copy(isLoading = state.results.isLoading),
                dateResults = filteredDateResults.copy(isLoading = state.results.isLoading)
            )
        } else {
            state.copy(
                results = mapMediaToItem(
                    data = filteredMedia,
                    error = state.results.error,
                    albumId = -1L,
                    groupSimilarMedia = state.results.mediaGroups.isNotEmpty(),
                    defaultDateFormat = formats.first,
                    extendedDateFormat = formats.second,
                    weeklyDateFormat = formats.third
                ).copy(isLoading = state.results.isLoading)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchResultsState())

    private val metadata = mediaDistributor.metadataFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = MediaMetadataState()
        )

    /** Where a typed query is looked up. Add a [SearchSource] here to make more searchable. */
    private val textSources: List<SearchSource<String>> = listOf(
        MetadataSource { metadata.value.metadata },
        TagSource(cloudRepository),
        PhotoTextSource(ocrRepository),
        NameSource,
        SmartTextSource(searchHelper) { imageRecords.value },
        ServerSmartSource(cloudRepository),
        HandoverTextSource(remoteSearchProvider),
        ServerTextSource(cloudRepository),
    )

    /** Where "more like this photo" is looked up. */
    private val imageSources: List<SearchSource<UriMedia>> = listOf(
        SmartImageSource(context, searchHelper, videoFrameSampler) { imageRecords.value },
        ServerImageSource(cloudRepository),
        HandoverImageSource(remoteSearchProvider),
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchIndexerState = smartScanDao.observeActiveRun()
        .flatMapLatest { run ->
            if (run == null) flowOf(SearchIndexerState())
            else smartScanDao.observePhases(run.runId).map { phases -> deriveSearchIndexerState(run, phases) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchIndexerState())

    private var searchJob: Job? = null

    fun addHistory(query: String) {
        viewModelScope.launch {
            Settings.Search.addHistory(context, query)
        }
    }

    private var removingHistoryJob: Job? = null
    fun removeHistory(query: String) {
        if (removingHistoryJob == null || removingHistoryJob?.isCompleted == true) {
            removingHistoryJob = viewModelScope.launch {
                Settings.Search.removeHistory(context, query)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            Settings.Search.clearHistory(context)
        }
    }

    fun addImageHistory(media: UriMedia) {
        viewModelScope.launch {
            Settings.Search.addImageHistory(context, media.id, media.label, media.getUri().toString())
        }
    }

    fun removeImageHistory(mediaId: Long) {
        if (removingHistoryJob == null || removingHistoryJob?.isCompleted == true) {
            removingHistoryJob = viewModelScope.launch {
                Settings.Search.removeImageHistory(context, mediaId)
            }
        }
    }

    private var lastSearch: (() -> Unit)? = null

    /** Runs the last search again, whatever kind it was. */
    fun retrySearch() {
        lastSearch?.invoke()
    }

    private val _session = MutableStateFlow<Any?>(null)

    /** The search the results belong to. */
    val session = _session.asStateFlow()

    /** Begins a new search, in [scope] if given. Call [end] with the same [session] when it is over. */
    fun start(session: Any, scope: SearchScope?, query: String) {
        clearQuery()
        _scope.value = scope
        _session.value = session
        if (query.isNotEmpty()) setQuery(query)
    }

    /** Lets go of what [session] found and of its page's photos; this view model outlives the search. */
    fun end(session: Any) {
        if (_session.value !== session) return
        clearQuery()
        lastSearch = null
        _scope.value = null
        _session.value = null
    }

    /** Leaves the scope and repeats the search on everything. */
    fun searchEverywhere() {
        _scope.value = null
        if (_searchResultsState.value.hasSearched) retrySearch()
    }

    fun clearQuery() {
        searchJob?.cancel()
        _query.value = ""
        _selectedImageMedia.value = null
        _searchResultsState.value = SearchResultsState()
    }

    fun setSelectedMedia(media: UriMedia) {
        _selectedImageMedia.value = media
        addImageHistory(media)
        searchByImage(media)
    }

    fun restoreImageSearch(mediaId: Long) {
        val media = pool.value.library.byId[mediaId] ?: return
        _selectedImageMedia.value = media
        searchByImage(media)
    }

    fun clearSelectedMedia() {
        searchJob?.cancel()
        _selectedImageMedia.value = null
        _searchResultsState.value = SearchResultsState()
    }

    fun searchByImage(media: UriMedia) {
        _query.value = ""
        launchSearch(Res.string.visual_search_failed) {
            showResults(searchingState())
            showHits(imageSources, media, Res.string.visual_search_failed)
        }
    }

    /** Replaces the running search with [block]; anything it throws shows [failedMessage]. */
    private fun launchSearch(failedMessage: StringResource, block: suspend () -> Unit) {
        lastSearch = { launchSearch(failedMessage, block) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                printWarn("search", "Search failed", mapOf("error" to error.toString()))
                showResults(errorState(failedMessage))
            }
        }
    }

    /** Asks every available source and shows what is found as each one answers. */
    private suspend fun <Q> showHits(sources: List<SearchSource<Q>>, query: Q, failedMessage: StringResource) {
        val allowServers = Settings.SmartFeatures.providerSmartSearch(context).first() &&
            !offlineModeManager.effectiveOfflineNow
        val active = sources.filter { source ->
            source.isAvailable && (allowServers || source.kind != SearchSourceKind.Server)
        }
        runSearch(active, query, library()).collect { progress ->
            showResults(progress.toResultsState(failedMessage))
        }
    }

    private suspend fun SearchProgress.toResultsState(failedMessage: StringResource): SearchResultsState {
        // The library can change while a slow source runs.
        val library = library()
        val media = hits.ranked.mapNotNull { (_, media) -> library.byId[media.id] }
        if (media.isEmpty() && hits.text.isEmpty()) {
            if (pending.isNotEmpty()) return searchingState(pending)
            if (!answered && failed.isEmpty()) return errorState(Res.string.ai_models_not_installed)
            if (failed.isNotEmpty()) return errorState(failedMessage)
        }
        val (results, dateResults) = mapRelevanceResults(media)
        return SearchResultsState(
            hasSearched = true,
            isRelevanceSearch = true,
            results = results,
            dateResults = dateResults,
            textMatches = hits.text,
            pending = pending,
            failed = failed,
        )
    }

    private fun searchingState(pending: Set<SearchSourceKind> = emptySet()) = SearchResultsState(
        hasSearched = true,
        isSearching = true,
        results = MediaState(isLoading = true),
        pending = pending,
    )

    private suspend fun errorState(message: StringResource) = SearchResultsState(
        hasSearched = true,
        results = MediaState(error = getString(message), isLoading = false),
    )

    /** Publishes [state] unless the search that produced it has been replaced meanwhile. */
    private suspend fun showResults(state: SearchResultsState) {
        currentCoroutineContext().ensureActive()
        _searchResultsState.value = state
    }

    private suspend fun showMedia(media: List<UriMedia>, groupSimilarMedia: Boolean = false) {
        val results = mapResults(media, groupSimilarMedia = groupSimilarMedia)
        showResults(SearchResultsState(hasSearched = true, results = results))
    }

    /** Shows the searchable media [select] picks, with [label] as the visible query. */
    private fun showFiltered(
        label: String,
        groupSimilarMedia: Boolean = false,
        select: (List<UriMedia>) -> List<UriMedia>,
    ) {
        _query.value = label
        launchSearch(Res.string.search_failed) { showMedia(select(library().media), groupSimilarMedia) }
    }

    private fun showFiltered(
        label: StringResource,
        groupSimilarMedia: Boolean = false,
        select: (List<UriMedia>) -> List<UriMedia>,
    ) {
        launchSearch(Res.string.search_failed) {
            _query.value = getString(label)
            showMedia(select(library().media), groupSimilarMedia)
        }
    }

    private suspend fun mapResults(
        media: List<UriMedia>,
        error: String = "",
        groupSimilarMedia: Boolean = false,
        cloudBackups: Map<Long, List<UriMedia>> = emptyMap(),
        formats: Triple<String, String, String> = dateFormats.value,
    ): MediaState<UriMedia> = mapMediaToItem(
        data = media,
        error = error,
        albumId = -1L,
        groupSimilarMedia = groupSimilarMedia,
        cloudBackups = cloudBackups,
        defaultDateFormat = formats.first,
        extendedDateFormat = formats.second,
        weeklyDateFormat = formats.third
    )

    private suspend fun mapRelevanceResults(
        media: List<UriMedia>,
        error: String = "",
        groupSimilarMedia: Boolean = false,
        cloudBackups: Map<Long, List<UriMedia>> = emptyMap(),
        formats: Triple<String, String, String> = dateFormats.value,
    ): Pair<MediaState<UriMedia>, MediaState<UriMedia>> {
        suspend fun map(data: List<UriMedia>) = mapResults(data, error, groupSimilarMedia, cloudBackups, formats)
        return map(media) to map(dateOrderedSearchResults(media, UriMedia::definedTimestamp))
    }

    private suspend fun updateQueriedMedia(newMediaState: MediaState<UriMedia>) {
        val resultsState = _searchResultsState.value
        if (newMediaState.error.isNotEmpty()) {
            if (resultsState.hasSearched) {
                _searchResultsState.emit(
                    resultsState.copy(
                        isSearching = false,
                        results = resultsState.results.copy(
                            error = newMediaState.error,
                            isLoading = false,
                        )
                    )
                )
            }
            return
        }

        val selectedMedia = _selectedImageMedia.value
        // The picked photo may come from outside the scope.
        if (selectedMedia != null && (newMediaState.media + allMedia.value.media).none { it.id == selectedMedia.id }) {
            searchJob?.cancel()
            _selectedImageMedia.value = null
            _searchResultsState.emit(SearchResultsState())
            return
        }
        if (_query.value.isEmpty() && selectedMedia == null) return
        // A running search publishes fresh results itself; rebuilding the ones it has shown so far
        // could overwrite its last update.
        if (!resultsState.hasSearched || resultsState.isSearching || resultsState.pending.isNotEmpty()) return

        val updatedResults = reconcileSearchResults(
            previousResults = resultsState.results.media,
            currentMedia = newMediaState.media,
            identity = { it.id },
        )
        val updatedIds = updatedResults.mapTo(hashSetOf()) { it.id }
        val formats = dateFormats.value
        val cloudBackups = resultsState.results.cloudBackups.filterKeys { it in updatedIds }
        if (resultsState.isRelevanceSearch) {
            val (rebuiltResults, rebuiltDateResults) = mapRelevanceResults(
                media = updatedResults,
                error = resultsState.results.error,
                groupSimilarMedia = resultsState.results.mediaGroups.isNotEmpty(),
                cloudBackups = cloudBackups,
                formats = formats
            )
            _searchResultsState.emit(
                resultsState.copy(
                    results = rebuiltResults.copy(isLoading = false),
                    dateResults = rebuiltDateResults.copy(isLoading = false)
                )
            )
        } else {
            val rebuiltResults = mapResults(
                media = updatedResults,
                error = resultsState.results.error,
                groupSimilarMedia = resultsState.results.mediaGroups.isNotEmpty(),
                cloudBackups = cloudBackups,
                formats = formats,
            ).copy(isLoading = false)
            _searchResultsState.emit(resultsState.copy(results = rebuiltResults))
        }
    }

    fun setMimeTypeQuery(mimeType: String, hideExplicitQuery: Boolean = false) {
        val label = when {
            !hideExplicitQuery -> mimeType
            mimeType.startsWith("image") -> "Images"
            else -> "Videos"
        }
        val prefix = mimeType.substringBefore("/*")
        showFiltered(label) { media -> media.filter { it.mimeType.startsWith(prefix) } }
    }

    /** Shows the favourites among the searchable media, with [label] as the visible query. */
    fun setFavoritesQuery(label: String) = showFiltered(label) { media -> media.filter { it.isFavorite } }

    /**
     * Search by metadata flag (night mode, panorama, photosphere, long exposure, motion photo).
     * @param modeKey one of "night_mode", "panorama", "photosphere", "long_exposure", "motion_photo"
     */
    fun setMediaModeQuery(modeKey: String) {
        val spec = mediaModeSpecs.find { it.key == modeKey } ?: return
        showFiltered(spec.labelRes) { media -> media.withMetadata(spec.predicate) }
    }

    /** Search by camera/lens: manufacturer and model as shown on the chip. */
    fun setLensModelQuery(lensModel: String) = showFiltered(lensModel) { media ->
        media.withMetadata {
            it.cameraName.equals(lensModel, ignoreCase = true)
        }
    }

    private fun List<UriMedia>.withMetadata(predicate: (MediaMetadata) -> Boolean): List<UriMedia> {
        val ids = metadata.value.metadata.filter(predicate).mapTo(HashSet()) { it.mediaId }
        return filter { it.id in ids }
    }

    /** Search by media group type (bursts, RAW+JPG pairs, edits). */
    fun setGroupTypeQuery(groupTypeKey: String) {
        val spec = groupTypeSpecs.find { it.key == groupTypeKey } ?: return
        showFiltered(spec.labelRes, groupSimilarMedia = true) { media ->
            media.groupBy { it.groupKey }
                .values
                .filter { it.size > 1 && it.classifyGroupType() == spec.type }
                .flatten()
        }
    }

    /** Updates the field; [apply] also runs the search. */
    fun setQuery(query: String, apply: Boolean = true) {
        if (apply && MIME_TYPE_QUERY.matches(query)) return setMimeTypeQuery(query)
        // Set right away: the text field shows this value, so a late update would eat keystrokes.
        _query.value = query
        if (query.isEmpty() || !apply) {
            searchJob?.cancel()
            _searchResultsState.value = SearchResultsState()
            return
        }
        launchSearch(Res.string.search_failed) {
            showResults(searchingState())
            // A query that names an album or a cloud folder shows just that album.
            val album = library().media.filter {
                matchesAlbumQuery(it.albumLabel, it.relativePath, it.isCloud, query)
            }
            if (album.isNotEmpty()) showMedia(album) else showHits(textSources, query, Res.string.search_failed)
        }
    }
}
