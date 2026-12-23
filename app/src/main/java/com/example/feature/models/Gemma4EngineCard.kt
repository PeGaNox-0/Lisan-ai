package com.example.feature.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.model.ModelStatus
import com.example.core.ml.LiteRtBackendMode
import com.example.core.ml.LiteRtTransferState
import com.example.ui.components.GlassCard
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Gemma4EngineCard(
    state: ModelsUiState,
    onDownloadClick: () -> Unit,
    onCancelTransfer: () -> Unit,
    onImportFileClick: () -> Unit,
    onBackendModeChange: (LiteRtBackendMode) -> Unit,
    onInitializeClick: () -> Unit,
    onReleaseClick: () -> Unit,
    onDeleteClick: () -> Unit,
    statusBadge: @Composable (ModelStatus) -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    val transfer = state.gemmaTransferState
    val isBusy = transfer is LiteRtTransferState.Downloading ||
        transfer is LiteRtTransferState.Importing ||
        transfer is LiteRtTransferState.Preparing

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
                    text = stringResource(R.string.models_gemma4_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                statusBadge(state.status)
            }

            state.gemmaModel?.let { model ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${model.displayName} • ${model.license}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (state.gemmaInstalledSizeBytes > 0L) {
                        val sizeGb = state.gemmaInstalledSizeBytes / (1024.0 * 1024.0 * 1024.0)
                        Text(
                            text = stringResource(R.string.models_gemma4_installed_size, sizeGb),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.models_gemma4_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Backend selection (Auto GPU->CPU vs CPU only)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.models_gemma4_backend_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = state.gemmaBackendMode == LiteRtBackendMode.AUTO_GPU_CPU,
                        onClick = { onBackendModeChange(LiteRtBackendMode.AUTO_GPU_CPU) },
                        label = { Text(stringResource(R.string.models_gemma4_backend_auto)) },
                        modifier = Modifier.testTag("gemma4_backend_auto_chip")
                    )
                    FilterChip(
                        selected = state.gemmaBackendMode == LiteRtBackendMode.CPU_ONLY,
                        onClick = { onBackendModeChange(LiteRtBackendMode.CPU_ONLY) },
                        label = { Text(stringResource(R.string.models_gemma4_backend_cpu)) },
                        modifier = Modifier.testTag("gemma4_backend_cpu_chip")
                    )
                }
            }

            if (state.status is ModelStatus.Error) {
                Text(
                    text = state.status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when (transfer) {
                is LiteRtTransferState.Downloading -> {
                    val downGb = transfer.downloadedBytes / (1024.0 * 1024.0 * 1024.0)
                    val totalGb = transfer.totalExpectedBytes / (1024.0 * 1024.0 * 1024.0)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { transfer.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(
                                R.string.models_gemma4_download_progress,
                                transfer.fileName,
                                downGb,
                                totalGb,
                                (transfer.progress * 100f).toInt()
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is LiteRtTransferState.Importing -> {
                    val copiedGb = transfer.copiedBytes / (1024.0 * 1024.0 * 1024.0)
                    val totalGb = transfer.totalExpectedBytes / (1024.0 * 1024.0 * 1024.0)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { transfer.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Importing %s • %.2f / %.2f GB (%d%%)",
                                transfer.fileName,
                                copiedGb,
                                totalGb,
                                (transfer.progress * 100f).toInt()
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is LiteRtTransferState.Preparing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = transfer.stepLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is LiteRtTransferState.Completed -> {
                    Text(
                        text = stringResource(R.string.models_download_done),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                is LiteRtTransferState.Cancelled -> {
                    Text(
                        text = stringResource(R.string.models_download_cancelled),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is LiteRtTransferState.Failed -> {
                    Text(
                        text = transfer.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                LiteRtTransferState.Idle -> Unit
            }

            if (isBusy) {
                OutlinedButton(
                    onClick = onCancelTransfer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemma4_cancel_transfer_button"),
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
                    onClick = onDownloadClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemma4_download_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 13.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.models_gemma4_download_button))
                }

                Text(
                    text = stringResource(R.string.models_gemma4_source_meta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = stringResource(R.string.models_gemma4_source_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = onImportFileClick,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemma4_import_button"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.models_gemma4_import_button))
            }

            if (state.gemmaModel != null && !isBusy) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onInitializeClick,
                        enabled = state.status !is ModelStatus.Initializing,
                        modifier = Modifier.testTag("gemma4_init_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.models_init_button))
                    }
                    if (state.status is ModelStatus.Ready) {
                        OutlinedButton(
                            onClick = onReleaseClick,
                            modifier = Modifier.testTag("gemma4_release_button")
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
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("gemma4_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.models_gemma4_delete_button),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.models_gemma4_delete_title)) },
            text = { Text(stringResource(R.string.models_gemma4_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteClick()
                    },
                    modifier = Modifier.testTag("gemma4_delete_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.models_gemma4_delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            }
        )
    }
}
