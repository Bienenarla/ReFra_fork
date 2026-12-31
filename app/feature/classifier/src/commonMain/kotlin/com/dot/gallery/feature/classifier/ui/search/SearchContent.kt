/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.classifier.ui.search

import androidx.compose.ui.layout.ContentScale
import com.dot.gallery.core.presentation.components.LocalMediaImageRenderer
import com.dot.gallery.core.presentation.components.SearchSheet
import com.dot.gallery.core.presentation.components.SearchSheetList
import com.dot.gallery.core.presentation.components.selectionAwareBottomPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dot.gallery.core.Constants.cellsList
import com.dot.gallery.core.LocalMediaDistributor
import com.dot.gallery.core.LocalMediaSelector
import com.dot.gallery.core.presentation.components.EmptyMedia
import com.dot.gallery.core.presentation.components.GridPinchZoomLayout
import com.dot.gallery.core.presentation.components.MediaGridView
import com.dot.gallery.core.presentation.components.MosaicMediaGrid
import com.dot.gallery.core.presentation.components.MosaicPinchZoomLayout
import com.dot.gallery.core.presentation.components.MosaicFloatingDate
import com.dot.gallery.core.presentation.components.SearchField
import com.dot.gallery.core.presentation.components.TimelineScroller
import com.dot.gallery.core.presentation.components.rememberSearchFocus
import com.dot.gallery.core.presentation.components.rememberTimelineScrubState
import com.dot.gallery.core.presentation.components.rememberGridPinchZoomState
import com.dot.gallery.core.presentation.components.rememberMosaicDisplayItems
import com.dot.gallery.core.presentation.components.rememberMosaicMonthSegments
import com.dot.gallery.core.presentation.components.rememberMosaicPinchZoomState
import com.dot.gallery.core.presentation.util.LocalHazeState
import com.dot.gallery.core.presentation.util.selectedMedia
import com.dot.gallery.core.presentation.util.sharedSearchBounds
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.core.ui.util.rememberedDerivedState
import com.dot.gallery.data.model.MediaMetadataState
import com.dot.gallery.domain.model.LocationMedia
import com.dot.gallery.domain.model.MediaItem
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.SearchHistory
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.domain.model.locationIdentityKey
import com.dot.gallery.domain.util.getUri
import com.dot.gallery.domain.settings.LAYOUT_MOSAIC
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.feature.classifier.ui.components.CategoryCover
import com.dot.gallery.ui.theme.Spacing
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import com.dot.gallery.feature.classifier.generated.resources.Res
import com.dot.gallery.feature.classifier.generated.resources.camera_models
import com.dot.gallery.feature.classifier.generated.resources.categories
import com.dot.gallery.feature.classifier.generated.resources.category_media_count
import com.dot.gallery.feature.classifier.generated.resources.find_similar
import com.dot.gallery.feature.classifier.generated.resources.media_types
import com.dot.gallery.feature.classifier.generated.resources.no_results_found
import com.dot.gallery.feature.classifier.generated.resources.search_by_image
import com.dot.gallery.feature.classifier.generated.resources.search_clear_history
import com.dot.gallery.feature.classifier.generated.resources.search_error_title
import com.dot.gallery.feature.classifier.generated.resources.search_no_results_body
import com.dot.gallery.feature.classifier.generated.resources.search_no_results_body_basic
import com.dot.gallery.feature.classifier.generated.resources.search_no_results_title
import com.dot.gallery.feature.classifier.generated.resources.search_placeholder
import com.dot.gallery.feature.classifier.generated.resources.search_placeholder_basic
import com.dot.gallery.feature.classifier.generated.resources.search_places
import com.dot.gallery.feature.classifier.generated.resources.search_recent
import com.dot.gallery.feature.classifier.generated.resources.search_results_count
import com.dot.gallery.feature.classifier.generated.resources.search_searching
import com.dot.gallery.feature.classifier.generated.resources.search_scope
import com.dot.gallery.feature.classifier.generated.resources.search_scope_remove
import com.dot.gallery.feature.classifier.generated.resources.search_see_all
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_album
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_category
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_place
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_recent
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_smart
import com.dot.gallery.feature.classifier.generated.resources.search_suggestion_text
import com.dot.gallery.feature.classifier.generated.resources.search_try
import com.dot.gallery.feature.classifier.generated.resources.search_try_again
import com.dot.gallery.feature.classifier.generated.resources.suggestions
import com.dot.gallery.feature.classifier.generated.resources.visual_search


/** Which body search shows under its bar. */
enum class SearchPhase {
    Home, Typing, Searching, Error, NoResults, Results;

