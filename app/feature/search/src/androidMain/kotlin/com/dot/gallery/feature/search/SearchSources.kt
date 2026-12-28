/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.search

import android.content.Context
import com.dot.gallery.cloud.core.CloudUri
import com.dot.gallery.cloud.data.repository.CloudRepository
import com.dot.gallery.core.insight.ImageQuad
import com.dot.gallery.core.logging.printWarn
import com.dot.gallery.core.ocr.domain.NormalizedQuad
import com.dot.gallery.core.ocr.repository.OcrRepository
import com.dot.gallery.core.smart.VideoFrameSampler
import com.dot.gallery.data.entity.MediaMetadata
import com.dot.gallery.data.entity.searchableText
import com.dot.gallery.domain.model.ImageEmbedding
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.domain.util.getUri
import com.dot.gallery.feature.classifier.ui.search.RemoteSearchProvider
import com.dot.gallery.feature.classifier.ui.search.SearchHelper
import com.dot.gallery.feature.classifier.ui.search.SearchSourceKind
import com.dot.gallery.feature.classifier.ui.search.TextPhotoMatch
import com.github.panpf.sketch.asBitmapOrNull
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.sketch

// --- Text queries ---

/** Descriptions, places and cameras read from the files. */
internal class MetadataSource(private val metadata: () -> List<MediaMetadata>) : SearchSource<String> {
    override val kind = SearchSourceKind.Library

    override suspend fun search(query: String, library: SearchLibrary): SearchHits {
        val ids = metadata()
            .filter { it.searchableText.contains(query, ignoreCase = true) }
            .mapTo(HashSet()) { it.mediaId }
        return SearchHits(library.withIds(ids).map { 1f to it })
    }
}

/** Server tags synced into Room (e.g. Immich tags); answers offline. */
internal class TagSource(private val cloudRepository: CloudRepository) : SearchSource<String> {
    override val kind = SearchSourceKind.Library

    override suspend fun search(query: String, library: SearchLibrary): SearchHits =
        SearchHits(library.withIds(cloudRepository.findTagMediaIds(query).toHashSet()).map { 1f to it })
}

/** File names, albums, folders, dates and file types. */
internal object NameSource : SearchSource<String> {
    override val kind = SearchSourceKind.Library

    override suspend fun search(query: String, library: SearchLibrary): SearchHits =
        SearchHits(
            matchNames(library.media, query) {
                listOf(it.label, it.albumLabel, it.relativePath, it.fullDate, it.mimeType)
            }
        )
}

/**
 * Text in photos from the on-device index, in index rank order, each with the line to crop around
 * and the words to highlight. The index never holds vault media.
 */
internal class PhotoTextSource(private val ocrRepository: OcrRepository) : SearchSource<String> {
    override val kind = SearchSourceKind.Library

    override suspend fun search(query: String, library: SearchLibrary): SearchHits {
        val ids = runCatching { ocrRepository.search(query) }
            .onFailure { printWarn("search.ocr", "Text index search failed", mapOf("error" to it.toString())) }
            .getOrDefault(emptyList())
        if (ids.isEmpty()) return SearchHits()
        // Without regions the matches still show, only uncropped.
        val regions = runCatching { ocrRepository.matchRegions(query, ids) }
            .onFailure { printWarn("search.ocr", "Reading text matches failed", mapOf("error" to it.toString())) }
            .getOrDefault(emptyMap())
        return SearchHits(
            text = ids.mapNotNull { id ->
                val media = library.byId[id] ?: return@mapNotNull null
                val region = regions[id]
                TextPhotoMatch(
                    media = media,
                    aspectRatio = region?.aspectRatio ?: 0f,
                    line = region?.line?.toImageQuad(),
                    words = region?.words.orEmpty().map { it.toImageQuad() },
                )
            }
        )
    }

    private fun NormalizedQuad.toImageQuad() = ImageQuad(
        topLeft.x, topLeft.y, topRight.x, topRight.y, bottomRight.x, bottomRight.y, bottomLeft.x, bottomLeft.y,
    )
}

/** What is in the photos, found by the on-device model. */
internal class SmartTextSource(
    private val searchHelper: SearchHelper,
    private val embeddings: () -> List<ImageEmbedding>,
) : SearchSource<String> {
    override val kind = SearchSourceKind.SmartSearch
    override val isAvailable get() = searchHelper.isAvailable

    override suspend fun search(query: String, library: SearchLibrary): SearchHits =
        searchHelper.setupTextSession().use { session ->
            searchHelper.nearest(searchHelper.getTextEmbedding(session, query), embeddings(), library)
        }
}

/** Connected servers that run their own smart search (e.g. Immich). */
internal class ServerSmartSource(private val cloudRepository: CloudRepository) : SearchSource<String> {
    override val kind = SearchSourceKind.Server

