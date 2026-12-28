/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.classifier.ui.search

import androidx.compose.runtime.Stable
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.UriMedia


/** Who answers a search. Only [SmartSearch] and [Server] are slow enough to be waited for. */
enum class SearchSourceKind {
    /** Names, metadata, tags and recognized text already on the device. */
    Library,

    /** The on-device AI model. */
    SmartSearch,

    /** A connected cloud account or Handover server. */
    Server,
}

/**
 * Snapshot of the search screen's result pipeline. Produced app-side by the
 * search ViewModel and consumed by [SearchContent].
 */
@Stable
data class SearchResultsState(
    val hasSearched: Boolean = false,
    val isSearching: Boolean = false,
    val isRelevanceSearch: Boolean = false,
    val results: MediaState<UriMedia> = MediaState(isLoading = false),
    val dateResults: MediaState<UriMedia>? = null,
    /** Text in photos: matches shown in their own section above [results], never inside it. */
    val textMatches: List<TextPhotoMatch> = emptyList(),
    /** Sources still running. With [isSearching] false, [results] already holds what was found so far. */
    val pending: Set<SearchSourceKind> = emptySet(),
    /** Sources that broke; the others' results are still shown. */
    val failed: Set<SearchSourceKind> = emptySet(),
) {
    /** What the viewer pages through when a result is opened: text matches first, then [results]. */
    val viewerResults: MediaState<UriMedia>
        get() = if (textMatches.isEmpty()) results else {
            val textIds = textMatches.mapTo(HashSet()) { it.media.id }
            val textMedia = textMatches.map { it.media }
            // The viewer pages through pagerMedia whenever it is set, so the matches go there too;
            // otherwise the opened id is missing from the pager and the viewer cannot find it.
            results.copy(
                media = textMedia + results.media.filterNot { it.id in textIds },
                pagerMedia = if (results.pagerMedia.isEmpty()) emptyList()
                else textMedia + results.pagerMedia.filterNot { it.id in textIds },
            )
        }
}
