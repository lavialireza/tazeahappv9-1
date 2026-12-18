package com.example.bookapp.ui.screens

/**
 * منطق جست‌وجوی متن در صفحه مطالعه و حالت ورق‌زن.
 * رفتار نرمال‌سازی و تطبیق عمداً بدون تغییر از TextScreen.kt منتقل شده است.
 */

internal data class ReaderSearchMatch(
    val sectionIndex: Int,
    val start: Int,
    val end: Int
)

internal fun normalizeReaderSearchText(value: String): String {
    return value
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace('ة', 'ه')
        .replace('ۀ', 'ه')
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('\u0640', ' ')
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

internal fun findReaderSearchMatches(
    text: String,
    query: String,
    sectionIndex: Int,
    matchMode: String = "exact"
): List<ReaderSearchMatch> {

    val normalizedQuery = normalizeReaderSearchText(query)
    if (normalizedQuery.isBlank()) return emptyList()

    val normalizedText = StringBuilder()
    val originalStarts = mutableListOf<Int>()
    val originalEnds = mutableListOf<Int>()

    text.forEachIndexed { index, originalChar ->
        val normalizedChar = when (originalChar) {
            'ي' -> "ی"
            'ك' -> "ک"
            'ة', 'ۀ' -> "ه"
            'أ', 'إ', 'آ' -> "ا"
            '\u0640' -> " "
            else -> originalChar.toString()
        }

        normalizedChar.forEach { char ->
            if (char in '\u064B'..'\u065F' || char == '\u0670') {
                return@forEach
            }

            if (char.isWhitespace()) {
                if (normalizedText.isNotEmpty() && normalizedText.last() != ' ') {
                    normalizedText.append(' ')
                    originalStarts.add(index)
                    originalEnds.add(index + 1)
                } else if (normalizedText.isNotEmpty()) {
                    originalEnds[originalEnds.lastIndex] = index + 1
                }
            } else {
                normalizedText.append(char)
                originalStarts.add(index)
                originalEnds.add(index + 1)
            }
        }
    }

    val source = normalizedText.toString()
    val matches = mutableListOf<ReaderSearchMatch>()
    var searchFrom = 0

    while (searchFrom <= source.length - normalizedQuery.length) {
        val foundIndex = source.indexOf(
            string = normalizedQuery,
            startIndex = searchFrom,
            ignoreCase = true
        )
        if (foundIndex < 0) break

        val lastIndex = foundIndex + normalizedQuery.length - 1
        val exactMode = matchMode == "exact"
        val leftBoundaryOk = !exactMode ||
            foundIndex == 0 ||
            !source[foundIndex - 1].isLetterOrDigit()
        val rightBoundaryOk = !exactMode ||
            lastIndex == source.lastIndex ||
            !source[lastIndex + 1].isLetterOrDigit()

        if (leftBoundaryOk && rightBoundaryOk &&
            foundIndex < originalStarts.size &&
            lastIndex < originalEnds.size
        ) {
            matches.add(
                ReaderSearchMatch(
                    sectionIndex = sectionIndex,
                    start = originalStarts[foundIndex],
                    end = originalEnds[lastIndex]
                )
            )
        }

        // +1 keeps overlapping partial matches available as well.
        searchFrom = foundIndex + 1
    }

    return matches
}

data class ReaderSearchPreview(
    val matchIndex: Int,
    val sectionTitle: String,
    val snippet: String
)

internal fun buildReaderSearchSnippet(
    text: String,
    match: ReaderSearchMatch,
    maxLength: Int = 180
): String {
    if (text.isBlank()) return ""

    val safeStart = match.start.coerceIn(0, text.length)
    val safeEnd = match.end.coerceIn(safeStart, text.length)

    val lineStart = text.lastIndexOf('\n', (safeStart - 1).coerceAtLeast(0))
        .let { if (it < 0) 0 else it + 1 }
    val lineEndFound = text.indexOf('\n', safeEnd)
    val lineEnd = if (lineEndFound < 0) text.length else lineEndFound

    val line = text.substring(lineStart, lineEnd).trim()
    if (line.length <= maxLength) return line

    val localStart = (safeStart - lineStart).coerceIn(0, line.length)
    val from = (localStart - maxLength / 2).coerceAtLeast(0)
    val to = (from + maxLength).coerceAtMost(line.length)
    return buildString {
        if (from > 0) append("…")
        append(line.substring(from, to))
        if (to < line.length) append("…")
    }
}

internal data class ReaderSearchSuggestionSource(
    val titles: List<String>,
    val words: List<Pair<String, Int>>
)

internal fun buildReaderSearchSuggestionSource(
    sections: List<com.example.bookapp.data.SectionEntity>
): ReaderSearchSuggestionSource {
    val frequencies = linkedMapOf<String, Pair<String, Int>>()
    val tokenRegex = Regex("[\\p{L}\\p{N}]{2,}")

    sections.forEach { section ->
        tokenRegex.findAll(section.content).forEach { match ->
            val display = match.value
            val normalized = normalizeReaderSearchText(display)
            val old = frequencies[normalized]
            frequencies[normalized] = display to ((old?.second ?: 0) + 1)
        }
    }

    return ReaderSearchSuggestionSource(
        titles = sections.map { it.title.trim() }.filter { it.isNotBlank() }.distinct(),
        words = frequencies.values.map { it.first to it.second }
    )
}

internal fun filterReaderSearchSuggestions(
    source: ReaderSearchSuggestionSource,
    query: String
): List<String> {
    val normalizedFullQuery = normalizeReaderSearchText(query)
    val normalizedLastWord = normalizeReaderSearchText(query.substringAfterLast(' '))
    if (normalizedLastWord.length < 2) return emptyList()

    val titles = source.titles.filter {
        normalizeReaderSearchText(it).contains(normalizedFullQuery, ignoreCase = true)
    }.take(3)

    val words = source.words
        .filter { normalizeReaderSearchText(it.first).startsWith(normalizedLastWord) }
        .sortedByDescending { it.second }
        .map { it.first }
        .distinct()
        .take(5)

    return (titles + words)
        .distinct()
        .filter { normalizeReaderSearchText(it) != normalizedFullQuery }
        .take(6)
}
