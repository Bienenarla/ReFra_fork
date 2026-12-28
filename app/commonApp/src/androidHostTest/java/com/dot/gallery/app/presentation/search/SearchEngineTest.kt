/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.search

import android.net.TestUri
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.feature.classifier.ui.search.SearchSourceKind
import com.dot.gallery.feature.classifier.ui.search.TextPhotoMatch
import com.dot.gallery.feature.search.SearchHits
import com.dot.gallery.feature.search.SearchLibrary
import com.dot.gallery.feature.search.SearchSource
import com.dot.gallery.feature.search.mergeSearchHits
import com.dot.gallery.feature.search.runSearch
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchEngineTest {

    private val library = SearchLibrary(listOf(media(1), media(2), media(3)))

    @Test
    fun fastSourceShowsWhileASlowOneIsStillPending() = runTest {
        val sources = listOf(
            source(SearchSourceKind.Library) { ranked(1f to 1L) },
            source(SearchSourceKind.Server) { awaitCancellation() },
        )

        val progress = runSearch(sources, "q", library).first { it.hits.ranked.isNotEmpty() }

        assertEquals(setOf(SearchSourceKind.Server), progress.pending)
        assertEquals(0L, currentTime)
    }

    @Test
    fun sourcesRunSideBySide() = runTest {
        val sources = List(3) { source(SearchSourceKind.Server) { delay(1_000); SearchHits() } }

        runSearch(sources, "q", library).toList()

        assertEquals(1_000L, currentTime)
    }

    @Test
    fun brokenSourceIsReportedAndKeepsTheOthers() = runTest {
        val last = runSearch(
            listOf(
                source(SearchSourceKind.SmartSearch) { error("model broke") },
                source(SearchSourceKind.Library) { ranked(1f to 2L) },
            ), "q", library
        ).toList().last()

        assertEquals(setOf(SearchSourceKind.SmartSearch), last.failed)
        assertEquals(listOf(2L), last.hits.ranked.map { it.second.id })
        assertTrue(last.pending.isEmpty())
    }

    @Test
    fun timeoutInsideASourceFailsItInsteadOfHangingTheSearch() = runTest {
        val last = runSearch(
            listOf(source(SearchSourceKind.Server) { withTimeout(10) { awaitCancellation() } }), "q", library
        ).toList().last()

        assertTrue(last.pending.isEmpty())
        assertEquals(setOf(SearchSourceKind.Server), last.failed)
    }

    @Test
    fun noSourcesAndUnableSourcesCountAsUnanswered() = runTest {
        assertFalse(runSearch(emptyList<SearchSource<String>>(), "q", library).toList().last().answered)
        assertFalse(
            runSearch(listOf(source(SearchSourceKind.Server) { null }), "q", library).toList().last().answered
        )
    }

    @Test
    fun mergeKeepsTheBestScoreAndLeavesTextMatchesOutOfTheGrid() {
        val merged = mergeSearchHits(
            listOf(
                ranked(0.3f to 1L, 0.9f to 2L),
                ranked(0.95f to 1L, 1f to 3L),
                SearchHits(text = listOf(TextPhotoMatch(media(3)), TextPhotoMatch(media(3), fromServer = true))),
            )
        )

        assertEquals(listOf(1L, 2L), merged.ranked.map { it.second.id })
        assertEquals(listOf(false), merged.text.map { it.fromServer })
    }

    private fun source(sourceKind: SearchSourceKind, answer: suspend () -> SearchHits?) = object : SearchSource<String> {
        override val kind = sourceKind
        override suspend fun search(query: String, library: SearchLibrary) = answer()
    }

    private fun ranked(vararg hits: Pair<Float, Long>) = SearchHits(hits.map { (score, id) -> score to media(id) })

    private fun media(id: Long) = UriMedia(
        id = id,
        label = "photo-$id.jpg",
        uri = TestUri("content://media/external/images/media/$id"),
        path = "/storage/emulated/0/DCIM/Camera/photo-$id.jpg",
        relativePath = "DCIM/Camera",
        albumID = 1L,
        albumLabel = "Camera",
        timestamp = 0L,
        fullDate = "",
        mimeType = "image/jpeg",
        favorite = 0,
        trashed = 0,
        size = 1L,
    )
}