    /** Whether a search was run for what is in the field, rather than suggesting one. */
    val hasSearched: Boolean get() = this != Home && this != Typing
}

/** Pure mapping from the result pipeline and query to the visible [SearchPhase]. */
fun searchPhase(results: SearchResultsState, query: String): SearchPhase = when {
    results.isSearching -> SearchPhase.Searching
    results.results.error.isNotEmpty() -> SearchPhase.Error
    results.hasSearched && results.results.media.isEmpty() && results.textMatches.isEmpty() -> SearchPhase.NoResults
    results.hasSearched -> SearchPhase.Results
    query.isNotBlank() -> SearchPhase.Typing
    else -> SearchPhase.Home
}

/**
 * Photo search on a [SearchSheet]: the search field, the browse home, typed suggestions and the result grids (grid or mosaic) with a
 * floating sort dock.
 *
 * App shell collects the [state] from the search ViewModel and supplies:
 * - [tipsContent] — optional "Help" results block, rendered after the suggestions, the
 *   empty state or the media results of the active scroll container; `null` hides it.
 * - [selectionSheetContent] — the platform selection overlay (e.g. the app's
 *   `SelectionSheet`), anchored bottom-end.
 * - [lastCellIndex]/[lastMosaicCellIndex] — persisted grid cell indices
 *   (platform store — Android keeps them in SharedPreferences).
 */
