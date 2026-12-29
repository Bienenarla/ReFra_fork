/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dot.gallery.app.presentation.search.AppSearchSheet
import com.dot.gallery.core.LocalEventHandler
import com.dot.gallery.core.navigate
import com.dot.gallery.core.presentation.components.rememberSearchFocus
import com.dot.gallery.feature.help.domain.HelpSearchIndex
import com.dot.gallery.feature.help.domain.HelpSearchItem
import com.dot.gallery.feature.help.domain.SettingsSearchRegistry
import com.dot.gallery.feature.help.search.HelpFuzzyMatcher
import com.dot.gallery.feature.help.toScreenRoute
import com.dot.gallery.feature.help.ui.SettingsSearchContent

/**
 * Settings in the search overlay: builds the help index (curated settings, the titles
 * settings pages registered at runtime, and tips; no changelog), ranks with the fuzzy matcher
 * and resolves results to real `Screen` routes.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SettingsSearch(
    onClose: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedVisibilityScope,
) {
    val eventHandler = LocalEventHandler.current
    val registeredSettings by SettingsSearchRegistry.entries.collectAsStateWithLifecycle()
    val searchIndex by produceState<List<HelpSearchItem>>(emptyList(), registeredSettings) {
        value = HelpSearchIndex.build(
            releases = emptyList(),
            settingsEntries = registeredSettings,
        )
    }
    var query by rememberSaveable { mutableStateOf("") }

    AppSearchSheet(
        expanded = query.isNotBlank(),
        onClose = onClose,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedContentScope,
    ) { close ->
        SettingsSearchContent(
            query = query,
            onQueryChange = { query = it },
            searchIndex = searchIndex,
            onNavigate = { route -> eventHandler.navigate(route.toScreenRoute()) },
            onBack = close,
            focusRequester = rememberSearchFocus(enabled = true, sharedTransitionScope),
            searchEngine = HelpFuzzyMatcher,
        )
    }
}
