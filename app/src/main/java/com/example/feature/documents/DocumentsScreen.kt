package com.example.feature.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.database.DocumentEntity
import com.example.core.documents.DocumentFormat
import com.example.core.documents.DocumentStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.ui.components.DomainModeSelector
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguagePairBar
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.components.StatusBadge

private enum class DocPickerTarget { NONE, SOURCE, TARGET }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentsScreen(
    viewModel: DocumentsViewModel,
    onOpenModels: () -> Unit,
    contentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pickerTarget by rememberSaveable { mutableStateOf(DocPickerTarget.NONE) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importDocument(uri)
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importDocument(uri)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val pending = state.pendingExportDoc
        if (uri != null && pending != null) {
            viewModel.exportToUri(pending, uri)
        } else {
            viewModel.clearPendingExport()
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    LaunchedEffect(state.pendingExportDoc) {
        val pending = state.pendingExportDoc ?: return@LaunchedEffect
        val baseName = pending.fileName.substringBeforeLast('.').ifBlank { "lisan_translation" }
        exportLauncher.launch("${baseName}_translated.txt")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.documents_screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.documents_screen_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    strong = true
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LanguagePairBar(
                            source = state.sourceLanguage,
                            target = state.targetLanguage,
                            onSourceClick = { pickerTarget = DocPickerTarget.SOURCE },
                            onTargetClick = { pickerTarget = DocPickerTarget.TARGET },
                            onSwapClick = { viewModel.swapLanguages() }
                        )
                        DomainModeSelector(
                            selectedDomain = state.domain,
                            onDomainSelected = { viewModel.setDomain(it) }
                        )
                        FilterChip(
                            selected = state.preserveQuotations,
                            onClick = { viewModel.togglePreserveQuotations() },
                            label = { Text(stringResource(R.string.preserve_quotations_label)) },
                            modifier = Modifier.testTag("documents_preserve_quotes_chip")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    openDocumentLauncher.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                            "text/plain",
                                            "text/markdown"
                                        )
                                    )
                                },
                                enabled = !state.isImporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("documents_import_file_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (state.isImporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.documents_import_file))
                            }
                            OutlinedButton(
                                onClick = {
                                    pickImageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !state.isImporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("documents_scan_image_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DocumentScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.documents_scan_image))
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.documents_ocr_notice_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.documents_ocr_notice_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!state.isEngineReady) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .testTag("documents_engine_notice_card"),
                        accentBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                        onClick = onOpenModels
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.documents_model_notice_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.documents_model_notice_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.documents_library_title, state.documents.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                )
            }

            if (state.documents.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = stringResource(R.string.documents_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.documents_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.documents, key = { it.id }) { doc ->
                    DocumentQueueCard(
                        doc = doc,
                        isActive = state.activeJobDocId == doc.id,
                        onPreview = { viewModel.openPreview(doc) },
                        onRunOcr = { viewModel.runLocalOcr(doc) },
                        onTranslate = { viewModel.startOrResumeTranslation(doc) },
                        onCancel = { viewModel.cancelActiveTranslation() },
                        onExport = { viewModel.prepareExport(doc) },
                        onDelete = { viewModel.deleteDocument(doc) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    state.preview?.let { preview ->
        DocumentPreviewSheet(
            preview = preview,
            onExportClick = { viewModel.prepareExport(preview.entity) },
            onDismiss = { viewModel.dismissPreview() }
        )
    }

    when (pickerTarget) {
        DocPickerTarget.SOURCE -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_source_title),
            selectedLanguage = state.sourceLanguage,
            onLanguageSelected = {
                viewModel.setSourceLanguage(it)
                pickerTarget = DocPickerTarget.NONE
            },
            onDismiss = { pickerTarget = DocPickerTarget.NONE }
        )

        DocPickerTarget.TARGET -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_target_title),
            selectedLanguage = state.targetLanguage,
            onLanguageSelected = {
                viewModel.setTargetLanguage(it)
                pickerTarget = DocPickerTarget.NONE
            },
            onDismiss = { pickerTarget = DocPickerTarget.NONE }
        )

        DocPickerTarget.NONE -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentQueueCard(
    doc: DocumentEntity,
    isActive: Boolean,
    onPreview: () -> Unit,
    onRunOcr: () -> Unit,
    onTranslate: () -> Unit,
    onCancel: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val format = DocumentFormat.detect(doc.fileName, doc.mimeType)
    val status = DocumentStatus.fromRaw(doc.status)
    val domain = TranslationDomain.entries.firstOrNull {
        it.id.equals(doc.domain, ignoreCase = true)
    } ?: TranslationDomain.GENERAL
    val domainColor = when (domain) {
        TranslationDomain.RELIGIOUS -> MaterialTheme.colorScheme.tertiary
        TranslationDomain.NEWS -> MaterialTheme.colorScheme.secondary
        TranslationDomain.GENERAL -> MaterialTheme.colorScheme.primary
    }
    val progress = if (doc.totalChunks > 0) {
        (doc.completedChunks.toFloat() / doc.totalChunks.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("document_card_${doc.id}"),
        accentBorder = domainColor.copy(alpha = 0.4f),
        onClick = onPreview
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = domainColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = format.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = domainColor
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${doc.sourceLang.uppercase()} → ${doc.targetLang.uppercase()} • ${domain.id.replaceFirstChar { it.uppercase() }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    label = status.raw.replace('_', ' '),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    contentColor = when (status) {
                        DocumentStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                        DocumentStatus.FAILED, DocumentStatus.OCR_UNSUPPORTED_SCRIPT -> MaterialTheme.colorScheme.error
                        DocumentStatus.NEEDS_OCR -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (doc.totalChunks > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.documents_chunks_format,
                            doc.completedChunks,
                            doc.totalChunks
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onPreview,
                    modifier = Modifier.testTag("doc_preview_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = stringResource(R.string.cd_preview_document),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (status == DocumentStatus.NEEDS_OCR) {
                    IconButton(
                        onClick = onRunOcr,
                        enabled = !isActive,
                        modifier = Modifier.testTag("doc_ocr_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = stringResource(R.string.cd_run_ocr),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                if (isActive && status == DocumentStatus.TRANSLATING) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("doc_cancel_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cancel,
                            contentDescription = stringResource(R.string.cd_cancel_translation),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (status == DocumentStatus.READY_TO_TRANSLATE || status == DocumentStatus.PAUSED) {
                    IconButton(
                        onClick = onTranslate,
                        enabled = !isActive,
                        modifier = Modifier.testTag("doc_translate_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_translate_document),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                IconButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("doc_export_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileDownload,
                        contentDescription = stringResource(R.string.cd_export_document),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("doc_delete_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
