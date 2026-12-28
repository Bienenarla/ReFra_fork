/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.search

import com.dot.gallery.feature.search.isOneTypoApart
import com.dot.gallery.feature.search.matchNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NameMatchTest {

    private fun find(query: String, vararg names: String) =
        matchNames(names.toList(), query) { listOf(it) }.map { it.second }

    @Test
    fun matchesAnyPartOfTheNameIgnoringCase() {
        assertEquals(listOf("IMG_Beach.jpg"), find("beach", "IMG_Beach.jpg", "forest.jpg"))
    }

    @Test
    fun wholePhraseRanksAheadOfScatteredWords() {
        assertEquals(
            listOf("lake louise.jpg", "louise at the lake.jpg"),
            find("lake louise", "louise at the lake.jpg", "lake louise.jpg", "lake.jpg")
        )
    }

    @Test
    fun wordsCanMatchInDifferentFields() {
        val hits = matchNames(listOf("a"), "camera 2024") { listOf("IMG_2024.jpg", "Camera") }
        assertEquals(1, hits.size)
    }

    @Test
    fun typosAreOnlyTriedWhenNothingMatches() {
        assertEquals(listOf("Urlaub/1.jpg"), find("Urlabu", "Urlaub/1.jpg", "Katze/1.jpg"))
        assertEquals(listOf("Hund.jpg"), find("Hund", "Bund.jpg", "Hund.jpg"))
    }

    @Test
    fun numbersAndShortWordsNeverMatchByTypo() {
        assertTrue(find("2024", "2023", "2025").isEmpty())
        assertTrue(find("cat", "car", "bat").isEmpty())
        assertTrue(find("   ", "car").isEmpty())
    }

    @Test
    fun oneTypoCoversEveryKindOfSingleSlip() {
        assertTrue(isOneTypoApart("beach", "beach"))
        assertTrue(isOneTypoApart("beach", "beac"))
        assertTrue(isOneTypoApart("beach", "beaach"))
        assertTrue(isOneTypoApart("beach", "beech"))
        assertTrue(isOneTypoApart("beach", "baech"))
        assertFalse(isOneTypoApart("beach", "bench1"))
        assertFalse(isOneTypoApart("beach", "torch"))
        assertFalse(isOneTypoApart("beach", "hcaeb"))
    }
}
