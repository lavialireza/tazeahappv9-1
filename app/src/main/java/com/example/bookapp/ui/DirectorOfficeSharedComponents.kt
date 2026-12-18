package com.example.bookapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bookapp.data.*


/**
 * تنها قاب اصلی صفحه دفتر معین‌البکاء در Admin و Viewer.
 * این کامپوننت مالک TopAppBar، ناحیه زبانه/عنوان تکمیلی و LazyColumn اصلی است؛
 * هیچ Flavorای Scaffold یا فهرست پیمایش مستقلی برای صفحه دفتر نمی‌سازد.
 * محتواهای اختصاصی هر Flavor فقط به‌صورت آیتم/رویداد به همین صفحه تزریق می‌شوند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectorOfficeSharedScreen(
    title: String,
    onBack: () -> Unit,
    listState: LazyListState,
    actions: @Composable RowScope.() -> Unit = {},
    topBarContent: @Composable ColumnScope.() -> Unit = {},
    listModifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                        }
                    },
                    actions = actions
                )
                topBarContent()
            }
        }
    ) { scaffoldPadding ->
        LazyColumn(
            state = listState,
            modifier = listModifier.fillMaxSize().padding(scaffoldPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}


/** کارت انتخاب دفتر، مشترک بین Admin و Viewer. */
@Composable
fun DirectorOfficeSelectablePlanCard(
    title: String,
    subtitle: String? = null,
    supportingText: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleBold: Boolean = false,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (titleBold) FontWeight.Bold else FontWeight.Normal
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                supportingText?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
            }
            trailingContent?.let { content -> Row(content = content) }
        }
    }
}

/**
 * داده و فرمان‌های نمایشی هر کارت نوبت. این مدل عمداً هیچ DAO، دیتابیس یا Flavorای را نمی‌شناسد.
 * Admin و Viewer فقط callbackهای مجاز خودشان را به این مدل می‌دهند.
 */
data class DirectorOfficeSharedTurnActions(
    val onShowHistory: (() -> Unit)? = null,
    val editable: Boolean = false,
    val participants: List<DirectorParticipantEntity>? = null,
    val segments: List<DirectorTextSegmentEntity>? = null,
    val stageCues: List<DirectorStageCueEntity>? = null,
    val containerColor: Color? = null,
    val contentColor: Color? = null,
    val inlineEditorText: String? = null,
    val onInlineEditorTextChange: ((String) -> Unit)? = null,
    val onSaveInlineEditor: (() -> Unit)? = null,
    val onSaveNumber: ((Int) -> Unit)? = null,
    val onMoveUp: (() -> Unit)? = null,
    val onMoveDown: (() -> Unit)? = null,
    val onEditTurn: (() -> Unit)? = null,
    val onAddDialogue: (() -> Unit)? = null,
    val onManageParticipants: (() -> Unit)? = null,
    val onDeleteTurn: (() -> Unit)? = null,
    val onEditSegment: ((DirectorTextSegmentEntity) -> Unit)? = null,
    val onDeleteSegment: ((DirectorTextSegmentEntity) -> Unit)? = null,
    val onEditCue: ((DirectorStageCueEntity) -> Unit)? = null,
    val onDeleteCue: ((DirectorStageCueEntity) -> Unit)? = null,
    val onAddCue: (() -> Unit)? = null,
    val collapseStageCues: Boolean = true,
    val extraContent: (@Composable () -> Unit)? = null,
    val afterCardContent: (@Composable () -> Unit)? = null
)


/** رنگ‌بندی مشترک کارت نوبت؛ در هر دو Flavor دقیقاً از یک قاعده استفاده می‌شود. */
data class DirectorOfficeTurnPalette(
    val containerColor: Color,
    val contentColor: Color
)

