/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.dot.gallery.core.presentation.components.SearchSheet
import com.dot.gallery.core.presentation.util.sharedSearchBounds

/**
 * The [SearchSheet] with everything Android adds: it grows out of the navigation's search button,
 * stays clear of the keyboard and closes on back. [content] gets the function that closes it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun AppSearchSheet(
    expanded: Boolean,
    onClose: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val close = {
        // Hide the keyboard up front, or it stays until the exit transition removes the field.
        focusManager.clearFocus()
        keyboard?.hide()
        onClose()
    }
    // Before the content, so its own back handling (clearing the query) goes first.
    BackHandler(onBack = close)

    val density = LocalDensity.current
    SearchSheet(
        expanded = expanded,
        onDismiss = close,
        modifier = Modifier.sharedSearchBounds(sharedTransitionScope, animatedVisibilityScope),
        // Where the keyboard will end up: following it frame by frame would relayout each time.
        keyboardHeight = with(density) { WindowInsets.imeAnimationTarget.getBottom(this).toDp() },
    ) { content(close) }
}