@OptIn(
    ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class
)
@Composable
fun SearchContent(
    state: SearchState,
    actions: SearchActions,
    isScrolling: MutableState<Boolean>,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    tipsContent: (@Composable () -> Unit)? = null,
    selectionSheetContent: @Composable BoxScope.(
        allMedia: MediaState<UriMedia>,
        selectedMediaList: SnapshotStateList<UriMedia>,
    ) -> Unit = { _, _ -> },
    lastCellIndex: MutableState<Int>,
    lastMosaicCellIndex: MutableState<Int>,
) = with(sharedTransitionScope) {
    val searchResults = state.searchResults
    val query = state.query
    val selectedImageMedia = state.selectedImageMedia
    val shouldClearOnBack = shouldClearSearchOnBack(query, selectedImageMedia != null)
    val searchHistory by rememberPreference(SettingsKeys.searchHistory)

    val autoOpenKeyboard by rememberPreference(SettingsKeys.autoOpenSearchKeyboard)
    var openKeyboard by remember { mutableStateOf(true) }
    val searchFieldFocus = rememberSearchFocus(enabled = autoOpenKeyboard && openKeyboard, sharedTransitionScope)

    // Image-to-image search UI state
    var showPickerSheet by rememberSaveable { mutableStateOf(false) }
    var showPreviewDialog by rememberSaveable { mutableStateOf(false) }
    var promoDismissed by rememberSaveable { mutableStateOf(false) }

    val recentHistory by rememberedDerivedState {
        searchHistory
            .filter { entry -> entry.mediaId == null || entry.mediaId in state.searchableMediaIds }
            .distinctBy { entry -> entry.mediaId?.toString() ?: entry.query.lowercase() }
            .take(10)
    }
    val historyMatches = remember(query, searchHistory) { matchingHistory(query, searchHistory) }
    val suggestionProviders = rememberSearchSuggestionProviders()
    val phase = searchPhase(searchResults, query)

    // The results get the whole sheet, so the keyboard leaves once there are any.
    val focusManager = LocalFocusManager.current
    LaunchedEffect(phase.hasSearched) {
        if (phase.hasSearched) {
            openKeyboard = false
            focusManager.clearFocus()
        }
    }
    val isSelectionActive by LocalMediaSelector.current.isSelectionActive.collectAsStateWithLifecycle()
    val onBack = if (shouldClearOnBack) actions.onClearQuery else actions.onBack

    SearchSheet(
        onBack = onBack,
        onDismiss = actions.onBack,
        showField = !isSelectionActive,
        overlay = {
            val selectedMedia = LocalMediaSelector.current.selectedMedia.collectAsStateWithLifecycle()
            val selectedMediaList by selectedMedia(
                media = searchResults.results.media,
                selectedSet = selectedMedia
            )
            selectionSheetContent(searchResults.results, selectedMediaList)
        },
        field = {
            SearchSheetField(
                query = query,
                selectedImageMedia = selectedImageMedia,
                canSearchByImage = state.isModelAvailable && selectedImageMedia == null &&
                    !searchResults.isSearching,
                isModelAvailable = state.isModelAvailable,
                scope = state.scope,
                focusRequester = searchFieldFocus,
                fieldModifier = Modifier.sharedSearchBounds(sharedTransitionScope, animatedContentScope),
                onBack = onBack,
                actions = actions,
                onPreviewImage = { showPreviewDialog = true },
                onPickImage = { showPickerSheet = true },
            )
        },
    ) { contentPadding ->
        AnimatedContent(
            targetState = phase,
            // Every phase ends at the field, whatever its height.
            transitionSpec = { fadeIn() togetherWith fadeOut() using null },
            contentAlignment = Alignment.BottomCenter,
            label = "searchPhase",
        ) { currentPhase ->
            when (currentPhase) {
                SearchPhase.Home -> SearchHome(
                    state = state,
                    actions = actions,
                    recentHistory = recentHistory,
                    suggestionProviders = suggestionProviders,
                    showPromo = !state.isModelAvailable && !promoDismissed,
                    onDismissPromo = { promoDismissed = true },
                    contentPadding = contentPadding,
                )

                SearchPhase.Typing -> SearchTyping(
                    state = state,
                    actions = actions,
                    historyMatches = historyMatches,
                    tipsContent = tipsContent,
                    contentPadding = contentPadding,
                )

                SearchPhase.Searching -> SearchStateColumn(state.searchIndexerState, contentPadding) {
                    item(key = "search_loading") {
                        SearchLoadingState(
                            // While the device itself is still being searched, that is the news.
                            status = waitingLabel(searchResults.pending)
                                ?.takeIf { SearchSourceKind.Library !in searchResults.pending }
                                ?.let { stringResource(it) }
                                ?: stringResource(Res.string.search_searching, state.searchableMediaIds.size)
                        )
                    }
                    item(key = "search_skeleton") { SearchSkeletonGrid() }
                }

                SearchPhase.Error -> SearchStateColumn(state.searchIndexerState, contentPadding) {
                    item(key = "search_error") {
                        SearchMessageState(
                            icon = Icons.Outlined.ErrorOutline,
                            title = stringResource(Res.string.search_error_title),
                            body = searchResults.results.error,
                            iconContainer = MaterialTheme.colorScheme.errorContainer,
                            iconTint = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Button(onClick = actions.onRetrySearch) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(Spacing.Small))
                                Text(stringResource(Res.string.search_try_again))
                            }
                        }
                    }
                }

                SearchPhase.NoResults -> SearchStateColumn(state.searchIndexerState, contentPadding) {
                    item(key = "empty_results") {
                        SearchNoResults(
                            state = state,
                            actions = actions,
                            onPickImage = { showPickerSheet = true },
                        )
                    }
                    if (tipsContent != null) {
                        item(key = "empty_help_tips") { tipsContent() }
                    }
                }

                SearchPhase.Results -> if (state.searchResults.results.media.isEmpty()) {
                    // Only text-in-photos matches: the media grid would show its empty state
                    // and drop everything around it, so list the matches and tips instead.
                    SearchStateColumn(state.searchIndexerState, contentPadding) {
                        item(key = "text_matches") {
                            TextInPhotosSection(
                                matches = state.searchResults.textMatches,
                                otherCount = 0,
                                onOpen = { actions.onOpenTextMatch(it.media.id) },
                            )
                        }
                        item(key = "search_status") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(Spacing.Medium),
                                contentAlignment = Alignment.Center,
                            ) {
                                SearchStatusPill(
                                    pending = searchResults.pending,
                                    failed = searchResults.failed,
                                    onRetry = actions.onRetrySearch,
                                )
                            }
                        }
                        if (tipsContent != null) {
                            item(key = "help_tips") { tipsContent() }
                        }
                    }
                } else {
                    SearchResults(
                        state = state,
                        actions = actions,
                        contentPadding = contentPadding,
                        isScrolling = isScrolling,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = animatedContentScope,
                        tipsContent = tipsContent,
                        lastCellIndex = lastCellIndex,
                        lastMosaicCellIndex = lastMosaicCellIndex,
                    )
                }
            }
        }
        // Image search picker bottom sheet
        if (showPickerSheet) {
            ImageSearchPickerSheet(
                onMediaSelected = { media ->
                    showPickerSheet = false
                    actions.onImageSelected(media)
                },
                onDismiss = { showPickerSheet = false }
            )
        }

        // Image search preview dialog
        if (showPreviewDialog && selectedImageMedia != null) {
            ImageSearchPreviewDialog(
                media = selectedImageMedia,
                onDismiss = { showPreviewDialog = false },
                onRemove = {
                    showPreviewDialog = false
                    actions.onClearSelectedMedia()
                },
                onPickAnother = {
                    showPreviewDialog = false
                    showPickerSheet = true
                }
            )
        }
    }
}