@Composable
fun directorOfficeTurnPalette(position: Int, darkMode: Boolean): DirectorOfficeTurnPalette {
    val isAlternate = position % 2 != 0
    return if (darkMode) {
        if (isAlternate) DirectorOfficeTurnPalette(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        ) else DirectorOfficeTurnPalette(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        if (isAlternate) DirectorOfficeTurnPalette(
            Color(0xFFE8F5E9),
            Color(0xFF1B4332)
        ) else DirectorOfficeTurnPalette(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * فهرست اصلی دفتر معین‌البکاء؛ تنها محل رندر نوبت‌ها در Admin و Viewer.
 * بخش‌های قبل از نوبت‌ها (مانند انتخاب مجلس، انتخاب دفتر یا ورود/ساخت محتوا) را هر Flavor
 * به‌صورت آیتم‌های بالادستی وارد می‌کند؛ خود جستجو، تیتر نوبت‌ها، کارت‌ها و ترتیب آن‌ها مشترک است.
 */
fun LazyListScope.directorOfficeSharedWorkspaceItems(
    workspace: DirectorOfficeWorkspaceState?,
    query: String,
    onQueryChange: (String) -> Unit,
    showSearchField: Boolean = true,
    searchLabel: String = "جستجو در شماره، نقش و متن دیالوگ",
    listTitle: String = "نوبت‌های دفتر",
    emptyMessage: String = "برای این دفتر هنوز نوبتی ثبت نشده است.",
    lineSpacing: Float = 1.4f,
    searchResultIndex: Int? = null,
    onPreviousSearchResult: (() -> Unit)? = null,
    onNextSearchResult: (() -> Unit)? = null,
    turnActions: @Composable (turn: DirectorTurnEntity, position: Int, total: Int) -> DirectorOfficeSharedTurnActions,
    afterWorkspace: (@Composable (globalCues: List<DirectorStageCueEntity>) -> Unit)? = null
) {
    if (workspace == null) return

    val turns = workspace.turns
    val visibleTurns = DirectorOfficeWorkspaceSearch.filterTurns(
        turns = turns,
        searchableTextByTurn = workspace.searchableTextByTurn,
        query = query
    )
    val cuesByTurn = workspace.stageCues.filter { it.turnId != null }.groupBy { it.turnId }

    // کادر جستجو در بالای فهرست قرار می‌گیرد تا مانند نسخه قبلی همیشه در دسترس باشد.
    if (showSearchField) {
        item(key = "director-shared-workspace-search") {
            ColumnSearchContent(
                query = query,
                onQueryChange = onQueryChange,
                searchLabel = searchLabel,
                resultIndex = searchResultIndex,
                resultCount = visibleTurns.size,
                onPrevious = onPreviousSearchResult,
                onNext = onNextSearchResult
            )
        }
    }

    item(key = "director-shared-workspace-title") {
        Text(
            text = "$listTitle (${turns.size})" + if (query.isNotBlank()) " • نتایج: ${visibleTurns.size}" else "",
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
            style = MaterialTheme.typography.titleMedium
        )
    }

    if (visibleTurns.isEmpty()) {
        item(key = "director-shared-workspace-empty") {
            Text(
                text = if (query.isBlank()) emptyMessage else "نتیجه‌ای برای عبارت جستجو‌شده پیدا نشد.",
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    items(visibleTurns, key = { "director-turn-${it.id}" }) { turn ->
        val position = turns.indexOfFirst { it.id == turn.id }
        val actions = turnActions(turn, position, turns.size)
        DirectorOfficeTurnCard(
            turn = turn,
            position = position,
            totalTurns = turns.size,
            lineSpacing = lineSpacing,
            participants = actions.participants ?: workspace.participantsByTurn[turn.id].orEmpty(),
            segments = actions.segments ?: workspace.textSegmentsByTurn[turn.id].orEmpty(),
            stageCues = actions.stageCues ?: cuesByTurn[turn.id].orEmpty(),
            editable = actions.editable,
            containerColor = actions.containerColor ?: MaterialTheme.colorScheme.surfaceVariant,
            contentColor = actions.contentColor ?: Color.Unspecified,
            inlineEditorText = actions.inlineEditorText,
            onInlineEditorTextChange = actions.onInlineEditorTextChange,
            onSaveInlineEditor = actions.onSaveInlineEditor,
            onSaveNumber = actions.onSaveNumber,
            onMoveUp = actions.onMoveUp,
            onMoveDown = actions.onMoveDown,
            onEditTurn = actions.onEditTurn,
            onAddDialogue = actions.onAddDialogue,
            onManageParticipants = actions.onManageParticipants,
            onDeleteTurn = actions.onDeleteTurn,
            onEditSegment = actions.onEditSegment,
            onDeleteSegment = actions.onDeleteSegment,
            onEditCue = actions.onEditCue,
            onDeleteCue = actions.onDeleteCue,
            onAddCue = actions.onAddCue,
            onShowHistory = actions.onShowHistory,
            collapseStageCues = actions.collapseStageCues,
            extraContent = actions.extraContent
        )
        actions.afterCardContent?.invoke()
    }

    afterWorkspace?.let { renderer ->
        val globalCues = workspace.stageCues.filter { it.turnId == null }
        if (globalCues.isNotEmpty()) {
            item(key = "director-shared-workspace-global-cues") { renderer(globalCues) }
        }
    }
}

@Composable
private fun ColumnSearchContent(
    query: String,
    onQueryChange: (String) -> Unit,
    searchLabel: String,
    resultIndex: Int?,
    resultCount: Int,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?
) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DirectorOfficeSearchField(
            value = query,
            onValueChange = onQueryChange,
            label = searchLabel,
            showSearchIcon = true
        )
        if (query.isNotBlank() && resultIndex != null && onPrevious != null && onNext != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    if (resultCount == 0) "۰ نتیجه" else "${toPersianOfficeDigits((resultIndex + 1).coerceAtMost(resultCount).toString())} از ${toPersianOfficeDigits(resultCount.toString())}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                androidx.compose.material3.TextButton(
                    enabled = resultCount > 0 && resultIndex > 0,
                    onClick = onPrevious
                ) { Text("نتیجه قبلی") }
                androidx.compose.material3.TextButton(
                    enabled = resultCount > 0 && resultIndex < resultCount - 1,
                    onClick = onNext
                ) { Text("نتیجه بعدی") }
            }
        }
    }
}




private fun toPersianOfficeDigits(value: String): String = value.map { ch ->
    if (ch in '0'..'9') ('۰'.code + (ch.code - '0'.code)).toChar() else ch
}.joinToString("")
