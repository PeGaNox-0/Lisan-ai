package com.example.feature.models

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.domain.model.ModelStatus
import androidx.compose.material3.FilterChip
import com.example.core.ml.EngineType
import com.example.core.ml.ModelDownloadState
import com.example.core.ml.ModelImportState
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusBadge
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromTreeUri(uri)
        }
    }

    val litertFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importActiveLiteRtFromFileUri(uri)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("models_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = stringResource(R.string.models_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Active engine switcher
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.models_engine_selector_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedEngine == EngineType.GEMMA4_LITERT,
                            onClick = { viewModel.selectEngine(EngineType.GEMMA4_LITERT) },
                            label = { Text(stringResource(R.string.models_engine_gemma4)) },
                            modifier = Modifier.testTag("models_engine_gemma4_chip")
                        )
                        FilterChip(
                            selected = state.selectedEngine == EngineType.GEMMA4_E2B_LITERT,
                            onClick = { viewModel.selectEngine(EngineType.GEMMA4_E2B_LITERT) },
                            label = { Text(stringResource(R.string.models_engine_gemma4_e2b)) },
                            modifier = Modifier.testTag("models_engine_gemma4_e2b_chip")
                        )
                        FilterChip(
                            selected = state.selectedEngine == EngineType.SMALL100_ONNX,
                            onClick = { viewModel.selectEngine(EngineType.SMALL100_ONNX) },
                            label = { Text(stringResource(R.string.models_engine_small100)) },
                            modifier = Modifier.testTag("models_engine_small100_chip")
                        )
                    }
                }
            }
        }

        if (state.selectedEngine == EngineType.GEMMA4_LITERT ||
            state.selectedEngine == EngineType.GEMMA4_E2B_LITERT
        ) {
            item {
                Gemma4EngineCard(
                    state = state,
                    onDownloadClick = viewModel::downloadAndActivateActiveLiteRt,
                    onCancelTransfer = viewModel::cancelActiveLiteRtTransfer,
                    onImportFileClick = { litertFilePickerLauncher.launch(arrayOf("*/*")) },
                    onBackendModeChange = viewModel::setGemmaBackendMode,
                    onInitializeClick = viewModel::initializeRuntime,
                    onReleaseClick = viewModel::releaseRuntime,
                    onDeleteClick = viewModel::deleteActiveLiteRtModel,
                    statusBadge = { RuntimeStatusBadge(status = it) }
                )
            }
        } else {
        // Live ONNX Runtime engine card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                strong = true,
                accentBorder = when (state.status) {
                    is ModelStatus.Ready -> MaterialTheme.colorScheme.primary
                    is ModelStatus.Error -> MaterialTheme.colorScheme.error
                    else -> null
                }
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.models_runtime_section),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        RuntimeStatusBadge(status = state.status)
                    }

                    state.activeModel?.let { active ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${active.displayName} v${active.version}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${active.architecture} • ${active.license}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    when (val importState = state.importState) {
                        is ModelImportState.Importing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "${importState.fileName} (${importState.copiedBytes / (1024 * 1024)} MB)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is ModelImportState.Failed -> {
                            Text(
                                text = importState.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        else -> Unit
                    }

                    state.integrityResult?.let { ok ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (ok) R.string.models_integrity_ok else R.string.models_integrity_fail
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (state.status is ModelStatus.Error) {
                        Text(
                            text = (state.status as ModelStatus.Error).message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = stringResource(R.string.models_import_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val dlState = state.downloadState
                    val isBusyDownloading = dlState is ModelDownloadState.Downloading || dlState is ModelDownloadState.Preparing

                    when (dlState) {
                        is ModelDownloadState.Downloading -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { dlState.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = stringResource(
                                        R.string.models_download_progress_format,
                                        dlState.fileIndex,
                                        dlState.totalFiles,
                                        dlState.fileName,
                                        dlState.downloadedBytes / (1024 * 1024),
                                        dlState.totalExpectedBytes / (1024 * 1024),
                                        (dlState.progress * 100f).toInt()
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is ModelDownloadState.Preparing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = dlState.stepLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is ModelDownloadState.Completed -> {
                            Text(
                                text = stringResource(R.string.models_download_done),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        is ModelDownloadState.Cancelled -> {
                            Text(
                                text = stringResource(R.string.models_download_cancelled),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        is ModelDownloadState.Failed -> {
                            Text(
                                text = dlState.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        ModelDownloadState.Idle -> Unit
                    }

                    if (isBusyDownloading) {
                        OutlinedButton(
                            onClick = viewModel::cancelDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("models_cancel_download_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Cancel,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.models_download_cancel),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.downloadAndActivateModel() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("models_download_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.models_download_button))
                        }

                        Text(
                            text = stringResource(R.string.models_download_source_meta),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = stringResource(R.string.models_download_source_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = { folderPickerLauncher.launch(null) },
                        enabled = !isBusyDownloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("models_import_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 13.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.models_import_button))
                    }

                    if (state.activeModel != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = viewModel::initializeRuntime,
                                enabled = state.status !is ModelStatus.Initializing,
                                modifier = Modifier.testTag("models_init_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.models_init_button))
                            }
                            OutlinedButton(
                                onClick = viewModel::verifyActiveIntegrity,
                                modifier = Modifier.testTag("models_verify_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.models_verify_button))
                            }
                            if (state.status is ModelStatus.Ready) {
                                OutlinedButton(
                                    onClick = viewModel::releaseRuntime,
                                    modifier = Modifier.testTag("models_release_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.StopCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.models_release_button))
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Performance Metrics Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.models_metrics_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MetricRow(
                        label = stringResource(R.string.models_metrics_provider),
                        value = state.metrics.activeProvider
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MetricRow(
                        label = stringResource(R.string.models_metrics_init),
                        value = if (state.metrics.initTimeMs > 0L) "${state.metrics.initTimeMs} ms" else "—"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MetricRow(
                        label = stringResource(R.string.models_metrics_latency),
                        value = if (state.metrics.lastLatencyMs > 0L) "${state.metrics.lastLatencyMs} ms" else "—"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MetricRow(
                        label = stringResource(R.string.models_metrics_tps),
                        value = if (state.metrics.tokensPerSecond > 0.0) {
                            String.format(Locale.US, "%.1f tok/s", state.metrics.tokensPerSecond)
                        } else {
                            "—"
                        }
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.models_audit_header),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }

        item {
            ModelAuditCard(
                title = stringResource(R.string.models_gemma4_audit_title),
                meta = stringResource(R.string.models_gemma4_audit_meta),
                note = stringResource(R.string.models_gemma4_audit_note),
                isPermissive = true
            )
        }

        item {
            ModelAuditCard(
                title = stringResource(R.string.models_gemma4_e2b_audit_title),
                meta = stringResource(R.string.models_gemma4_e2b_audit_meta),
                note = stringResource(R.string.models_gemma4_e2b_audit_note),
                isPermissive = true
            )
        }

        item {
            ModelAuditCard(
                title = stringResource(R.string.models_small100_title),
                meta = stringResource(R.string.models_small100_meta),
                note = stringResource(R.string.models_small100_note),
                isPermissive = true
            )
        }

        item {
            ModelAuditCard(
                title = stringResource(R.string.models_nllb_title),
                meta = stringResource(R.string.models_nllb_meta),
                note = stringResource(R.string.models_nllb_note),
                isPermissive = false
            )
        }
    }
}

@Composable
private fun RuntimeStatusBadge(status: ModelStatus) {
    when (status) {
        is ModelStatus.Ready -> StatusBadge(
            label = stringResource(R.string.models_status_ready),
            icon = Icons.Filled.CheckCircle,
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )

        is ModelStatus.Initializing -> StatusBadge(
            label = stringResource(R.string.models_status_initializing),
            icon = Icons.Filled.Memory,
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )

        is ModelStatus.Error -> StatusBadge(
            label = stringResource(R.string.models_status_error),
            icon = Icons.Filled.ErrorOutline,
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.2f),
            contentColor = MaterialTheme.colorScheme.error
        )

        is ModelStatus.NotBundled -> StatusBadge(
            label = stringResource(R.string.models_status_not_bundled),
            icon = Icons.Filled.Memory,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelAuditCard(
    title: String,
    meta: String,
    note: String,
    isPermissive: Boolean
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        strong = isPermissive
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusBadge(
                    label = stringResource(R.string.models_status_verified_license),
                    icon = if (isPermissive) Icons.Filled.Verified else Icons.Filled.Gavel,
                    containerColor = if (isPermissive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                    },
                    contentColor = if (isPermissive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
