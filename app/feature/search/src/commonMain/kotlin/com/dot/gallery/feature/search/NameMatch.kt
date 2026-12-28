/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.feature.search

private const val PHRASE_SCORE = 0.7f
private const val WORDS_SCORE = 0.65f

/** Below any smart search similarity, so a guessed typo never outranks a real match. */
private const val TYPO_SCORE = 0.1f
private const val MIN_TYPO_LENGTH = 4

/**
 * Finds [query] in the text [fieldsOf] gives for each item: the whole phrase first, then items
 * holding every word in any order. Only when neither finds anything are words one typo away tried.
 */
fun <T> matchNames(items: List<T>, query: String, fieldsOf: (T) -> List<String>): List<Pair<Float, T>> {
    val phrase = query.trim()
    if (phrase.isEmpty()) return emptyList()
    val words = phrase.split(' ').filter { it.isNotEmpty() }

    val exact = items.mapNotNull { item ->
        val fields = fieldsOf(item)
        when {
            fields.any { it.contains(phrase, ignoreCase = true) } -> PHRASE_SCORE to item
            words.size > 1 && words.all { word -> fields.any { it.contains(word, ignoreCase = true) } } ->
                WORDS_SCORE to item
            else -> null
        }
    }
    if (exact.isNotEmpty()) return exact.sortedByDescending { it.first }

    // Numbers are dates and counters: "2024" must not turn into "2023".
    if (words.none(::allowsTypo)) return emptyList()
    val lowerWords = words.map { it.lowercase() }
    return items.filter { item ->
        val fields = fieldsOf(item).map { it.lowercase() }
        lowerWords.all { word ->
            fields.any { field ->
                word in field || allowsTypo(word) && field.splitToSequence(*NAME_SEPARATORS).any { isOneTypoApart(word, it) }
            }
        }
    }.map { TYPO_SCORE to it }
}

private val NAME_SEPARATORS = charArrayOf(' ', '/', '_', '-', '.', ',', '(', ')')

private fun allowsTypo(word: String) = word.length >= MIN_TYPO_LENGTH && word.none { it.isDigit() }

/** One letter added, missing, wrong, or swapped with its neighbour. */
fun isOneTypoApart(a: String, b: String): Boolean {
    if (a.length - b.length !in -1..1) return false
    val shorter = minOf(a.length, b.length)
    var start = 0
    while (start < shorter && a[start] == b[start]) start++
    var end = 0
    while (end < shorter - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
    val restA = a.length - start - end
    val restB = b.length - start - end
    return restA <= 1 && restB <= 1 ||
        restA == 2 && restB == 2 && a[start] == b[start + 1] && a[start + 1] == b[start]
}
