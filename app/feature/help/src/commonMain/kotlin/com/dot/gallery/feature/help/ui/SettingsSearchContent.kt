/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.help.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.dot.gallery.core.presentation.components.SearchField
import com.dot.gallery.feature.help.domain.BasicHelpSearchEngine
import com.dot.gallery.feature.help.domain.HelpRoute
import com.dot.gallery.feature.help.domain.HelpSearchEngine
import com.dot.gallery.feature.help.domain.HelpSearchIndex
import com.dot.gallery.feature.help.domain.HelpSearchItem
import com.dot.gallery.feature.help.domain.HelpSearchKind
import com.dot.gallery.feature.help.generated.resources.Res
import com.dot.gallery.feature.help.generated.resources.settings_search_hint
import com.dot.gallery.feature.help.generated.resources.settings_search_no_results
import org.jetbrains.compose.resources.stringResource

/** Settings search lists settings before tips: the user came from Settings. */
private val SettingsResultOrder = listOf(HelpSearchKind.SETTING, HelpSearchKind.TIP)

/**
 * Search across every settings page and help tip, opened from the Settings top bar. It reuses
 * the Help index ([HelpSearchIndex.forSettingsSearch] keeps settings and tips) and the Help
 * result rows, which appear as the user types.
 */
@Composable
fun SettingsSearchContent(
    query: String,
    onQueryChange: (String) -> Unit,
    searchIndex: List<HelpSearchItem>,
    onNavigate: (HelpRoute) -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    searchEngine: HelpSearchEngine = BasicHelpSearchEngine,
) {
    val items = remember(searchIndex) { HelpSearchIndex.forSettingsSearch(searchIndex) }
    val results = remember(query, items) { searchEngine.search(items, query, limit = 40) }
    Column {
        SearchField(
            query = query,
            onQueryChange = onQueryChange,
            onClear = { onQueryChange("") },
            onBack = onBack,
            placeholder = stringResource(Res.string.settings_search_hint),
            focusRequester = focusRequester,
        )
        if (query.isNotBlank()) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = WindowInsets.navigationBars.asPaddingValues(),
            ) {
                helpSearchResults(
                    results = results,
                    query = query,
                    order = SettingsResultOrder,
                    noResults = Res.string.settings_search_no_results,
                    onClick = { item -> item.route?.let(onNavigate) },
                )
            }
        }
    }
}