/** The search field, with the picked photo or image search in its slots, and the scope above. */
@Composable
private fun SearchSheetField(
    query: String,
    selectedImageMedia: UriMedia?,
    canSearchByImage: Boolean,
    isModelAvailable: Boolean,
    scope: String?,
    focusRequester: FocusRequester,
    fieldModifier: Modifier,
    onBack: () -> Unit,
    actions: SearchActions,
    onPreviewImage: () -> Unit,
    onPickImage: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (scope != null) SearchScopeChip(scope = scope, onRemove = actions.onSearchEverywhere)
        SearchField(
            query = query,
            onQueryChange = { actions.onQueryChange(it, false) },
            onClear = actions.onClearQuery,
            onBack = onBack,
            placeholder = when {
                selectedImageMedia != null -> stringResource(Res.string.find_similar)
                isModelAvailable -> stringResource(Res.string.search_placeholder)
                else -> stringResource(Res.string.search_placeholder_basic)
            },
            focusRequester = focusRequester,
            fieldModifier = fieldModifier,
            onSearch = { if (query.isNotBlank()) actions.onSubmitSearch(query) },
            leadingIcon = selectedImageMedia?.let { media ->
                {
                    ImageSearchChip(
                        media = media,
                        onClick = onPreviewImage,
                        onRemove = actions.onClearSelectedMedia,
                    )
                }
            },
            emptyAction = if (!canSearchByImage) null else {
                {
                    IconButton(onClick = onPickImage) {
                        Icon(
                            imageVector = Icons.Outlined.ImageSearch,
                            contentDescription = stringResource(Res.string.search_by_image),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
    }
}

/** Says that only [scope] is searched; tapping it searches everything instead. */
@Composable
private fun SearchScopeChip(scope: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(stringResource(Res.string.search_scope, scope), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(Res.string.search_scope_remove),
                modifier = Modifier.size(18.dp),
            )
        },
        modifier = Modifier.padding(horizontal = Spacing.ScreenHorizontal),
    )
}

/** Column for transient states: index progress on top, then [content]. */
@Composable
private fun SearchStateColumn(
    indexerState: SearchIndexerState,
    contentPadding: PaddingValues,
    content: LazyListScope.() -> Unit,
) {
    SearchSheetList(contentPadding) {
        if (indexerState.isIndexing) {
            item(key = "search_index_status") { SearchIndexStatusCard(indexerState) }
        }
        content()
    }
}

private fun openLocation(actions: SearchActions, location: LocationMedia) {
    val city = location.city
    val country = location.country
    val latitude = location.latitude
    val longitude = location.longitude
    if (!city.isNullOrBlank() || !country.isNullOrBlank() || latitude != null && longitude != null) {
        actions.onOpenLocation(city.orEmpty(), country.orEmpty(), latitude, longitude)
    } else {
        actions.onOpenMedia(location.media.id)
    }
}

private fun openHistory(actions: SearchActions, entry: SearchHistory) {
    val mediaId = entry.mediaId
    if (mediaId != null) actions.onRestoreImageSearch(mediaId) else actions.onQueryChange(entry.query, true)
}

private fun removeHistory(actions: SearchActions, entry: SearchHistory) {
    val mediaId = entry.mediaId
    if (mediaId != null) actions.onRemoveImageHistory(mediaId) else actions.onRemoveHistory(entry.query)
}

/** Browse home: recent searches, suggestions, then categories, places and metadata groups. */
@Composable
private fun SearchHome(
    state: SearchState,
    actions: SearchActions,
    recentHistory: List<SearchHistory>,
    suggestionProviders: List<SearchSuggestionProvider>,
    showPromo: Boolean,
    onDismissPromo: () -> Unit,
    contentPadding: PaddingValues,
) {
    val visualSearchLabel = stringResource(Res.string.visual_search)
    val seeAll = stringResource(Res.string.search_see_all)
    val categoriesTitle = stringResource(Res.string.categories)
    val placesTitle = stringResource(Res.string.search_places)
    val mediaTypesTitle = stringResource(Res.string.media_types)
    val camerasTitle = stringResource(Res.string.camera_models)
    val recentTitle = stringResource(Res.string.search_recent)
    val clearLabel = stringResource(Res.string.search_clear_history)
    val suggestionsTitle = stringResource(Res.string.suggestions)
    val categoryCount: @Composable (Int) -> String = { stringResource(Res.string.category_media_count, it) }
    val showVisualHistory = state.isModelAvailable
    val visibleHistory = if (showVisualHistory) recentHistory else recentHistory.filter { it.mediaId == null }
    val suggestions = suggestionProviders.flatMap { it.suggestions }

    SearchSheetList(contentPadding) {
        if (state.searchIndexerState.isIndexing) {
            item(key = "search_index_status") { SearchIndexStatusCard(state.searchIndexerState) }
        }
        if (showPromo) {
            item(key = "smart_search_promo") {
                SmartSearchPromoCard(onTurnOn = actions.onSetUpSmartSearch, onDismiss = onDismissPromo)
            }
        }
        if (visibleHistory.isNotEmpty()) {
            item(key = "recent_header") {
                SearchSectionHeader(title = recentTitle, action = clearLabel, onAction = actions.onClearHistory)
            }
            item(key = "recent_chips") {
                SearchHorizontalRow {
                    items(
                        items = visibleHistory,
                        key = { entry -> entry.mediaId?.let { "image_$it" } ?: "text_${entry.query.lowercase()}" }
                    ) { entry ->
                        val isImage = entry.mediaId != null
                        SearchHistoryChip(
                            label = if (isImage) entry.mediaLabel ?: visualSearchLabel else entry.query,
                            icon = if (isImage) Icons.Outlined.ImageSearch else Icons.Outlined.History,
                            thumbnailUri = if (isImage) entry.mediaUri else null,
                            onClick = { openHistory(actions, entry) },
                            onRemove = { removeHistory(actions, entry) },
                        )
                    }
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            item(key = "suggestions_header") { SearchSectionHeader(title = suggestionsTitle) }
            item(key = "suggestions_chips") {
                SearchHorizontalRow {
                    items(suggestions) { suggestion ->
                        SearchSuggestionChip(
                            label = suggestion.title,
                            icon = suggestion.icon,
                            onClick = { suggestion.action(actions) },
                        )
                    }
                }
            }
        }
        if (state.isModelAvailable && state.topCategories.isNotEmpty()) {
            item(key = "categories_header") {
                SearchSectionHeader(
                    title = categoriesTitle,
                    count = state.topCategories.size.toString(),
                    action = seeAll,
                    onAction = actions.onSeeAllCategories,
                )
            }
            item(key = "categories_row") {
                SearchHorizontalRow {
                    items(items = state.topCategories, key = { "category_${it.id}" }) { category ->
                        SearchPhotoCard(
                            title = category.name,
                            subtitle = categoryCount(category.mediaCount),
                            onClick = { actions.onOpenCategory(category.id) },
                        ) {
                            CategoryCover(
                                media = category.thumbnailMedia,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
        if (state.topLocations.isNotEmpty()) {
            item(key = "places_header") {
                SearchSectionHeader(
                    title = placesTitle,
                    count = state.topLocations.size.toString(),
                    action = seeAll,
                    onAction = actions.onSeeAllPlaces,
                )
            }
            item(key = "places_row") {
                SearchHorizontalRow {
                    items(items = state.topLocations, key = { it.locationIdentityKey() }) { location ->
                        val city = location.city?.takeIf { it.isNotBlank() }
                        SearchPhotoCard(
                            title = city ?: location.location,
                            subtitle = location.country?.takeIf { city != null && it.isNotBlank() },
                            onClick = { openLocation(actions, location) },
                        ) {
                            LocalMediaImageRenderer.current.RenderImage(
                                modifier = Modifier.fillMaxSize(),
                                model = location.media.getUri(),
                                contentScale = ContentScale.Crop,
                                contentDescription = null,
                                signature = location.media,
                            )
                        }
                    }
                }
            }
        }
        // File types, special modes and groupings are all kinds of media, so they share a row.
        if (state.topMimeTypes.isNotEmpty() || state.topMediaModes.isNotEmpty() || state.topGroupTypes.isNotEmpty()) {
            item(key = "media_types_header") { SearchSectionHeader(title = mediaTypesTitle) }
            item(key = "media_types_chips") {
                SearchHorizontalRow {
                    typeChips(state.topMimeTypes) { actions.onMimeTypeFilter(it.key, false) }
                    typeChips(state.topMediaModes) { actions.onMediaModeFilter(it.key) }
                    typeChips(state.topGroupTypes) { actions.onGroupTypeFilter(it.key) }
                }
            }
        }
        if (state.topLensModels.isNotEmpty()) {
            item(key = "cameras_header") {
                SearchSectionHeader(title = camerasTitle, count = state.topLensModels.size.toString())
            }
            item(key = "cameras_chips") {
                SearchHorizontalRow {
                    items(items = state.topLensModels, key = { "lens_${it.key}" }) { lens ->
                        SearchFilterChip(label = lens.label, onClick = { actions.onLensModelFilter(lens.key) })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.typeChips(items: List<SearchMediaItem>, onClick: (SearchMediaItem) -> Unit) {
    items(items = items, key = { it.key }) { item ->
        SearchFilterChip(
            label = item.label,
            icon = searchTypeIcon(item.key),
            count = item.count,
            onClick = { onClick(item) },
        )
    }
}

/** Live suggestions while typing: the query itself, matching history and library entities. */
@Composable
private fun SearchTyping(
    state: SearchState,
    actions: SearchActions,
    historyMatches: List<SearchHistory>,
    tipsContent: (@Composable () -> Unit)?,
    contentPadding: PaddingValues,
) {
    val query = state.query.trim()
    val recentLabel = stringResource(Res.string.search_suggestion_recent)
    val placeLabel = stringResource(Res.string.search_suggestion_place)
    val rowCount = 1 + historyMatches.size + state.typedSuggestions.size
    SearchSheetList(contentPadding) {
        if (state.searchIndexerState.isIndexing) {
            item(key = "search_index_status") { SearchIndexStatusCard(state.searchIndexerState) }
        }
        item(key = "typed_query") {
            SearchSuggestionRow(
                title = query,
                subtitle = stringResource(
                    if (state.isModelAvailable) Res.string.search_suggestion_smart else Res.string.search_suggestion_text
                ),
                onClick = { actions.onSubmitSearch(query) },
                shape = searchRowShape(0, rowCount),
                leading = { SearchRowIcon(Icons.Outlined.Search) },
            )
        }
        itemsIndexed(historyMatches, key = { _, entry -> "typed_history_${entry.query.lowercase()}" }) { index, entry ->
            SearchSuggestionRow(
                title = entry.query,
                subtitle = recentLabel,
                onClick = { actions.onQueryChange(entry.query, true) },
                onFill = { actions.onQueryChange(entry.query, false) },
                shape = searchRowShape(1 + index, rowCount),
                leading = { SearchRowIcon(Icons.Outlined.History) },
            )
        }
        itemsIndexed(state.typedSuggestions, key = { _, suggestion -> suggestion.key }) { index, suggestion ->
            val shape = searchRowShape(1 + historyMatches.size + index, rowCount)
            when (suggestion) {
                is TypedSearchSuggestion.Category -> SearchSuggestionRow(
                    title = suggestion.title,
                    subtitle = stringResource(Res.string.search_suggestion_category, suggestion.item.mediaCount),
                    onClick = { actions.onOpenCategory(suggestion.item.id) },
                    shape = shape,
                    leading = {
                        val thumbnail = suggestion.item.thumbnailMedia
                        if (thumbnail != null) {
                            SearchRowImage(model = thumbnail.getUri(), signature = thumbnail)
                        } else {
                            SearchRowIcon(Icons.Outlined.ImageSearch)
                        }
                    },
                )

                is TypedSearchSuggestion.Place -> SearchSuggestionRow(
                    title = suggestion.title,
                    subtitle = placeLabel,
                    onClick = { openLocation(actions, suggestion.location) },
                    shape = shape,
                    leading = { SearchRowIcon(Icons.Outlined.LocationOn) },
                )

                is TypedSearchSuggestion.Album -> SearchSuggestionRow(
                    title = suggestion.title,
                    subtitle = stringResource(
                        Res.string.search_suggestion_album,
                        suggestion.album.count.toInt()
                    ),
                    onClick = { actions.onOpenAlbum(suggestion.album.id, suggestion.album.label) },
                    shape = shape,
                    leading = {
                        if (suggestion.album.uri.toString().isNotEmpty()) {
                            SearchRowImage(model = suggestion.album.uri.toString(), signature = suggestion.album.uri)
                        } else {
                            SearchRowIcon(Icons.Outlined.PhotoAlbum)
                        }
                    },
                )
            }
        }
        if (tipsContent != null) {
            item(key = "help_tips") { tipsContent() }
        }
    }
}

/** No matches: explanation, image search when available, and category names to try. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchNoResults(
    state: SearchState,
    actions: SearchActions,
    onPickImage: () -> Unit,
) {
    val query = state.query
    val canSearchByImage = state.isModelAvailable && state.selectedImageMedia == null
    val tryTerms = state.topCategories
        .map { it.name }
        .filterNot { it.equals(query, ignoreCase = true) }
        .take(3)
    SearchMessageState(
        icon = Icons.Outlined.SearchOff,
        title = if (query.isNotBlank()) stringResource(Res.string.search_no_results_title, query)
        else stringResource(Res.string.no_results_found),
        body = stringResource(
            if (canSearchByImage) Res.string.search_no_results_body else Res.string.search_no_results_body_basic
        ),
    ) {
        if (canSearchByImage) {
            FilledTonalButton(onClick = onPickImage) {
                Icon(Icons.Outlined.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(Spacing.Small))
                Text(stringResource(Res.string.search_by_image))
            }
        }
        if (tryTerms.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.search_try),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                tryTerms.forEach { term ->
                    SearchFilterChip(
                        label = term,
                        onClick = { actions.onSubmitSearch(term) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }
        }
    }
}

/** Result grid (or mosaic) with the frosted sort-and-count dock floating over it. */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SearchResults(
    state: SearchState,
    actions: SearchActions,
    contentPadding: PaddingValues,
    isScrolling: MutableState<Boolean>,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    tipsContent: (@Composable () -> Unit)?,
    lastCellIndex: MutableState<Int>,
    lastMosaicCellIndex: MutableState<Int>,
) {
    val distributor = LocalMediaDistributor.current
    val searchResults = state.searchResults
    val searchIndexerState = state.searchIndexerState
    val metadataState =
        distributor.metadataFlow.collectAsStateWithLifecycle(MediaMetadataState())
    var canScroll by rememberSaveable { mutableStateOf(true) }
    var lastCellIndexState by lastCellIndex
    val timelineLayoutType by rememberPreference(SettingsKeys.timelineLayoutType)

    var sortByRelevance by rememberSaveable { mutableStateOf(true) }
    val isRelevanceSearch = searchResults.isRelevanceSearch
    val useRelevanceOrder = isRelevanceSearch && sortByRelevance

    val dpCacheWindow = LazyLayoutCacheWindow(ahead = 200.dp, behind = 100.dp)
    val pinchState = rememberGridPinchZoomState(
        cellsList = cellsList,
        initialCellsIndex = lastCellIndexState,
        gridState = rememberLazyGridState(
            cacheWindow = dpCacheWindow
        )
    )

    LaunchedEffect(pinchState.isZooming) {
        withContext(Dispatchers.Default) {
            canScroll = !pinchState.isZooming
            lastCellIndexState = cellsList.indexOf(pinchState.currentCells)
        }
    }

    val dateGroupedState = rememberedDerivedState(
        searchResults.results,
        searchResults.dateResults
    ) {
        searchResults.dateResults ?: searchResults.results
    }
    val relevanceOrderedState = rememberedDerivedState(searchResults.results) {
        val results = searchResults.results
        val flatMapped = results.media.map { media ->
            MediaItem.MediaViewItem<UriMedia>(
                key = "media_${media.id}",
                media = media
            )
        }
        results.copy(
            mappedMedia = flatMapped,
            mappedMediaWithMonthly = flatMapped,
            headers = emptyList()
        )
    }
    val mediaState = if (useRelevanceOrder) relevanceOrderedState else dateGroupedState

    val isMosaicLayout = timelineLayoutType == LAYOUT_MOSAIC && !useRelevanceOrder

    // Index progress and text-in-photos matches ride above the grid as a single full-width
    // leading item so they scroll seamlessly with the media results. Help tips come last,
    // after the media, since a photo search is rarely a question about the app.
    val textMatches = searchResults.textMatches
    val aboveGridContent: (@Composable () -> Unit)? =
        if (searchIndexerState.isIndexing || textMatches.isNotEmpty()) {
            {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (searchIndexerState.isIndexing) {
                        SearchIndexStatusCard(searchIndexerState)
                    }
                    if (textMatches.isNotEmpty()) {
                        TextInPhotosSection(
                            matches = textMatches,
                            otherCount = searchResults.results.media.size,
                            onOpen = { actions.onOpenTextMatch(it.media.id) },
                        )
                    }
                }
            }
        } else null

    Box(modifier = Modifier.fillMaxSize()) {
        if (isMosaicLayout) {
            var lastMosaicCellIndexState by lastMosaicCellIndex
            val mosaicPinchState = rememberMosaicPinchZoomState(
                initialColumnsIndex = lastMosaicCellIndexState,
                gridState = rememberLazyGridState(
                    cacheWindow = dpCacheWindow
                )
            )
            val mosaicGridState = mosaicPinchState.gridState

            LaunchedEffect(mosaicPinchState.isZooming) {
                lastMosaicCellIndexState = mosaicPinchState.currentColumnsIndex
            }

            val mappedData by rememberedDerivedState(mediaState.value) {
                mediaState.value.mappedMedia
            }
            val headers by rememberedDerivedState(mediaState.value) {
                mediaState.value.headers
            }
            val mosaicBottom = selectionAwareBottomPadding(contentPadding.calculateBottomPadding() + 128.dp)
            val mosaicPaddingValues = remember(contentPadding, mosaicBottom) {
                PaddingValues(top = contentPadding.calculateTopPadding(), bottom = mosaicBottom)
            }
            val scrub = rememberTimelineScrubState()
            MosaicPinchZoomLayout(
                state = mosaicPinchState,
                indicatorTopPadding = contentPadding.calculateTopPadding() + 16.dp,
            ) { currentColumns ->
                TimelineScroller(
                    modifier = Modifier
                        .padding(mosaicPaddingValues)
                        .padding(top = 32.dp)
                        .padding(vertical = 32.dp),
                    segments = rememberMosaicMonthSegments(
                        mappedData = mappedData,
                        columns = currentColumns,
                        allowHeaders = true,
                        leadingItemCount = if (aboveGridContent != null) 1 else 0,
                    ),
                    headers = headers,
                    state = mosaicGridState,
                    scrubState = scrub,
                ) {
                    MosaicMediaGrid(
                        modifier = Modifier.hazeSource(LocalHazeState.current),
                        gridState = mosaicGridState,
                        columns = currentColumns,
                        mediaState = mediaState,
                        metadataState = metadataState,
                        mappedData = mappedData,
                        paddingValues = mosaicPaddingValues,
                        allowSelection = true,
                        canScroll = !mosaicPinchState.isZooming,
                        allowHeaders = true,
                        aboveGridContent = aboveGridContent,
                        belowGridContent = tipsContent,
                        isScrolling = isScrolling,
                        emptyContent = { EmptyMedia() },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = animatedContentScope,
                        onRetry = actions.onRetrySearch,
                        onMediaClick = {
                            actions.onOpenSearchResult(it.id)
                        },
                    )
                }
                if (!useRelevanceOrder) {
                    MosaicFloatingDate(
                        gridState = mosaicGridState,
                        displayItems = rememberMosaicDisplayItems(
                            mappedData = mappedData,
                            columns = currentColumns,
                            allowHeaders = true,
                        ),
                        topPadding = contentPadding.calculateTopPadding(),
                        scrubState = scrub,
                    )
                }
            }
        } else {
            GridPinchZoomLayout(
                state = pinchState,
                modifier = Modifier.hazeSource(LocalHazeState.current),
                indicatorTopPadding = contentPadding.calculateTopPadding() + 16.dp,
            ) {
                MediaGridView(
                    mediaState = mediaState,
                    metadataState = metadataState,
                    allowSelection = true,
                    showSearchBar = false,
                    enableStickyHeaders = !useRelevanceOrder,
                    stickyHeaderTopOffset = contentPadding.calculateTopPadding(),
                    hasToolbarOffset = false,
                    paddingValues = selectionAwareBottomPadding(contentPadding.calculateBottomPadding() + 128.dp)
                        .let { bottom ->
                            remember(contentPadding, bottom) {
                                PaddingValues(top = contentPadding.calculateTopPadding(), bottom = bottom)
                            }
                        },
                    canScroll = canScroll,
                    allowHeaders = !useRelevanceOrder,

                    aboveGridContent = aboveGridContent,
                    belowGridContent = tipsContent,
                    isScrolling = isScrolling,
                    emptyContent = { EmptyMedia() },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedContentScope = animatedContentScope,
                    onRetry = actions.onRetrySearch,
                ) {
                    actions.onOpenSearchResult(it.id)
                }
            }
        }

        val selector = LocalMediaSelector.current
        val isSelectionActive by selector.isSelectionActive.collectAsStateWithLifecycle()
        val resultCount = searchResults.results.media.size
        AnimatedVisibility(
            visible = !isSelectionActive,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding()),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                SearchStatusPill(
                    pending = searchResults.pending,
                    failed = searchResults.failed,
                    onRetry = actions.onRetrySearch,
                )
                SearchResultsDock(
                    countLabel = pluralStringResource(Res.plurals.search_results_count, resultCount, resultCount),
                    showSort = isRelevanceSearch,
                    sortByRelevance = sortByRelevance,
                    onSortChange = { sortByRelevance = it },
                )
            }
        }
    }
}
