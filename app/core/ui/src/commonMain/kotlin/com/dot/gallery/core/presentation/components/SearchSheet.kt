/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Share of the height a sheet may take while the screen behind it stays visible. */
private const val CompactHeightFraction = 0.72f
private val CompactMinHeight = 200.dp
private val SheetCornerRadius = 28.dp

/** Dimmed strip kept between the compact sheet and the keyboard, so there is somewhere to tap. */
private val KeyboardGap = 32.dp

/**
 * The sheet search drops down from the top, over the screen it was opened on. It starts compact,
 * no taller than its [content] needs, and fills the screen once [expanded]. Tapping beside it
 * calls [onDismiss].
 *
 * The content is laid out once at its final size and only the sheet's edge moves, in the draw
 * phase, so growing and shrinking never measures a photo grid again for each frame.
 *
 * [modifier] applies to the sheet itself, not to the dimmed area around it.
 */
@Composable
fun SearchSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardHeight: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
        )

        val compactHeight = minOf(maxHeight * CompactHeightFraction, maxHeight - keyboardHeight - KeyboardGap)
            .coerceIn(minOf(CompactMinHeight, maxHeight), maxHeight)
        val fullHeight = constraints.maxHeight
        var height by remember { mutableIntStateOf(0) }
        val edge = remember { Animatable(0f) }
        LaunchedEffect(height) {
            if (edge.value == 0f) edge.snapTo(height.toFloat())
            else edge.animateTo(height.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
        }

        val outline = remember { Path() }
        fun outlineOf(size: Size, cornerRadius: Float): Path {
            // Until the first height is known there is nothing to animate from.
            val bottom = if (edge.value > 0f) edge.value else size.height
            // The corners straighten over the last stretch, as the edge reaches the screen's own.
            val corner = CornerRadius(cornerRadius.coerceAtMost((fullHeight - bottom).coerceAtLeast(0f)))
            outline.rewind()
            outline.addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, size.width, bottom),
                    bottomLeft = corner,
                    bottomRight = corner,
                )
            )
            return outline
        }

        val sheetColor = MaterialTheme.colorScheme.surface
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(if (expanded) Modifier.height(maxHeight) else Modifier.heightIn(max = compactHeight))
                .onSizeChanged { height = it.height }
                .drawWithContent {
                    val sheet = outlineOf(size, SheetCornerRadius.toPx())
                    // Reaches past the content while the sheet shrinks, until the edge catches up.
                    drawPath(sheet, sheetColor)
                    clipPath(sheet) { this@drawWithContent.drawContent() }
                }
                // Taps between the controls belong to the sheet, not to the screen behind it.
                .pointerInput(Unit) { detectTapGestures { } }
                .consumeWindowInsets(if (expanded) WindowInsets() else WindowInsets.navigationBars)
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                content()
            }
        }
    }
}
