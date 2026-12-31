/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.help.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.dot.gallery.core.presentation.components.SearchField
import com.dot.gallery.core.presentation.components.SearchSheet
import com.dot.gallery.core.presentation.components.SearchSheetList
import com.dot.gallery.core.presentation.components.rememberSearchFocus
import com.dot.gallery.core.presentation.util.sharedSearchBounds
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
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SettingsSearchContent(
    scope: HelpSearchScope,
    query: String,
    onQueryChange: (String) -> Unit,
    searchIndex: List<HelpSearchItem>,
    onNavigate: (HelpRoute) -> Unit,
    onClose: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    searchEngine: HelpSearchEngine = BasicHelpSearchEngine,
) {
    val items = remember(searchIndex, scope) {
        if (scope == HelpSearchScope.Settings) HelpSearchIndex.forSettingsSearch(searchIndex) else searchIndex
    }
    val results = remember(query, items) { searchEngine.search(items, query, limit = 40) }
    SearchSheet(
        onBack = onClose,
        onDismiss = onClose,
        field = {
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                onClear = { onQueryChange("") },
                onBack = onClose,
                placeholder = stringResource(scope.hint),
                focusRequester = rememberSearchFocus(enabled = true, sharedTransitionScope),
                fieldModifier = Modifier.sharedSearchBounds(sharedTransitionScope, animatedVisibilityScope),
            )
        },
    ) { contentPadding ->
        if (query.isNotBlank()) {
            SearchSheetList(contentPadding) {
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
