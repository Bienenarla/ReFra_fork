/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.help

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.dot.gallery.app.presentation.search.LocalSearchOverlay
import com.dot.gallery.core.LocalEventHandler
import com.dot.gallery.core.LocalPageSearch
import com.dot.gallery.core.navigate
import com.dot.gallery.feature.help.data.ChangelogRepository
import com.dot.gallery.feature.help.ui.HelpActions
import com.dot.gallery.feature.help.ui.HelpContent
import com.dot.gallery.feature.help.ui.HelpState
import com.dot.gallery.feature.help.ui.LocalReduceMotion
import com.dot.gallery.feature.help.ui.rememberReduceMotion
import com.dot.gallery.feature.help.toScreenRoute

/**
 * Thin app-side wrapper over [HelpContent]: loads the changelog from bundled
 * assets, gives the page its search and resolves
 * [com.dot.gallery.feature.help.domain.HelpRoute] to `Screen.*` routes.
 */
@Composable
fun HelpScreen() {
    val eventHandler = LocalEventHandler.current
    val context = LocalContext.current
    val searchOverlay = LocalSearchOverlay.current

    val currentRelease = remember { ChangelogRepository.getCurrent(context) }

    CompositionLocalProvider(
        LocalReduceMotion provides rememberReduceMotion(),
        LocalPageSearch provides searchOverlay?.let { it::openHelp },
    ) {
        HelpContent(
            state = HelpState(currentRelease = currentRelease),
            actions = HelpActions(
                onNavigate = { route -> eventHandler.navigate(route.toScreenRoute()) },
            ),
        )
    }
}
