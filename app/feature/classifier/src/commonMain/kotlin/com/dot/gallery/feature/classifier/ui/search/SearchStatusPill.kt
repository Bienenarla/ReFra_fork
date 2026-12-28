/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.classifier.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dot.gallery.feature.classifier.generated.resources.Res
import com.dot.gallery.feature.classifier.generated.resources.search_try_again
import com.dot.gallery.feature.classifier.generated.resources.search_unfinished_server
import com.dot.gallery.feature.classifier.generated.resources.search_unfinished_smart
import com.dot.gallery.feature.classifier.generated.resources.search_unfinished_some
import com.dot.gallery.feature.classifier.generated.resources.search_waiting_both
import com.dot.gallery.feature.classifier.generated.resources.search_waiting_server
import com.dot.gallery.feature.classifier.generated.resources.search_waiting_smart
import com.dot.gallery.ui.theme.Spacing
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A source that answers within this time never shows as waiting, so quick searches don't flicker. */
private const val STATUS_DELAY_MS = 300L

/** What the search is still waiting for, or null when only on-device lookups are left. */
internal fun waitingLabel(pending: Set<SearchSourceKind>): StringResource? {
    val smart = SearchSourceKind.SmartSearch in pending
    val server = SearchSourceKind.Server in pending
    return when {
        smart && server -> Res.string.search_waiting_both
        smart -> Res.string.search_waiting_smart
        server -> Res.string.search_waiting_server
        else -> null
    }
}

/** What went wrong while other sources still delivered results, or null when nothing did. */
internal fun unfinishedLabel(failed: Set<SearchSourceKind>): StringResource? = when {
    failed.isEmpty() -> null
    failed == setOf(SearchSourceKind.SmartSearch) -> Res.string.search_unfinished_smart
    failed == setOf(SearchSourceKind.Server) -> Res.string.search_unfinished_server
    else -> Res.string.search_unfinished_some
}

private data class SearchStatus(val label: StringResource, val waiting: Boolean)

/**
 * Shown next to results that may still grow: names what the search is waiting for, then goes away.
 * If something broke it stays instead, with a way to try again.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchStatusPill(
    pending: Set<SearchSourceKind>,
    failed: Set<SearchSourceKind>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = waitingLabel(pending)?.let { SearchStatus(it, waiting = true) }
        ?: unfinishedLabel(failed)?.let { SearchStatus(it, waiting = false) }
    // Outlives [status] so the text stays while the pill animates out.
    var shown by remember { mutableStateOf<SearchStatus?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(status) {
        if (status == null) {
            visible = false
        } else {
            if (!visible) delay(STATUS_DELAY_MS)
            shown = status
            visible = true
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        val current = shown ?: return@AnimatedVisibility
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .padding(start = 12.dp, end = if (current.waiting) Spacing.Medium else Spacing.ExtraSmall)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                if (current.waiting) {
                    LoadingIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = stringResource(current.label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!current.waiting) {
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.search_try_again)) }
                }
            }
        }
    }
}
