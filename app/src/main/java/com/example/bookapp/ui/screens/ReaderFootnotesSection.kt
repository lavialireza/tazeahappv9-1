package com.example.bookapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bookapp.data.FootnoteEntity
import com.example.bookapp.data.GlossaryOccurrence
import kotlinx.coroutines.launch

/**
 * پاورقی: توضیح واژه‌ها/عبارت‌های یک بخش (معنی لغت، توضیح مختصر، منبع و ...).
 * کاملاً توسط خود کاربر نوشته، ذخیره و ویرایش می‌شود؛ چیزی از پیش تولید نمی‌شود.
 */
private fun normalizeDictionaryTerm(value: String): String = value
    .trim()
    .replace('ي', 'ی')
    .replace('ك', 'ک')
    .replace('ۀ', 'ه')
    .replace('ة', 'ه')
    .replace(Regex("\\s+"), " ")


@Composable
internal fun ReaderFootnotesSection(
    footnotes: List<FootnoteEntity>,
    glossaryOccurrences: List<GlossaryOccurrence> = emptyList(),
    onAdd: suspend (term: String, explanation: String) -> Result<Unit>,
    onEdit: (FootnoteEntity, term: String, explanation: String) -> Unit,
    onDelete: (FootnoteEntity) -> Unit,
    canAddFootnote: Boolean = true,
    canEditFootnote: Boolean = true,
    canDeleteFootnote: Boolean = true,
    onJumpToText: (FootnoteEntity) -> Unit = {},
    onJumpToGlossary: (GlossaryOccurrence) -> Unit = {},
    saveError: String? = null
) {
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FootnoteEntity?>(null) }
    var saving by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val footnoteScope = rememberCoroutineScope()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text("پاورقی", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (canAddFootnote) TextButton(onClick = { editing = null; showDialog = true }) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("افزودن پاورقی")
        }
    }

    val uniqueGlossaryTerms = glossaryOccurrences.distinctBy { it.termUid }
    if (footnotes.isNotEmpty() || uniqueGlossaryTerms.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("جستجوی پاورقی") },
            placeholder = { Text("جستجو در واژه و توضیح...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "جستجو") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
    }

    val normalizedSearch = normalizeDictionaryTerm(searchQuery)
    val visibleFootnotes = if (normalizedSearch.isBlank()) footnotes else footnotes.filter {
        normalizeDictionaryTerm(it.term).contains(normalizedSearch) ||
            normalizeDictionaryTerm(it.explanation).contains(normalizedSearch)
    }

    if (footnotes.isEmpty() && uniqueGlossaryTerms.isEmpty()) {
        Text(
            "هنوز پاورقی یا واژه پیوندخورده‌ای برای این بخش ثبت نشده است.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else if (visibleFootnotes.isEmpty() && uniqueGlossaryTerms.none { term ->
            normalizeDictionaryTerm(term.headword).contains(normalizedSearch) ||
                term.verifiedMeanings.any { normalizeDictionaryTerm(it).contains(normalizedSearch) } ||
                term.sources.any { normalizeDictionaryTerm(it).contains(normalizedSearch) }
        } && normalizedSearch.isNotBlank()) {
        Text(
            "برای «$searchQuery» پاورقی‌ای پیدا نشد.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            "${visibleFootnotes.size + uniqueGlossaryTerms.count { term -> normalizedSearch.isBlank() || normalizeDictionaryTerm(term.headword).contains(normalizedSearch) || term.verifiedMeanings.any { normalizeDictionaryTerm(it).contains(normalizedSearch) } || term.sources.any { normalizeDictionaryTerm(it).contains(normalizedSearch) } }} مورد${if (normalizedSearch.isNotBlank()) " پیدا شد" else ""}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        visibleFootnotes.forEach { fn ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.Top
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("واژه", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(2.dp))
                                Text(fn.term, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("توضیح", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.height(2.dp))
                                Text(fn.explanation, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (canEditFootnote) IconButton(onClick = { editing = fn; showDialog = true }) {
                        Icon(Icons.Filled.Label, contentDescription = "ویرایش پاورقی")
                    }
                    Column {
                        IconButton(onClick = { onJumpToText(fn) }) {
                            Icon(Icons.Filled.Search, contentDescription = "رفتن به واژه در متن")
                        }
                        if (canDeleteFootnote) IconButton(onClick = { onDelete(fn) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف پاورقی")
                        }
                    }
                }
            }
        }
    }

    val visibleGlossaryTerms = uniqueGlossaryTerms.filter { term ->
        normalizedSearch.isBlank() ||
            normalizeDictionaryTerm(term.headword).contains(normalizedSearch) ||
            term.verifiedMeanings.any { normalizeDictionaryTerm(it).contains(normalizedSearch) } ||
            term.sources.any { normalizeDictionaryTerm(it).contains(normalizedSearch) }
    }
    if (visibleGlossaryTerms.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("واژه‌های پیوندخورده از واژه‌نامه", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("${visibleGlossaryTerms.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "این موارد از معنی‌های تأییدشده واژه‌نامه و متناسب با همین بخش نمایش داده می‌شوند.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        visibleGlossaryTerms.forEach { term ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onJumpToGlossary(term) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(term.headword, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    term.verifiedMeanings.forEachIndexed { index, meaning ->
                        Text("${index + 1}. $meaning", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (term.sources.isNotEmpty()) {
                        Text("منابع: ${term.sources.joinToString("، ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (term.witnesses.isNotEmpty()) {
                        Text("شاهد کاربرد: ${term.witnesses.joinToString("؛ ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (saveError != null) {
        Spacer(Modifier.height(6.dp))
        Text(saveError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }

    if (showDialog) {
        var term by remember { mutableStateOf(editing?.term ?: "") }
        var explanation by remember { mutableStateOf(editing?.explanation ?: "") }
        var validationError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing == null) "افزودن پاورقی" else "ویرایش پاورقی") },
            text = {
                Column {
                    OutlinedTextField(
                        value = term,
                        onValueChange = { term = it; validationError = null },
                        label = { Text("واژه یا عبارت") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = explanation,
                        onValueChange = { explanation = it; validationError = null },
                        label = { Text("توضیح (معنی، منبع، نکته و ...)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (validationError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !saving, onClick = {
                    if (term.isBlank()) {
                        validationError = "واژه یا عبارت را وارد کنید."
                    } else if (explanation.isBlank()) {
                        validationError = "توضیح پاورقی را وارد کنید."
                    } else {
                        val current = editing
                        if (current == null) {
                            if (saving) return@TextButton
                            saving = true
                            footnoteScope.launch {
                                val result = runCatching { onAdd(term.trim(), explanation.trim()) }.getOrElse { Result.failure(it) }
                                saving = false
                                result.onSuccess {
                                    showDialog = false
                                }.onFailure {
                                    validationError = "ذخیره پاورقی انجام نشد: ${it.message ?: "خطای نامشخص"}"
                                }
                            }
                        } else if (!canEditFootnote) {
                            validationError = "ویرایش پاورقی در سیاست دسترسی فعلی غیرفعال است."
                        } else {
                            onEdit(current, term.trim(), explanation.trim())
                            showDialog = false
                        }
                    }
                }) { Text(if (saving) "در حال ذخیره…" else "ذخیره") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showDialog = false }) { Text("انصراف") }
            }
        )
    }
}
