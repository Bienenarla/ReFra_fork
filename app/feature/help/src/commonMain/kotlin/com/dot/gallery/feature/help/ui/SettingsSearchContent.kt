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
import com.dot.gallery.feature.help.generated.resources.help_search_hint
import com.dot.gallery.feature.help.generated.resources.help_search_no_results
import com.dot.gallery.feature.help.generated.resources.settings_search_hint
import com.dot.gallery.feature.help.generated.resources.settings_search_no_results
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where the search was opened: what it covers and what it lists first. */
enum class HelpSearchScope(
    internal val order: List<HelpSearchKind>,
    internal val hint: StringResource,
    internal val noResults: StringResource,
) {
    /** Settings and tips; the rest leads away from Settings ([HelpSearchIndex.forSettingsSearch]). */
    Settings(
        order = listOf(HelpSearchKind.SETTING, HelpSearchKind.TIP),
        hint = Res.string.settings_search_hint,
        noResults = Res.string.settings_search_no_results,
    ),

    /** The whole help index, tips first. */
    Help(
        order = listOf(
            HelpSearchKind.TIP,
            HelpSearchKind.SETTING,
            HelpSearchKind.QUICK_ACTION,
            HelpSearchKind.CHANGELOG,
        ),
        hint = Res.string.help_search_hint,
        noResults = Res.string.help_search_no_results,
    ),
}

/** Search across the help index, opened from Settings or from Help; results appear as the user types. */
@Composable
fun SettingsSearchContent(
    scope: HelpSearchScope,
    query: String,
    onQueryChange: (String) -> Unit,
    searchIndex: List<HelpSearchItem>,
    onNavigate: (HelpRoute) -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    searchEngine: HelpSearchEngine = BasicHelpSearchEngine,
) {
    val items = remember(searchIndex, scope) {
        if (scope == HelpSearchScope.Settings) HelpSearchIndex.forSettingsSearch(searchIndex) else searchIndex
    }
    val results = remember(query, items) { searchEngine.search(items, query, limit = 40) }
    Column {
        SearchField(
            query = query,
            onQueryChange = onQueryChange,
            onClear = { onQueryChange("") },
            onBack = onBack,
            placeholder = stringResource(scope.hint),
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
                    order = scope.order,
                    noResults = scope.noResults,
                    onClick = { item -> item.route?.let(onNavigate) },
                )
            }
        }
    }
}
