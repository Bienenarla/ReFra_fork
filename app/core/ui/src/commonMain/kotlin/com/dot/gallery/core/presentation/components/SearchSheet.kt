/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import com.dot.gallery.core.presentation.util.LocalHazeState
import com.dot.gallery.ui.theme.Spacing
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * What every search is shown in: islands floating on the blurred screen it was opened on.
 *
 * It is built like the viewer's details panel, with one blur for the whole sheet and only a
 * translucent tint ([GalleryGlass.island][com.dot.gallery.ui.theme.GalleryGlass.island]) for what
 * lies on it. The [field] sits at the bottom, where the search button was, and rides on the
 * keyboard. The [content] ends at it: lists use [SearchSheetList], while a photo grid may fill the
 * sheet and scroll behind the field with the padding it is given, which leaves the keyboard out so
 * that opening it never lays the photos out again.
 *
 * The screen to blur is the source of the surrounding [LocalHazeState]; inside the sheet the local
 * holds a state of its own, for the islands the content scrolls behind.
 *
 * @param onBack called for the back gesture.
 * @param onDismiss called for a tap on the free area above the content.
 * @param showField false while something else needs the bottom edge, such as the selection bar.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchSheet(
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    field: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    showField: Boolean = true,
    content: @Composable BoxScope.(contentPadding: PaddingValues) -> Unit,
) {
    // Before the content, so its own back handling goes first.
    BackHandler(onBack = onBack)

    // Lighter than the islands in dark themes, pure black included, and darker in the light one.
    val backdrop = MaterialTheme.colorScheme.surfaceContainerHighest
    val edges = ScaffoldDefaults.contentWindowInsets
    val keyboard = WindowInsets.ime.exclude(WindowInsets.navigationBars)
    Box(
        modifier
            .fillMaxSize()
            .hazeBlur(
                input = HazeInput.Backdrop(LocalHazeState.current),
                style = HazeMaterials.thin(containerColor = backdrop)
                    // With blur turned off nothing may show through.
                    .then { fallbackColorEffect(HazeColorEffect.tint(backdrop)) },
            )
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
    ) {
        CompositionLocalProvider(LocalHazeState provides rememberHazeState()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                bottomBar = {
                    AnimatedVisibility(
                        visible = showField,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(edges.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                                // Only moved, not padded: the content keeps its place meanwhile.
                                .offset { IntOffset(0, -keyboard.getBottom(this)) },
                            contentAlignment = Alignment.BottomCenter,
                        ) { field() }
                    }
                },
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(edges.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        .consumeWindowInsets(WindowInsets.navigationBars),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    content(PaddingValues(bottom = padding.calculateBottomPadding()))
                }
            }
        }
    }
}

/** A list on a [SearchSheet]: as tall as its rows, and always above the field and the keyboard. */
@Composable
fun SearchSheetList(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .hazeSource(LocalHazeState.current)
            // Taps between the rows belong to the list and do not dismiss the sheet.
            .pointerInput(Unit) { detectTapGestures { } },
        contentPadding = PaddingValues(
            top = Spacing.Small,
            bottom = Spacing.Small + contentPadding.calculateBottomPadding(),
        ),
        content = content,
    )
}

/** An island on a [SearchSheet] that content scrolls behind, such as the field. */
@Composable
fun searchFloatingSurface(shape: Shape = CircleShape): Modifier {
    val color = MaterialTheme.colorScheme.surface
    return galleryFloatingSurface(shape, color, HazeMaterials.thin(containerColor = color))
}
