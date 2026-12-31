/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.search

import com.dot.gallery.core.presentation.util.Screen
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.feature.search.SearchScope
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchOverlayControllerTest {

    private var entryId: String? = "timeline"
    private val controller = SearchOverlayController { entryId }

    @Test
    fun searchStaysWithTheScreenItWasOpenedOn() {
        controller.openPhotos()
        val session = controller.sessionOn("timeline")
        assertNotNull(session)

        // An album opened from the results covers the search; going back shows the same one again.
        assertNull(controller.sessionOn("album"))
        assertSame(session, controller.sessionOn("timeline"))
    }

    @Test
    fun aSecondTapKeepsTheOpenSearch() {
        controller.openPhotos()
        val session = controller.session
        controller.openPhotos()
        assertSame(session, controller.session)
    }

    @Test
    fun aTipInSettingsSearchLeadsToPhotoSearch() {
        controller.openSettings()
        assertTrue(controller.openRoute(Screen.SearchScreen()))
        assertEquals(SearchKind.Photos, controller.session?.kind)
    }

    @Test
    fun helpAndSettingsAreSeparateSearches() {
        controller.openHelp()
        assertEquals(SearchKind.Help, controller.session?.kind)
        controller.openSettings()
        assertEquals(SearchKind.Settings, controller.session?.kind)
    }

    @Test
    fun theSearchButtonOpensTheScreensOwnSearchFirst() {
        controller.setOwnSearch("help") { controller.openHelp() }
        assertTrue(controller.hasOwnSearch("help"))
        assertFalse(controller.hasOwnSearch("timeline"))

        controller.open(inSettings = false)
        assertEquals(SearchKind.Photos, controller.session?.kind)
        controller.open(inSettings = true)
        assertEquals(SearchKind.Settings, controller.session?.kind)

        entryId = "help"
        controller.open(inSettings = true)
        assertEquals(SearchKind.Help, controller.session?.kind)

        controller.setOwnSearch("help", null)
        assertFalse(controller.hasOwnSearch("help"))
    }

    @Test
    fun openingOnAnotherScreenStartsOver() {
        controller.openPhotos()
        entryId = "album"
        val scope = SearchScope("Holiday", flowOf(MediaState()))
        controller.openPhotos(scope)

        assertNull(controller.sessionOn("timeline"))
        assertSame(scope, controller.sessionOn("album")?.scope)
    }

    @Test
    fun routesOpenSearchWithTheirText() {
        assertFalse(controller.openRoute(Screen.TimelineScreen.route))
        assertNull(controller.session)

        assertTrue(controller.openRoute(Screen.SearchScreen()))
        assertEquals("", controller.session?.query)

        // Text to search replaces a search that is already open.
        assertTrue(controller.openRoute("${Screen.SearchScreen()}?query=caf%C3%A9%20%26%20bar"))
        assertEquals("caf\u00e9 & bar", controller.session?.query)
    }

    @Test
    fun nothingOpensWithoutAScreen() {
        entryId = null
        controller.openSettings()
        assertNull(controller.session)
    }

    @Test
    fun closingEndsTheSearch() {
        controller.openSettings()
        assertEquals(SearchKind.Settings, controller.session?.kind)
        controller.close()
        assertNull(controller.sessionOn("timeline"))
    }
}
