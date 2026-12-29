/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The surface a photo is shown on. Search lies over the screen it was opened on, so the same photo
 * can be on both at once. The layer keeps the two apart: a viewer opened from search flies out of
 * and back into the search results, and never moves the grid hidden behind them.
 */
enum class MediaLayer { Screen, Search }

val LocalMediaLayer = staticCompositionLocalOf { MediaLayer.Screen }
