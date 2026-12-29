/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.search

import com.dot.gallery.core.logging.printWarn
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.domain.util.cloudGroupKey
import com.dot.gallery.domain.util.isCloud
import com.dot.gallery.feature.classifier.ui.search.SearchSourceKind
import com.dot.gallery.feature.classifier.ui.search.TextPhotoMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One place a query of type [Q] is answered from. To make something new searchable, implement
 * this and add it to the source list in the search ViewModel.
 */
interface SearchSource<in Q> {
    val kind: SearchSourceKind

    /** False when the source cannot run right now, e.g. its model is not installed. */
    val isAvailable: Boolean get() = true

    /** Hits for [query], or null when the source had no way to answer it at all. */
    suspend fun search(query: Q, library: SearchLibrary): SearchHits?
}

/** What one source found, or everything found so far once merged. */
data class SearchHits(
    /** Relevance score to media; a higher score ranks first. */
    val ranked: List<Pair<Float, UriMedia>> = emptyList(),
    /** Text in photos: shown in their own section, never inside the results grid. */
    val text: List<TextPhotoMatch> = emptyList(),
)

/** The photos of one page, searched on their own. [label] is the page's name as the user knows it. */
class SearchScope(val label: String, val media: Flow<MediaState<UriMedia>>)

/** The searchable media with the lookups the sources share, each built once on first use. */
class SearchLibrary(val media: List<UriMedia>) {
    val byId: Map<Long, UriMedia> by lazy { media.associateBy { it.id } }

    private val localByGroupKey: Map<String, UriMedia> by lazy {
        buildMap {
            for (item in media) if (!item.isCloud) {
                val key = item.cloudGroupKey
                if (key !in this) put(key, item)
            }
        }
    }

    fun withIds(ids: Set<Long>): List<UriMedia> =
        if (ids.isEmpty()) emptyList() else media.filter { it.id in ids }

    /**
     * Remote hits that are the provider's copy of a local file resolve to the local item: timeline
     * grouping folds those copies into `cloudBackups`, so a hit kept under its own cloud id is
     * absent from [media] and would be dropped from the results.
     */
    fun resolveRemote(hits: List<UriMedia>): List<UriMedia> =
        hits.map { localByGroupKey[it.cloudGroupKey] ?: it }
}

data class SearchProgress(
    val hits: SearchHits = SearchHits(),
    /** Kinds with at least one source still running. */
    val pending: Set<SearchSourceKind> = emptySet(),
    /** Kinds with at least one source that threw. */
    val failed: Set<SearchSourceKind> = emptySet(),
    /** Whether any source was able to answer, even with no hits. */
    val answered: Boolean = false,
)

/**
 * Runs every source at once and reports the merged hits each time one finishes, so a fast source
 * never waits for a slow one. The first value has no hits and the last one has nothing pending.
 * A source that throws is reported in [SearchProgress.failed] and does not stop the others.
 */
fun <Q> runSearch(
    sources: List<SearchSource<Q>>,
    query: Q,
    library: SearchLibrary,
): Flow<SearchProgress> = channelFlow {
    // Kept in source order, so equal scores rank the same whichever source finishes first.
    val hits = arrayOfNulls<SearchHits>(sources.size)
    val pending = sources.indices.toMutableSet()
    val failed = mutableSetOf<SearchSourceKind>()
    val lock = Mutex()

    fun progress() = SearchProgress(
        hits = mergeSearchHits(hits.filterNotNull()),
        pending = pending.mapTo(mutableSetOf()) { sources[it].kind },
        failed = failed.toSet(),
        answered = hits.any { it != null },
    )

    send(progress())
    sources.forEachIndexed { index, source ->
        launch {
            val result = runCatching { source.search(query, library) }
            val error = result.exceptionOrNull()
            // Only a cancelled search stops here. A timeout inside the source is a cancellation
            // too, but counts as a failure; otherwise the source would stay pending forever.
            if (error is CancellationException) currentCoroutineContext().ensureActive()
            if (error != null) {
                printWarn("search", "Source failed", mapOf("kind" to source.kind.name, "error" to error.toString()))
            }
            lock.withLock {
                hits[index] = result.getOrNull()
                pending -= index
                if (error != null) failed += source.kind
                send(progress())
            }
        }
    }
}.conflate()

/** Best score per media, highest first. A photo in the text section is left out of the ranking. */
fun mergeSearchHits(hits: List<SearchHits>): SearchHits {
    val text = hits.flatMap { it.text }.distinctBy { it.media.id }
    val textIds = text.mapTo(HashSet()) { it.media.id }
    val best = LinkedHashMap<Long, Pair<Float, UriMedia>>()
    for (source in hits) for (hit in source.ranked) {
        val id = hit.second.id
        if (id in textIds) continue
        val previous = best[id]
        if (previous == null || hit.first > previous.first) best[id] = hit
    }
    return SearchHits(ranked = best.values.sortedByDescending { it.first }, text = text)
}
