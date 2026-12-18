package com.example.bookapp.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.example.bookapp.data.*
import com.example.bookapp.ui.screens.*
import kotlinx.coroutines.launch

/**
 * Registers the library catalog, roles, index, and gallery destinations.
 * Access decisions are supplied by AppNavigation so the existing Viewer policy
 * remains the single source of truth.
 */
internal fun NavGraphBuilder.libraryNavigationRoutes(
    navController: NavHostController,
    context: Context,
    db: AppDatabase,
    publicViewer: Boolean,
    featureEnabled: (String) -> Boolean,
    exportAllowed: (String, String, String) -> Boolean,
    notifyExportDenied: () -> Unit
) {
    if (featureEnabled("read.view")) composable(ROUTE_FIELDS) {
        var fields by remember { mutableStateOf(emptyList<FieldCatalogItem>()) }
        LaunchedEffect(Unit) {
            val allFields = db.fieldDao().getAll()
            fields = allFields.map { field ->
                FieldCatalogItem(
                    id = field.id,
                    title = field.title,
                    taziehCount = db.taziehDao().getByField(field.id).size
                )
            }
        }
        FieldsScreen(
            items = fields,
            onOpen = { field -> navController.navigate("taziehs/${field.id}/${field.title}") },
            onBack = { navController.popBackStack() }
        )
    }

    if (featureEnabled("read.view")) composable(ROUTE_TAZIEHS) { backStackEntry ->
        val fieldId = backStackEntry.arguments?.getString("fieldId")?.toLongOrNull() ?: 0L
        var catalog by remember { mutableStateOf(emptyList<TaziehCatalogItem>()) }
        LaunchedEffect(fieldId) {
            val taziehs = db.taziehDao().getByField(fieldId)
            val fieldTitle = db.fieldDao().getAll().firstOrNull { it.id == fieldId }?.title ?: "زمینه"
            catalog = taziehs.map { t ->
                val roles = db.roleDao().getByTazieh(t.id)
                val hasAudio = roles.any { r -> db.sectionDao().getByRole(r.id).any { !it.audioUrl.isNullOrBlank() } }
                TaziehCatalogItem(t.id, fieldId, fieldTitle, t.title, t.author, roles.size, hasAudio)
            }
        }
        TaziehCatalogScreen(
            items = catalog,
            initialFieldId = fieldId,
            onOpen = { item -> navController.navigate("roles/${item.id}/${java.net.URLEncoder.encode(item.title, "UTF-8")}") },
            onOpenGallery = { item ->
                if (featureEnabled("gallery.view")) navController.navigate("tazieh_gallery/${item.id}")
            },
            onOpenDialogues = { item ->
                if (featureEnabled("dialogues.view")) {
                    navController.navigate("dialogues/${item.id}/${android.net.Uri.encode(item.title)}")
                }
            },
            showGallery = featureEnabled("gallery.view"),
            onBack = { navController.popBackStack() }
        )
    }

    if (featureEnabled("read.view")) composable(ROUTE_ROLES) { backStackEntry ->
        val taziehId = backStackEntry.arguments?.getString("taziehId")?.toLongOrNull() ?: 0L
        val taziehTitle = java.net.URLDecoder.decode(backStackEntry.arguments?.getString("taziehTitle") ?: "", "UTF-8")
        var roles by remember { mutableStateOf(listOf<com.example.bookapp.data.RoleEntity>()) }
        var myRoleId by remember { mutableStateOf<Long?>(null) }
        var roleItems by remember { mutableStateOf(listOf<ProfessionalRoleItem>()) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()

        suspend fun reloadRoles() {
            roles = db.roleDao().getByTazieh(taziehId)
            myRoleId = Prefs.getMyRole(context, taziehId)
            roleItems = roles.map { role ->
                val sections = db.sectionDao().getByRole(role.id)
                ProfessionalRoleItem(
                    id = role.id,
                    title = role.title,
                    sectionCount = sections.size,
                    firstVerse = sections.firstOrNull()?.content?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim() ?: "",
                    isMine = role.id == myRoleId
                )
            }
        }
        LaunchedEffect(taziehId) { reloadRoles() }

        ProfessionalRoleScreen(
            taziehTitle = taziehTitle,
            items = roleItems,
            onOpen = { item -> navController.navigate("sections/${item.id}/${item.title}") },
            onSetMine = { item ->
    if (featureEnabled("myRole.select")) {
    if (Prefs.getMyRole(context, taziehId) == item.id) {
        // اگر همین نقش قبلاً انتخاب شده، انتخاب را لغو کن
        Prefs.clearMyRole(context, taziehId)
    } else {
        // در غیر این صورت نقش جدید را ثبت کن
        Prefs.setMyRole(context, taziehId, item.id)
    }

    myRoleId = Prefs.getMyRole(context, taziehId)
    scope.launch {
        reloadRoles()
    }
    }
},
            onCompare = { navController.navigate("compare/$taziehId") },
            onOpenGallery = { if (featureEnabled("gallery.view")) navController.navigate("tazieh_gallery/$taziehId") },
            showGallery = featureEnabled("gallery.view"),
            onBack = { navController.popBackStack() },
            readOnly = publicViewer,
            showCompare = featureEnabled("compare.view"),
            canSelectMine = featureEnabled("myRole.select"),
            // Entry is always visible in the Viewer roles page. Actual operations
            // remain guarded by signed Viewer permissions inside the feature.
            showDirectorOffice = true,
            onOpenDirectorOffice = {
                if (publicViewer) navController.navigate("viewer_director_office/$taziehId")
                else navController.navigate("director_office/$taziehId")
            }
        )
    }

    if (featureEnabled("read.view")) composable(ROUTE_TAZIEH_INDEX) { backStackEntry ->
        val taziehId = backStackEntry.arguments?.getString("taziehId")?.toLongOrNull() ?: 0L
        val taziehTitle = backStackEntry.arguments?.getString("taziehTitle") ?: ""
        var indexItems by remember { mutableStateOf(listOf<TaziehIndexItem>()) }
        var taziehAuthor by remember { mutableStateOf<String?>(null) }
        var taziehAuthorEmail by remember { mutableStateOf<String?>(null) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()

        suspend fun reloadIndex() {
            val roles = db.roleDao().getByTazieh(taziehId)
            indexItems = roles.map { role ->
                val firstSection = db.sectionDao().getByRole(role.id).firstOrNull()
                val firstVerse = firstSection?.content
                    ?.lineSequence()
                    ?.firstOrNull { it.isNotBlank() }
                    ?.trim() ?: ""
                TaziehIndexItem(roleId = role.id, roleTitle = role.title, firstVerse = firstVerse)
            }
            val tazieh = db.taziehDao().getById(taziehId)
            taziehAuthor = tazieh?.author
            taziehAuthorEmail = tazieh?.authorEmail
        }
        LaunchedEffect(taziehId) { reloadIndex() }

        TaziehIndexScreen(
            taziehTitle = taziehTitle,
            author = taziehAuthor,
            authorEmail = taziehAuthorEmail,
            items = indexItems,
            onItemClick = { item -> navController.navigate("text_pager/${item.roleId}/0") },
            onExportPdf = {
                if (!exportAllowed("pdf", "pdf.create", "pdf.save")) notifyExportDenied()
                else scope.launch {
                    val roles = db.roleDao().getByTazieh(taziehId)
                    val rolesWithSections = roles.map { role ->
                        role.title to db.sectionDao().getByRole(role.id)
                    }
                    com.example.bookapp.data.exportTaziehToPdf(context, taziehTitle, rolesWithSections)
                }
            },
            onOpenGallery = { if (featureEnabled("gallery.view")) navController.navigate("tazieh_gallery/$taziehId") },
            showGallery = featureEnabled("gallery.view"),
            showPdf = featureEnabled("pdf") && featureEnabled("pdf.create") && featureEnabled("pdf.save"),
            onRename = { item, newTitle ->
                scope.launch {
                    db.roleDao().updateTitle(item.roleId, newTitle)
                    reloadIndex()
                }
            },
            onMove = { index, direction ->
                scope.launch {
                    val sorted = sortTaziehIndexItems(indexItems)
                    val targetIndex = index + direction
                    if (targetIndex in sorted.indices) {
                        val roleA = db.roleDao().getById(sorted[index].roleId)
                        val roleB = db.roleDao().getById(sorted[targetIndex].roleId)
                        db.roleDao().updateOrderIndex(roleA.id, roleB.orderIndex)
                        db.roleDao().updateOrderIndex(roleB.id, roleA.orderIndex)
                        reloadIndex()
                    }
                }
            },
            onBack = { navController.popBackStack() }
        )
    }

    if (featureEnabled("gallery.view")) composable(ROUTE_TAZIEH_GALLERY) { backStackEntry ->
        val taziehId = backStackEntry.arguments?.getString("taziehId")?.toLongOrNull() ?: 0L
        var taziehTitle by remember { mutableStateOf("تعزیه") }
        var images by remember { mutableStateOf(listOf<TaziehImageItem>()) }
        var galleryError by remember { mutableStateOf<String?>(null) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()

        suspend fun reloadImages() {
            images = db.taziehImageDao().getByTazieh(taziehId).map {
                TaziehImageItem(it.id, it.filePath, it.caption)
            }
        }
        LaunchedEffect(taziehId) {
            taziehTitle = db.taziehDao().getById(taziehId)?.title.orEmpty().ifBlank { "تعزیه" }
            reloadImages()
        }

        TaziehGalleryScreen(
            taziehTitle = taziehTitle,
            images = images,
            onAddImage = { uri ->
                scope.launch {
                    galleryError = null
                    runCatching {
                        ViewerContentWriteGuard.check()
                        check(db.taziehDao().getById(taziehId) != null) { "تعزیه انتخاب‌شده پیدا نشد." }
                        val path = com.example.bookapp.data.copyImageToAppStorage(context, uri)
                            ?: error("تصویر از گالری گوشی خوانده نشد یا در حافظه برنامه ذخیره نشد.")
                        val id = db.taziehImageDao().insert(
                            com.example.bookapp.data.TaziehImageEntity(taziehId = taziehId, filePath = path)
                        )
                        check(id > 0L) { "ثبت تصویر در پایگاه داده انجام نشد." }
                        reloadImages()
                    }.onFailure { e ->
                        galleryError = e.message ?: "افزودن تصویر ناموفق بود."
                        android.util.Log.e("TaziehGallery", "افزودن تصویر ناموفق بود", e)
                    }
                }
            },
            onDeleteImage = { image ->
                if ((!publicViewer && featureEnabled("gallery.delete"))) scope.launch {
                    runCatching {
                        ViewerContentWriteGuard.check()
                        db.taziehImageDao().delete(image.id)
                        com.example.bookapp.data.deleteImageFromAppStorage(image.filePath)
                        reloadImages()
                    }.onFailure { e ->
                        galleryError = e.message ?: "حذف تصویر ناموفق بود."
                    }
                }
            },
            onUpdateCaption = { image, caption ->
                if ((!publicViewer && featureEnabled("gallery.edit"))) scope.launch {
                    runCatching {
                        ViewerContentWriteGuard.check()
                        db.taziehImageDao().updateCaption(image.id, caption)
                        reloadImages()
                    }.onFailure { e ->
                        galleryError = e.message ?: "ویرایش توضیح تصویر ناموفق بود."
                    }
                }
            },
            readOnly = publicViewer,
            canAddImage = (!publicViewer && featureEnabled("gallery.add")),
            canDeleteImage = (!publicViewer && featureEnabled("gallery.delete")),
            canEditCaption = (!publicViewer && featureEnabled("gallery.edit")),
            canLargePreview = featureEnabled("gallery.largePreview"),
            errorMessage = galleryError,
            onBack = { navController.popBackStack() }
        )
    }


}
