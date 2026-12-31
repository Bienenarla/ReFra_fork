/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.presentation.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.ui.generated.resources.Res
import com.dot.gallery.core.ui.generated.resources.help_search_clear
import com.dot.gallery.core.ui.util.backClosesKeyboard
import com.dot.gallery.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

private val FieldHeight = 56.dp

/** On tablets the field stays within reach of one hand. */
private val FieldMaxWidth = 640.dp

/**
 * The field of every [SearchSheet]: a back button and the pill, each an island of its own.
 * [fieldModifier] applies to the pill, which the search button grows into. [leadingIcon] replaces
 * the search glyph; [emptyAction] sits at the end while the field is empty, where Clear is otherwise.
 */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
    leadingIcon: (@Composable () -> Unit)? = null,
    emptyAction: (@Composable () -> Unit)? = null,
) {
    val island = searchFloatingSurface()
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .widthIn(max = FieldMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = Spacing.ScreenHorizontal)
            .padding(top = Spacing.Small, bottom = Spacing.Medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavigationBackButton(
            paddingModifier = Modifier,
            containerModifier = Modifier.size(FieldHeight).then(island),
            containerColor = Color.Transparent,
            forcedAction = onBack,
        )
        TextField(
            modifier = Modifier
                .weight(1f)
                .then(fieldModifier)
                .heightIn(min = FieldHeight)
                .then(island)
                .focusRequester(focusRequester)
                // One back gesture closes the keyboard and does what the back button does,
                // instead of the keyboard taking the first gesture on its own (issue 1451).
                .backClosesKeyboard(onBack = onBack),
            value = query,
            onValueChange = { if (it != " ") onQueryChange(it) },
            shape = CircleShape,
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            leadingIcon = leadingIcon ?: {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = hintColor)
            },
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = hintColor,
                    maxLines = 1,
                )
            },
            singleLine = true,
            trailingIcon = if (query.isEmpty()) emptyAction else {
                {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(Res.string.help_search_clear),
                            tint = hintColor,
                        )
                    }
                }
            },
        )
    }
}

/** Focuses a [SearchField] once it is on screen, which opens the keyboard; off when not [enabled]. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberSearchFocus(enabled: Boolean, sharedTransitionScope: SharedTransitionScope): FocusRequester {
    val focusRequester = remember { FocusRequester() }
    // Requesting focus while the shared-bounds morph is still running is dropped by
    // the IME — wait for the transition to settle, then open the keyboard on its own.
    // The request can still race the post-transition layout pass, so retry briefly.
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow { sharedTransitionScope.isTransitionActive }.first { active -> !active }
        repeat(3) { attempt ->
            val focused = runCatching { focusRequester.requestFocus() }.isSuccess
            if (focused) return@LaunchedEffect
            if (attempt < 2) delay(150)
        }
    }
    return focusRequester
}
