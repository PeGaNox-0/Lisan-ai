package com.example.feature.documents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.documents.DocumentPreview
import com.example.core.domain.model.SupportedLanguage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ArabicSansFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentPreviewSheet(
    preview: DocumentPreview,
    onExportClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember {
        mutableIntStateOf(if (preview.translatedText.isNotBlank()) 1 else 0)
    }

    val srcLang = SupportedLanguage.fromCode(preview.entity.sourceLang) ?: SupportedLanguage.ARABIC
    val tgtLang = SupportedLanguage.fromCode(preview.entity.targetLang) ?: SupportedLanguage.TURKISH

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = preview.entity.fileName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(
                    label = "${srcLang.code.uppercase()} → ${tgtLang.code.uppercase()}"
                )
                StatusBadge(
                    label = stringResource(
                        R.string.documents_chunks_format,
                        preview.completedChunks,
                        preview.chunkCount
                    ),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (preview.totalWarnings > 0) {
                    StatusBadge(
                        label = stringResource(R.string.documents_warnings_format, preview.totalWarnings),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            if (preview.notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = preview.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.documents_tab_extracted)) },
                    modifier = Modifier.testTag("doc_preview_tab_extracted")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.documents_tab_translated)) },
                    modifier = Modifier.testTag("doc_preview_tab_translated")
                )
            }

            val displayedText = if (selectedTab == 0) preview.extractedText else preview.translatedText
            val isRtl = if (selectedTab == 0) srcLang.isRtl else tgtLang.isRtl

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 320.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    if (displayedText.isBlank()) {
                        Text(
                            text = if (selectedTab == 0) {
                                stringResource(R.string.documents_no_extracted_text)
                            } else {
                                stringResource(R.string.documents_no_translated_text)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Text(
                                text = displayedText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = if (isRtl) ArabicSansFamily else MaterialTheme.typography.bodyMedium.fontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("doc_preview_close_button")
                ) {
                    Text(stringResource(R.string.documents_close))
                }
                Button(
                    onClick = onExportClick,
                    enabled = preview.extractedText.isNotBlank() || preview.translatedText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("doc_preview_export_button")
                ) {
                    Text(stringResource(R.string.documents_export_button))
                }
            }
        }
    }
}
