/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core

import com.dot.gallery.core.presentation.components.classicSearchSlot
import com.dot.gallery.core.presentation.components.routeShownByBar
import com.dot.gallery.core.presentation.util.Screen
import org.junit.Assert.assertEquals
import org.junit.Test

/** The classic navbar and rail must offer Search like the floating chrome does (issue 1392). */
class ClassicNavigationSearchTest {

    @Test
    fun searchSitsBetweenTheTwoPrimaryDestinations() {
        assertEquals(1, classicSearchSlot(itemCount = 2, showSearch = true))
    }

    @Test
    fun searchStaysInTheMiddleForOtherCounts() {
        assertEquals(0, classicSearchSlot(itemCount = 0, showSearch = true))
        assertEquals(0, classicSearchSlot(itemCount = 1, showSearch = true))
        assertEquals(1, classicSearchSlot(itemCount = 3, showSearch = true))
        assertEquals(2, classicSearchSlot(itemCount = 4, showSearch = true))
    }

    @Test
    fun noSlotWithoutSearchAction() {
        assertEquals(-1, classicSearchSlot(itemCount = 2, showSearch = false))
    }

    @Test
    fun leavingBarKeepsItsSelection() {
        // Issue 1451: the bar slides out because the route changed; it must keep showing the
        // route it had, or the selection jumps mid-exit.
        val shown = routeShownByBar(
            shownRoute = Screen.TimelineScreen.route,
            currentRoute = Screen.SettingsScreen(),
            leaving = true,
        )
        assertEquals(Screen.TimelineScreen.route, shown)
    }

    @Test
    fun visibleBarFollowsTheLiveRoute() {
        assertEquals(
            Screen.LibraryScreen(),
            routeShownByBar(
                shownRoute = Screen.TimelineScreen.route,
                currentRoute = Screen.LibraryScreen(),
                leaving = false,
            ),
        )
    }
}
