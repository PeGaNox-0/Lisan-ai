package com.example.feature.dictionary

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.dictionary.TerminologyCategory
import com.example.core.dictionary.TerminologyEntry
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ArabicSansFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel,
    contentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val savedMsg = stringResource(R.string.dictionary_saved_msg)
    val deletedMsg = stringResource(R.string.dictionary_deleted_msg)

    fun showMessage(msg: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.dictionary_screen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val json = viewModel.exportGlossaryJson()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, null))
                        },
                        modifier = Modifier.testTag("dictionary_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = stringResource(R.string.cd_export_json),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.dictionary_search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .testTag("dictionary_search_input")
                )
            }

            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedDomain == null,
                            onClick = { viewModel.selectDomain(null) },
                            label = { Text(stringResource(R.string.dictionary_filter_all)) },
                            modifier = Modifier.testTag("dict_filter_all")
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.selectedDomain == TranslationDomain.RELIGIOUS,
                            onClick = { viewModel.selectDomain(TranslationDomain.RELIGIOUS) },
                            label = { Text(stringResource(R.string.domain_religious_short)) },
                            modifier = Modifier.testTag("dict_filter_religious")
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.selectedDomain == TranslationDomain.NEWS,
                            onClick = { viewModel.selectDomain(TranslationDomain.NEWS) },
                            label = { Text(stringResource(R.string.domain_news_short)) },
                            modifier = Modifier.testTag("dict_filter_news")
                        )
                    }
                }
            }

            if (state.entries.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Book,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.dictionary_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.dictionary_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(state.entries, key = { it.id }) { entry ->
                    DictionaryEntryCard(
                        entry = entry,
                        onEdit = { viewModel.openEditEditor(entry) },
                        onDelete = { viewModel.deleteCustomTerm(entry.id) { showMessage(deletedMsg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = viewModel::openAddEditor,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("dictionary_add_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.dictionary_add_term)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        )
    }

    if (state.showEditor) {
        GlossaryEditorBottomSheet(
            editingEntry = state.editingEntry,
            errorCode = state.editorError,
            onSave = { term, translation, def, src, tgt, domain, cat ->
                viewModel.saveCustomTerm(
                    originalTerm = term,
                    preferredTranslation = translation,
                    definition = def,
                    sourceLanguage = src,
                    targetLanguage = tgt,
                    domain = domain,
                    category = cat,
                    onSaved = { showMessage(savedMsg) }
                )
            },
            onDismiss = viewModel::dismissEditor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryEntryCard(
    entry: TerminologyEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        strong = entry.isUserCustom,
        accentBorder = when (entry.domain) {
            TranslationDomain.RELIGIOUS -> MaterialTheme.colorScheme.tertiary
            TranslationDomain.NEWS -> MaterialTheme.colorScheme.secondary
            TranslationDomain.GENERAL -> MaterialTheme.colorScheme.primary
        }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.originalTerm,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = if (entry.sourceLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.titleMedium.fontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "→ ${entry.preferredTranslation}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFamily = if (entry.targetLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.bodyMedium.fontFamily
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (entry.isUserCustom) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_term_${entry.id}")) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.cd_edit_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_term_${entry.id}")) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(label = entry.direction.label)
                StatusBadge(
                    label = entry.category.name,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.isUserCustom) {
                    StatusBadge(
                        label = stringResource(R.string.dictionary_custom_badge),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            if (entry.definition.isNotBlank()) {
                Text(
                    text = entry.definition,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GlossaryEditorBottomSheet(
    editingEntry: TerminologyEntry?,
    errorCode: String?,
    onSave: (
        originalTerm: String,
        preferredTranslation: String,
        definition: String,
        source: SupportedLanguage,
        target: SupportedLanguage,
        domain: TranslationDomain,
        category: TerminologyCategory
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var term by remember(editingEntry) { mutableStateOf(editingEntry?.originalTerm.orEmpty()) }
    var translation by remember(editingEntry) { mutableStateOf(editingEntry?.preferredTranslation.orEmpty()) }
    var definition by remember(editingEntry) { mutableStateOf(editingEntry?.definition.orEmpty()) }
    var source by remember(editingEntry) { mutableStateOf(editingEntry?.sourceLanguage ?: SupportedLanguage.ARABIC) }
    var target by remember(editingEntry) { mutableStateOf(editingEntry?.targetLanguage ?: SupportedLanguage.TURKISH) }
    var domain by remember(editingEntry) { mutableStateOf(editingEntry?.domain ?: TranslationDomain.RELIGIOUS) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(
                    if (editingEntry == null) R.string.dictionary_add_term else R.string.dictionary_edit_term
                ),
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = term,
                onValueChange = { term = it },
                label = { Text(stringResource(R.string.dictionary_term_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_term_input")
            )
            OutlinedTextField(
                value = translation,
                onValueChange = { translation = it },
                label = { Text(stringResource(R.string.dictionary_translation_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_translation_input")
            )
            OutlinedTextField(
                value = definition,
                onValueChange = { definition = it },
                label = { Text(stringResource(R.string.dictionary_definition_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_definition_input")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportedLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = source == lang,
                        onClick = {
                            if (lang == target) target = source
                            source = lang
                        },
                        label = { Text("Src: ${lang.code.uppercase()}") }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportedLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = target == lang,
                        onClick = {
                            if (lang == source) source = target
                            target = lang
                        },
                        label = { Text("Tgt: ${lang.code.uppercase()}") }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TranslationDomain.RELIGIOUS, TranslationDomain.NEWS, TranslationDomain.GENERAL).forEach { dom ->
                    FilterChip(
                        selected = domain == dom,
                        onClick = { domain = dom },
                        label = { Text(dom.id.replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            if (errorCode == "DUPLICATE") {
                Text(
                    text = stringResource(R.string.dictionary_dup_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val category = when (domain) {
                        TranslationDomain.RELIGIOUS -> TerminologyCategory.FIQH
                        TranslationDomain.NEWS -> TerminologyCategory.POLITICS
                        TranslationDomain.GENERAL -> TerminologyCategory.GENERAL_LINGUISTIC
                    }
                    onSave(term, translation, definition, source, target, domain, category)
                },
                enabled = term.isNotBlank() && translation.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("glossary_save_button")
            ) {
                Text(stringResource(R.string.dictionary_save_button))
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
