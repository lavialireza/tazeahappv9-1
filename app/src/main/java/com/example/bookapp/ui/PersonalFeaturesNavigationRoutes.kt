package com.example.bookapp.ui

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.example.bookapp.data.*
import com.example.bookapp.ui.screens.*
import kotlinx.coroutines.launch

/**
 * Navigation destinations for user-owned features: search, bookmarks, notes, and My Role.
 *
 * Permission checks and existing read/write behavior remain at each destination boundary.
 */
internal fun NavGraphBuilder.personalFeaturesNavigationRoutes(
    context: Context,
    navController: NavHostController,
    db: AppDatabase,
    publicViewer: Boolean,
    featureEnabled: (String) -> Boolean,
    exportAllowed: (String, String, String, String, String) -> Boolean,
    notifyExportDenied: () -> Unit
) {
        if (featureEnabled("search.basic")) composable(ROUTE_SEARCH) {
            var fields by remember { mutableStateOf(listOf<com.example.bookapp.data.FieldEntity>()) }
            var allTaziehs by remember { mutableStateOf(listOf<com.example.bookapp.data.TaziehEntity>()) }
            var allRoles by remember { mutableStateOf(listOf<com.example.bookapp.data.RoleEntity>()) }
            var allSections by remember { mutableStateOf(listOf<SectionEntity>()) }
            var searchCorpus by remember { mutableStateOf(emptyList<com.example.bookapp.data.SearchCorpusRow>()) }
            var bookmarkedIds by remember { mutableStateOf(Prefs.getBookmarks(context)) }
            LaunchedEffect(Unit) {
                fields = db.fieldDao().getAll()
                allTaziehs = db.taziehDao().getAll()
                allRoles = allTaziehs.flatMap { db.roleDao().getByTazieh(it.id) }
                allSections = db.sectionDao().getAll()
                searchCorpus = db.searchDao().getSearchCorpus()
            }
            SearchScreen(
                fields = fields,
                allTaziehs = allTaziehs,
                allRoles = allRoles,
                allSections = allSections,
                onSearch = { query, options ->
                    com.example.bookapp.data.AdvancedSearchEngine.search(searchCorpus, query, options)
                },
                onResultClick = { result -> navController.navigate("text/${result.sectionId}") },
                onSearchDialogues = { query -> db.searchDao().searchDialogues(query) },
                onSearchGlossary = { query ->
                    val normalized = com.example.bookapp.data.normalizeSearchText(query)
                    val queryTokens = normalized.split(' ').filter { it.isNotBlank() }.distinct()
                    fun matches(value: String): Boolean {
                        val candidate = com.example.bookapp.data.normalizeSearchText(value)
                        return queryTokens.isNotEmpty() && queryTokens.all { candidate.contains(it) }
                    }
                    val glossary = db.glossaryDao()
                    val spellingsByTerm = glossary.allSpellings().groupBy { it.termId }
                    val meaningsByTerm = glossary.allMeanings().groupBy { it.termId }
                    glossary.allTerms().asSequence().filter { term ->
                        term.reviewStatus != com.example.bookapp.data.GlossaryTermEntity.STATUS_REJECTED &&
                            (!publicViewer || term.reviewStatus == com.example.bookapp.data.GlossaryTermEntity.STATUS_VERIFIED)
                    }.mapNotNull { term ->
                        val matchingSpelling = spellingsByTerm[term.id].orEmpty().firstOrNull { matches(it.spelling) }
                        val meanings = meaningsByTerm[term.id].orEmpty().filter { meaning ->
                            meaning.reviewStatus != com.example.bookapp.data.GlossaryTermEntity.STATUS_REJECTED &&
                                (!publicViewer || meaning.reviewStatus == com.example.bookapp.data.GlossaryTermEntity.STATUS_VERIFIED)
                        }
                        val matchingMeaning = meanings.firstOrNull { matches(it.meaning) || matches(it.sourceTitle) }
                        val headMatch = matches(term.headword) || matches(term.normalizedHeadword)
                        if (headMatch || matchingSpelling != null || matchingMeaning != null) {
                            com.example.bookapp.ui.screens.GlossarySearchHit(term.id, term.headword, matchingMeaning?.meaning ?: meanings.firstOrNull()?.meaning.orEmpty(), matchingMeaning?.sourceTitle ?: meanings.firstOrNull()?.sourceTitle.orEmpty())
                        } else null
                    }.take(100).toList()
                },
                onDialogueResultClick = { d ->
                    if (featureEnabled("dialogues.view")) {
                        navController.navigate("dialogue_reader/${d.dialogueId}")
                    }
                },
                isBookmarked = { id -> id in bookmarkedIds },
                showBookmarks = featureEnabled("bookmarks.view"),
                advancedEnabled = featureEnabled("advancedSearch.filters"),
                onToggleBookmark = { id ->
                    if (featureEnabled("bookmarks.add")) {
                        Prefs.toggleBookmark(context, id)
                        bookmarkedIds = Prefs.getBookmarks(context)
                    } else {
                        android.widget.Toast.makeText(context, "دسترسی به علاقه‌مندی‌ها فعال نیست.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        if (featureEnabled("bookmarks.view")) composable(ROUTE_BOOKMARKS) {
            var items by remember { mutableStateOf(listOf<SearchResult>()) }
            LaunchedEffect(Unit) {
                val ids = Prefs.getBookmarks(context).toList()
                items = if (ids.isEmpty()) emptyList() else db.searchDao().getByIds(ids)
            }
            BookmarksScreen(
                items = items,
                onItemClick = { result -> navController.navigate("text/${result.sectionId}") },
                onRemove = { result ->
                    if (featureEnabled("bookmarks.delete")) {
                        Prefs.toggleBookmark(context, result.sectionId)
                        items = items.filterNot { it.sectionId == result.sectionId }
                    }
                },
                canDelete = featureEnabled("bookmarks.delete"),
                onBack = { navController.popBackStack() }
            )
        }

        if (featureEnabled("notes.view")) composable(ROUTE_NOTES) {
            var notes by remember { mutableStateOf(listOf<NoteEntity>()) }
            var linkedNoteInfo by remember { mutableStateOf(emptyMap<Long, NoteLinkInfo>()) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val visibleEntry by navController.currentBackStackEntryAsState()

            suspend fun reload() {
                val loadedNotes = db.noteDao().getAll()
                notes = loadedNotes
                val links = mutableMapOf<Long, NoteLinkInfo>()
                loadedNotes.forEach { note ->
                    val sectionUid = note.sectionUid?.takeIf { it.isNotBlank() } ?: return@forEach
                    val section = db.sectionDao().getByUid(sectionUid) ?: return@forEach
                    val role = try { db.roleDao().getById(section.roleId) } catch (_: Exception) { null } ?: return@forEach
                    val tazieh = db.taziehDao().getById(role.taziehId)
                    val label = listOfNotNull(tazieh?.title, role.title, section.title).joinToString(" ← ")
                    links[note.id] = NoteLinkInfo(
                        label = label,
                        sectionId = section.id,
                        roleId = role.id,
                        roleTitle = role.title
                    )
                }
                linkedNoteInfo = links
            }
            LaunchedEffect(visibleEntry?.destination?.route) {
                if (visibleEntry?.destination?.route == ROUTE_NOTES) reload()
            }

            NotesScreen(
                notes = notes,
                onAddNote = { title, content ->
                    val note = NoteEntity(title = title, content = content)
                    scope.launch {
                        db.noteDao().insert(note)
                        reload()
                    }
                },
                onUpdateNote = { note, title, content ->
                    scope.launch {
                        db.noteDao().update(note.copy(title = title, content = content))
                        reload()
                    }
                },
                onDeleteNote = { id ->
                    scope.launch {
                        db.noteDao().delete(id)
                        reload()
                    }
                },
                onBack = { navController.popBackStack() },
                canAdd = featureEnabled("notes.add"),
                canEdit = featureEnabled("notes.edit"),
                canDelete = featureEnabled("notes.delete"),
                linkedNoteInfo = if (featureEnabled("training.rehearse")) linkedNoteInfo else emptyMap(),
                onOpenLinkedNote = { note ->
                    linkedNoteInfo[note.id]?.let { link ->
                        navController.currentBackStackEntry?.savedStateHandle?.set(
                            "rehearsal_selected_section_ids",
                            longArrayOf(link.sectionId)
                        )
                        navController.navigate("rehearsal/${link.roleId}/${android.net.Uri.encode(link.roleTitle)}")
                    }
                }
            )
        }

        if (featureEnabled("myRole.view")) composable(ROUTE_MY_ROLE) {
            var items by remember { mutableStateOf(listOf<MyRoleItem>()) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()

            suspend fun reloadMyRoles() {
                val saved = Prefs.getAllMyRoles(context)
                items = saved.mapNotNull { (taziehId, roleId) ->
                    val tazieh = db.taziehDao().getById(taziehId) ?: return@mapNotNull null
                    val role = try { db.roleDao().getById(roleId) } catch (e: Exception) { null } ?: return@mapNotNull null
                    MyRoleItem(
                        taziehId = taziehId,
                        taziehTitle = tazieh.title,
                        roleId = roleId,
                        roleTitle = role.title
                    )
                }
            }
            LaunchedEffect(Unit) { reloadMyRoles() }

            MyRoleScreen(
                items = items,
                onRead = { item ->
                    navController.navigate("sections/${item.roleId}/${item.roleTitle}")
                },
                onExportPdf = { item ->
                    if (!exportAllowed("pdf", "pdf.create", "pdf.save", "myRole", "myRole.pdf")) notifyExportDenied()
                    else scope.launch {
                        val sections = db.sectionDao().getByRole(item.roleId)
                        com.example.bookapp.data.exportRoleToPdf(context, item.roleTitle, sections)
                    }
                },
                onRemove = { item ->
                    Prefs.clearMyRole(context, item.taziehId)
                    scope.launch { reloadMyRoles() }
                },
                onBack = { navController.popBackStack() },
                readOnly = publicViewer,
                showPdf = featureEnabled("myRole.pdf") && featureEnabled("myRole") && featureEnabled("pdf") && featureEnabled("pdf.create") && featureEnabled("pdf.save"),
                canRead = featureEnabled("myRole.view"),
                canRemove = featureEnabled("myRole.remove")
            )
        }
}
