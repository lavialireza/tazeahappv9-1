package com.example.bookapp.ui

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.example.bookapp.data.AppDatabase
import com.example.bookapp.data.FieldEntity
import com.example.bookapp.data.NoteEntity
import com.example.bookapp.data.SectionEntity
import com.example.bookapp.ui.screens.*
import kotlinx.coroutines.launch

internal fun NavGraphBuilder.rehearsalNavigationRoutes(
    context: Context,
    navController: NavHostController,
    db: AppDatabase,
    featureEnabled: (String) -> Boolean
) {
    if (featureEnabled("training.rehearse")) composable(ROUTE_REHEARSAL_HOME) {
        RehearsalModeScreen(
            onIndividual = { navController.navigate("rehearsal_setup/individual") },
            onMultiRole = { navController.navigate("rehearsal_setup/multi") },
            onBack = { navController.popBackStack() }
        )
    }

    if (featureEnabled("training.rehearse")) composable(ROUTE_REHEARSAL_SETUP) { backStackEntry ->
        val isMultiRoleMode = backStackEntry.arguments?.getString("mode") == "multi"
        var rehearsalFields by remember { mutableStateOf(listOf<FieldEntity>()) }
        var rehearsalTaziehs by remember { mutableStateOf(listOf<RehearsalTaziehOption>()) }
        var selectedRehearsalFieldId by remember { mutableStateOf<Long?>(null) }
        var selectedRehearsalTaziehId by remember { mutableStateOf<Long?>(null) }
        var rehearsalRoles by remember { mutableStateOf(listOf<RehearsalRoleOption>()) }
        var rehearsalRolesLoading by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            rehearsalFields = db.fieldDao().getAll()
            rehearsalTaziehs = db.taziehDao().getAll().map { tazieh ->
                RehearsalTaziehOption(
                    id = tazieh.id,
                    fieldId = tazieh.fieldId,
                    title = tazieh.title
                )
            }
        }

        LaunchedEffect(selectedRehearsalTaziehId) {
            val taziehId = selectedRehearsalTaziehId
            if (taziehId == null) {
                rehearsalRoles = emptyList()
                rehearsalRolesLoading = false
            } else {
                rehearsalRolesLoading = true
                rehearsalRoles = emptyList()
                val roleEntities = db.roleDao().getByTazieh(taziehId)
                val loadedRoleOptions = mutableListOf<RehearsalRoleOption>()
                for (role in roleEntities) {
                    val roleSections = db.sectionDao().getByRole(role.id)
                    loadedRoleOptions.add(RehearsalRoleOption(role, roleSections))
                }
                rehearsalRoles = loadedRoleOptions
                rehearsalRolesLoading = false
            }
        }

        RehearsalSetupScreen(
            fields = rehearsalFields,
            taziehs = rehearsalTaziehs,
            selectedFieldId = selectedRehearsalFieldId,
            selectedTaziehId = selectedRehearsalTaziehId,
            roles = rehearsalRoles,
            rolesLoading = rehearsalRolesLoading,
            isMultiRoleMode = isMultiRoleMode,
            onFieldSelected = { fieldId ->
                selectedRehearsalFieldId = fieldId
                selectedRehearsalTaziehId = null
            },
            onTaziehSelected = { selectedRehearsalTaziehId = it },
            onBack = { navController.popBackStack() },
            onStart = { taziehId, primaryRoleId, primaryRoleTitle, sectionIds, multiRole ->
                navController.currentBackStackEntry?.savedStateHandle?.set(
                    "rehearsal_selected_section_ids",
                    sectionIds.toLongArray()
                )
                if (multiRole) {
                    navController.navigate(
                        "rehearsal_multi/$taziehId/$primaryRoleId/${android.net.Uri.encode(primaryRoleTitle)}"
                    )
                } else {
                    navController.navigate(
                        "rehearsal/$primaryRoleId/${android.net.Uri.encode(primaryRoleTitle)}"
                    )
                }
            }
        )
    }

    if (featureEnabled("training.rehearse")) composable(ROUTE_REHEARSAL) { backStackEntry ->
        val roleId = backStackEntry.arguments?.getString("roleId")?.toLongOrNull() ?: 0L
        val roleTitle = backStackEntry.arguments?.getString("roleTitle") ?: ""
        val selectedIds = navController.previousBackStackEntry?.savedStateHandle?.get<LongArray>("rehearsal_selected_section_ids")?.toSet()
        var sections by remember { mutableStateOf(listOf<SectionEntity>()) }
        LaunchedEffect(roleId, selectedIds) {
            val all = db.sectionDao().getByRole(roleId)
            sections = if (selectedIds.isNullOrEmpty()) all else all.filter { it.id in selectedIds }
        }
        val rehearsalScope = androidx.compose.runtime.rememberCoroutineScope()
        RehearsalScreen(
            roleTitle = roleTitle,
            sections = sections,
            onBack = { navController.popBackStack() },
            canPlayAudio = featureEnabled("audio.play"),
            canAddPracticeNote = featureEnabled("notes.view") && featureEnabled("notes.add"),
            onAddPracticeNote = { section, title, content ->
                rehearsalScope.launch {
                    try {
                        db.noteDao().insert(
                            NoteEntity(title = title, content = content, sectionUid = section.uid)
                        )
                        android.widget.Toast.makeText(context, "یادداشت در دفتر یادداشت ذخیره شد.", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "ذخیره یادداشت انجام نشد.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (featureEnabled("training.rehearse")) composable(ROUTE_REHEARSAL_MULTI) { backStackEntry ->
        val taziehId = backStackEntry.arguments?.getString("taziehId")?.toLongOrNull() ?: 0L
        val ownRoleId = backStackEntry.arguments?.getString("ownRoleId")?.toLongOrNull() ?: 0L
        val ownRoleTitle = backStackEntry.arguments?.getString("ownRoleTitle") ?: ""
        val selectedIds = navController.previousBackStackEntry?.savedStateHandle?.get<LongArray>("rehearsal_selected_section_ids")?.toList().orEmpty()
        var taziehTitle by remember { mutableStateOf("") }
        var orderingDescription by remember { mutableStateOf("ترتیب انتخاب‌شده توسط شما؛ ترتیب اصلی مستند نیست") }
        var turns by remember { mutableStateOf(listOf<RehearsalTurnItem>()) }
        LaunchedEffect(taziehId, ownRoleId, selectedIds) {
            taziehTitle = db.taziehDao().getById(taziehId)?.title.orEmpty()
            val selectedSections = mutableListOf<SectionEntity>()
            for (sectionId in selectedIds) {
                try {
                    selectedSections.add(db.sectionDao().getById(sectionId))
                } catch (_: Exception) {
                    // بخش حذف‌شده یا در دسترس‌نبودن آن از فهرست تمرین کنار گذاشته می‌شود.
                }
            }
            val roleTitles = mutableMapOf<Long, String>()
            for (roleId in selectedSections.map { it.roleId }.distinct()) {
                roleTitles[roleId] = db.roleDao().getById(roleId).title
            }
            val selectedSet = selectedSections.map { it.id }.toSet()
            val dialogues = db.dialogueDao().getByTazieh(taziehId)
            val dialogueCandidates = mutableListOf<Pair<List<com.example.bookapp.data.DialogueTurnEntity>, Map<Long, com.example.bookapp.data.DialogueTurnMetadataEntity>>>()
            for (dialogue in dialogues) {
                val dialogueTurns = db.dialogueTurnDao().getByDialogue(dialogue.id)
                val matched = dialogueTurns.filter { it.sectionId in selectedSet }
                val metadata = db.dialogueTurnMetadataDao().getByDialogue(dialogue.id).associateBy { it.turnId }
                dialogueCandidates.add(Pair(matched, metadata))
            }
            val candidates = dialogueCandidates.maxByOrNull { candidate ->
                candidate.first.map { it.sectionId }.distinct().size
            }

            val byId = selectedSections.associateBy { it.id }
            val candidateMatchedIds = candidates?.first?.map { it.sectionId }?.toSet().orEmpty()
            val hasCompleteDialogueMatch = selectedSet.isNotEmpty() && candidateMatchedIds.containsAll(selectedSet)

            val orderedSections: List<SectionEntity> = if (candidates != null && hasCompleteDialogueMatch) {
                val matchedTurns = candidates.first
                val metadata = candidates.second
                val allSourceVerified = matchedTurns.isNotEmpty() && matchedTurns.all { turn ->
                    val item = metadata[turn.id]
                    item != null && item.sourceSequenceIndex != null &&
                        (item.sourceSequenceStatus == com.example.bookapp.data.DialogueTurnMetadataEntity.SOURCE_DOCUMENTED ||
                         item.sourceSequenceStatus == com.example.bookapp.data.DialogueTurnMetadataEntity.SOURCE_DIRECTOR_CONFIRMED)
                }
                val orderedMatchedTurns = when {
                    allSourceVerified -> {
                        orderingDescription = "ترتیب مستند منبع"
                        matchedTurns.sortedBy { metadata[it.id]?.sourceSequenceIndex }
                    }
                    matchedTurns.isNotEmpty() && matchedTurns.all { metadata.containsKey(it.id) } -> {
                        orderingDescription = "ترتیب تمرین تنظیم‌شده؛ لزوماً ترتیب اصلی اجرا نیست"
                        matchedTurns.sortedWith(
                            compareBy<com.example.bookapp.data.DialogueTurnEntity> {
                                metadata[it.id]?.rehearsalOrderIndex ?: Int.MAX_VALUE
                            }.thenBy { it.orderIndex }
                        )
                    }
                    else -> {
                        orderingDescription = "ترتیب ثبت‌شده در گفت‌وگو؛ ترتیب تاریخی/منبعی تأیید نشده"
                        matchedTurns.sortedBy { it.orderIndex }
                    }
                }
                // تکرار یک بخش در چند نوبت مکالمه حفظ می‌شود؛ آن را با distinct حذف نمی‌کنیم.
                orderedMatchedTurns.mapNotNull { byId[it.sectionId] }
            } else {
                orderingDescription = "ترتیب انتخاب‌شده توسط شما؛ ترتیب اصلی مستند نیست"
                selectedIds.mapNotNull { byId[it] }
            }

            turns = orderedSections.map { section ->
                RehearsalTurnItem(
                    section = section,
                    roleTitle = roleTitles[section.roleId].orEmpty(),
                    isOwnRole = section.roleId == ownRoleId,
                    orderLabel = orderingDescription
                )
            }

        }
        val rehearsalScope = androidx.compose.runtime.rememberCoroutineScope()
        MultiRoleRehearsalScreen(
            taziehTitle = taziehTitle,
            ownRoleId = ownRoleId,
            ownRoleTitle = ownRoleTitle,
            turns = turns,
            onBack = { navController.popBackStack() },
            canPlayAudio = featureEnabled("audio.play"),
            canAddPracticeNote = featureEnabled("notes.view") && featureEnabled("notes.add"),
            onAddPracticeNote = { section, title, content ->
                rehearsalScope.launch {
                    try {
                        db.noteDao().insert(
                            NoteEntity(title = title, content = content, sectionUid = section.uid)
                        )
                        android.widget.Toast.makeText(context, "یادداشت در دفتر یادداشت ذخیره شد.", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "ذخیره یادداشت انجام نشد.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }


}
