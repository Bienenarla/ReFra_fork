/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens the search of the current page. When a page provides one, its top bar shows a Search
 * button. The app side sets this with `ProvideSearch`; null means the page has no search of its own.
 */
val LocalPageSearch = staticCompositionLocalOf<(() -> Unit)?> { null }