    override suspend fun search(query: String, library: SearchLibrary): SearchHits =
        SearchHits(rankedRemoteHits(library.resolveRemote(cloudRepository.smartSearch(query).media())))
}

/** Text the server recognized in its photos (e.g. Immich OCR). */
internal class ServerTextSource(private val cloudRepository: CloudRepository) : SearchSource<String> {
    override val kind = SearchSourceKind.Server

    override suspend fun search(query: String, library: SearchLibrary): SearchHits =
        SearchHits(
            text = library.resolveRemote(cloudRepository.textSearch(query).media())
                .map { TextPhotoMatch(media = it, fromServer = true) }
        )
}

/** The Handover index: text embedding and similarity both run on the server. */
internal class HandoverTextSource(private val provider: RemoteSearchProvider) : SearchSource<String> {
    override val kind = SearchSourceKind.Server

    override suspend fun search(query: String, library: SearchLibrary): SearchHits? =
        provider.search(query)?.toSearchHits(library)
}

// --- Image queries: "more like this" ---

/** Photos that look like the picked one, found by the on-device model. */
internal class SmartImageSource(
    private val context: Context,
    private val searchHelper: SearchHelper,
    private val videoFrameSampler: VideoFrameSampler,
    private val embeddings: () -> List<ImageEmbedding>,
) : SearchSource<UriMedia> {
    override val kind = SearchSourceKind.SmartSearch
    override val isAvailable get() = searchHelper.isAvailable

    override suspend fun search(query: UriMedia, library: SearchLibrary): SearchHits =
        searchHelper.setupVisionSession().use { session ->
            // Bound to the engine that opened the session — a model switch
            // mid-flight can't leave this path inconsistent.
            val searchModel = session.model
            val uri = query.getUri()
            // Videos get a real multi-frame embedding; fall back to a
            // poster-frame image embed when frames can't be decoded.
            val frames = if (query.mimeType.startsWith("video/") && searchModel.supportsVideo) {
                videoFrameSampler.sampleFrames(uri)
            } else emptyList()
            val embedding = if (frames.isNotEmpty()) {
                try {
                    searchHelper.getVideoEmbedding(session, frames)
                } finally {
                    frames.forEach { it.recycle() }
                }
            } else {
                val request = ImageRequest(context.applicationContext, uri.toString()) {
                    size(searchModel.visualSearchInputSize, searchModel.visualSearchInputSize)
                }
                val bitmap = context.sketch.execute(request).image?.asBitmapOrNull()
                    ?: throw IllegalStateException("Sketch returned no bitmap for $uri")
                searchHelper.getImageEmbedding(session, bitmap)
            }
            searchHelper.nearest(embedding, embeddings(), library).without(query)
        }
}

/** A cloud photo can be compared by its own server, without the on-device model. */
internal class ServerImageSource(private val cloudRepository: CloudRepository) : SearchSource<UriMedia> {
    override val kind = SearchSourceKind.Server

    override suspend fun search(query: UriMedia, library: SearchLibrary): SearchHits? {
        val ref = CloudUri.parse(query.getUri().toString()) ?: return null
        val similar = cloudRepository.smartSearchByAsset(ref.providerType, ref.configId, ref.remoteId)
        if (similar.isFailure) return null
        return SearchHits(
            rankedRemoteHits(library.resolveRemote(similar.media().filterNot { it.id == query.id }))
        )
    }
}

/** The Handover index; the photo must already be in it (indexed on the server by Smart Scan). */
internal class HandoverImageSource(private val provider: RemoteSearchProvider) : SearchSource<UriMedia> {
    override val kind = SearchSourceKind.Server

    override suspend fun search(query: UriMedia, library: SearchLibrary): SearchHits? =
        provider.similarTo(query.id.toString())?.toSearchHits(library)?.without(query)
}

// --- Shared ---

private fun SearchHelper.nearest(
    embedding: FloatArray,
    candidates: List<ImageEmbedding>,
    library: SearchLibrary,
) = SearchHits(
    sortByCosineDistance(
        searchEmbedding = embedding,
        imageEmbeddingsList = candidates.map { it.embedding },
        imageIdxList = candidates.map { it.id },
    ).mapNotNull { (id, score) -> library.byId[id]?.let { score to it } }
)

private fun SearchHits.without(media: UriMedia) = copy(ranked = ranked.filterNot { it.second.id == media.id })

private fun Result<List<Media>>.media(): List<UriMedia> = getOrNull()?.filterIsInstance<UriMedia>().orEmpty()

private fun List<Pair<String, Float>>.toSearchHits(library: SearchLibrary) = SearchHits(
    mapNotNull { (id, score) -> id.toLongOrNull()?.let(library.byId::get)?.let { score to it } }
)
