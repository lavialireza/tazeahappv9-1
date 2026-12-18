package com.example.bookapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.bookapp.data.GlossaryOccurrence
import kotlinx.coroutines.launch

/**
 * حالت مطالعه حرفه‌ای: امکان سوایپ (کشیدن انگشت) بین بخش‌های یک نقش،
 * بدون نیاز به برگشتن به فهرست بعد از هر بخش.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TextPagerScreen(
    sections: List<com.example.bookapp.data.SectionEntity>,
    startIndex: Int,
    isBookmarked: (Long) -> Boolean,
    onToggleBookmark: (Long) -> Unit,
    onPageShown: (Long) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAttachAudio: (sectionId: Long, uri: android.net.Uri) -> Unit = { _, _ -> },
    onRemoveAudio: (sectionId: Long) -> Unit = {},
    footnotesForSection: suspend (Long) -> List<com.example.bookapp.data.FootnoteEntity> = { emptyList() },
    glossaryForSection: suspend (com.example.bookapp.data.SectionEntity) -> List<GlossaryOccurrence> = { emptyList() },
    onAddFootnote: suspend (Long, String, String) -> Result<Unit> = { _, _, _ ->
        Result.failure(IllegalStateException("ذخیره پاورقی در دسترس نیست"))
    },
    onEditFootnote: (Long, com.example.bookapp.data.FootnoteEntity, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteFootnote: (Long, com.example.bookapp.data.FootnoteEntity) -> Unit = { _, _ -> },
    canViewFootnotes: Boolean = true,
    canAddFootnote: Boolean = true,
    canEditFootnote: Boolean = true,
    canDeleteFootnote: Boolean = true,
    canBookmark: Boolean = true,
    canBookmarkDelete: Boolean = true,
    canAudio: Boolean = true,
    canTts: Boolean = true,
    canCopy: Boolean = true,
    canShare: Boolean = true,
    canNavigate: Boolean = true,
    fieldTitle: String? = null,
    taziehTitle: String? = null,
    roleTitle: String? = null,
    onBack: () -> Unit
) {
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = startIndex.coerceIn(
            0,
            (sections.size - 1).coerceAtLeast(0)
        )
    ) {
        sections.size
    }

    val pagerScope = rememberCoroutineScope()

    var searchPanelVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchScope by remember { mutableStateOf("section") }
    var searchMode by remember { mutableStateOf("exact") }
    var searchMatches by remember {
        mutableStateOf(emptyList<ReaderSearchMatch>())
    }
    var selectedSearchIndex by remember { mutableIntStateOf(0) }
    var searchHasExecuted by remember { mutableStateOf(false) }

    val executeReaderSearch: () -> Unit = {
        val query = searchQuery.trim()

        searchHasExecuted = true
        selectedSearchIndex = 0

        searchMatches = if (query.isBlank()) {
            emptyList()
        } else {
            val result = mutableListOf<ReaderSearchMatch>()

            val indexes = when (searchScope) {
                "section" -> listOf(pagerState.currentPage)
                "role" -> sections.indices.toList()
                else -> emptyList()
            }

            indexes.forEach { index ->
                if (index in sections.indices) {
                    result.addAll(
                        findReaderSearchMatches(
                            text = sections[index].content,
                            query = query,
                            sectionIndex = index,
                            matchMode = searchMode
                        )
                    )
                }
            }

            result
        }

        searchMatches.firstOrNull()?.let { first ->
            pagerScope.launch {
                pagerState.animateScrollToPage(first.sectionIndex)
            }
        }
    }

    LaunchedEffect(searchQuery, searchScope, searchMode) {
        if (searchQuery.isBlank()) {
            searchMatches = emptyList()
            selectedSearchIndex = 0
            searchHasExecuted = false
        } else {
            kotlinx.coroutines.delay(280)
            executeReaderSearch()
        }
    }

    val moveToReaderSearchResult: (Int) -> Unit = { direction ->
        if (searchMatches.isNotEmpty()) {
            val nextIndex = (
                selectedSearchIndex + direction + searchMatches.size
            ) % searchMatches.size

            selectedSearchIndex = nextIndex

            val targetMatch = searchMatches[nextIndex]

            if (targetMatch.sectionIndex in sections.indices) {
                pagerScope.launch {
                    pagerState.animateScrollToPage(
                        targetMatch.sectionIndex
                    )
                }
            }
        }
    }

    val currentReaderSearchMatch =
        searchMatches.getOrNull(selectedSearchIndex)

    val currentSearchResultPosition =
        if (searchMatches.isEmpty()) 0 else selectedSearchIndex + 1

    val currentSearchResultCount = searchMatches.size
val currentSearchResultSectionTitle =
        currentReaderSearchMatch
            ?.sectionIndex
            ?.let { sections.getOrNull(it)?.title }
            .orEmpty()

    val currentSearchResultSnippets = remember(searchMatches, sections) {
        searchMatches.mapIndexed { index, match ->
            val matchedSection = sections.getOrNull(match.sectionIndex)
            ReaderSearchPreview(
                matchIndex = index,
                sectionTitle = matchedSection?.title.orEmpty(),
                snippet = matchedSection?.let {
                    buildReaderSearchSnippet(it.content, match)
                }.orEmpty()
            )
        }
    }

    val readerSearchSuggestionSource = remember(sections) {
        buildReaderSearchSuggestionSource(sections)
    }
    val currentSearchSuggestions = remember(readerSearchSuggestionSource, searchQuery) {
        filterReaderSearchSuggestions(readerSearchSuggestionSource, searchQuery)
    }

    LaunchedEffect(pagerState.currentPage) {
        if (sections.isNotEmpty() &&
            pagerState.currentPage in sections.indices
        ) {
            onPageShown(sections[pagerState.currentPage].id)
        }
    }

    Column(Modifier.fillMaxSize()) {

        if (sections.isNotEmpty()) {
            LinearProgressIndicator(
                progress = {
                    (pagerState.currentPage + 1).toFloat() /
                        sections.size.toFloat()
                },
                modifier = Modifier.fillMaxWidth()
            )

            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { page ->

                val section = sections[page]

                var pageFootnotes by remember(section.id) {
                    mutableStateOf(listOf<com.example.bookapp.data.FootnoteEntity>())
                }
                var pageGlossaryOccurrences by remember(section.id) {
                    mutableStateOf(emptyList<GlossaryOccurrence>())
                }

                LaunchedEffect(section.id) {
                    pageFootnotes = footnotesForSection(section.id)
                    pageGlossaryOccurrences = runCatching { glossaryForSection(section) }.getOrDefault(emptyList())
                }

                val pageMatches = searchMatches
                    .filter { it.sectionIndex == page }
                    .map { it.start until it.end }

                val selectedRange = currentReaderSearchMatch
                    ?.takeIf { it.sectionIndex == page }
                    ?.let { it.start until it.end }

                Column(Modifier.fillMaxSize()) {

                    TextScreen(
                        title = "${section.title}  (${page + 1}/${sections.size})",
                        content = section.content,
                        isBookmarked = isBookmarked(section.id),

                        onToggleBookmark = {
                            if (
                                (isBookmarked(section.id) && canBookmarkDelete) ||
                                (!isBookmarked(section.id) && canBookmark)
                            ) {
                                onToggleBookmark(section.id)
                            }
                        },

                        sectionId = section.id,
                        audioUrl = section.audioUrl,

                        onOpenSearch = {
                            searchPanelVisible = !searchPanelVisible
                        },

                        onAdvancedSearch = onOpenSearch,

                        localSearchVisible = searchPanelVisible,
                        localSearchQuery = searchQuery,
                        onLocalSearchQueryChange = {
                            searchQuery = it
                            searchMatches = emptyList()
                            selectedSearchIndex = 0
                            searchHasExecuted = false
                        },

                        onLocalSearchModeChange = {
                            searchMode = it
                            searchMatches = emptyList()
                            selectedSearchIndex = 0
                            searchHasExecuted = false
                        },

                        onClearLocalSearch = {
                            searchQuery = ""
                            searchMatches = emptyList()
                            selectedSearchIndex = 0
                            searchHasExecuted = false
                        },

                        onSelectLocalSearchSuggestion = { suggestion ->
                            searchQuery = suggestion
                            searchMatches = emptyList()
                            selectedSearchIndex = 0
                            searchHasExecuted = false
                        },

                        localSearchMode = searchMode,
                        localSearchSuggestions = currentSearchSuggestions,
                        localSearchResultSnippets = currentSearchResultSnippets,
                        onSelectLocalSearchResult = { resultIndex ->
                            if (resultIndex in searchMatches.indices) {
                                selectedSearchIndex = resultIndex
                                val selected = searchMatches[resultIndex]
                                if (selected.sectionIndex in sections.indices) {
                                    pagerScope.launch {
                                        pagerState.animateScrollToPage(selected.sectionIndex)
                                    }
                                }
                            }
                        },

                        localSearchScope = searchScope,
                        onLocalSearchScopeChange = {
                            searchScope = it
                            searchMatches = emptyList()
                            selectedSearchIndex = 0
                            searchHasExecuted = false
                        },

                        onExecuteLocalSearch = executeReaderSearch,
localSearchResultPosition = currentSearchResultPosition,
localSearchResultCount = currentSearchResultCount,
localSearchHasExecuted = searchHasExecuted,

localSearchResultSectionTitle = currentSearchResultSectionTitle,
localSearchResultIsCurrentSection =
    currentReaderSearchMatch?.sectionIndex == page,
                        onPreviousLocalSearchResult = {
                            moveToReaderSearchResult(-1)
                        },

                        onNextLocalSearchResult = {
                            moveToReaderSearchResult(1)
                        },

                        onCloseLocalSearch = {
                            searchPanelVisible = false
                        },

                        searchHighlights = pageMatches,
                        selectedSearchHighlight = selectedRange,

                        onOpenSettings = onOpenSettings,

                        hasPrevSection = page > 0,
                        hasNextSection = page < sections.size - 1,
                        canNavigate = canNavigate,

                        onPrevSection = {
                            pagerScope.launch {
                                pagerState.animateScrollToPage(page - 1)
                            }
                        },

                        onNextSection = {
                            pagerScope.launch {
                                pagerState.animateScrollToPage(page + 1)
                            }
                        },

                        onAttachAudio = { uri ->
                            onAttachAudio(section.id, uri)
                        },

                        onRemoveAudio = {
                            onRemoveAudio(section.id)
                        },

                        footnotes = pageFootnotes,
                        glossaryOccurrences = pageGlossaryOccurrences,

                        onAddFootnote = { term, explanation ->
                            val result = onAddFootnote(
                                section.id,
                                term,
                                explanation
                            )

                            if (result.isSuccess) {
                                pageFootnotes = footnotesForSection(section.id)
                            }

                            result
                        },

                        onEditFootnote = { fn, term, explanation ->
                            onEditFootnote(
                                section.id,
                                fn,
                                term,
                                explanation
                            )

                            pagerScope.launch {
                                pageFootnotes = footnotesForSection(section.id)
                            }
                        },

                        onDeleteFootnote = { fn ->
                            onDeleteFootnote(section.id, fn)

                            pagerScope.launch {
                                pageFootnotes = footnotesForSection(section.id)
                            }
                        },

                        canViewFootnotes = canViewFootnotes,
                        canAddFootnote = canAddFootnote,
                        canEditFootnote = canEditFootnote,
                        canDeleteFootnote = canDeleteFootnote,

                        canBookmark = canBookmark,
                        canBookmarkDelete = canBookmarkDelete,
                        canAudio = canAudio,
                        canTts = canTts,
                        canCopy = canCopy,
                        canShare = canShare,

                        fieldTitle = fieldTitle,
                        taziehTitle = taziehTitle,
                        roleTitle = roleTitle,

                        onBack = onBack
                    )
                }
            }
        }
    }
}
