package com.example.feature.translator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.dictionary.TerminologyMatch
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ArabicSansFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TerminologyInspectorSheet(
    matches: List<TerminologyMatch>,
    guidanceNotes: List<String>,
    onSaveOverride: (entryId: String, value: String) -> Unit,
    onResetOverride: (entryId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.insights_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.insights_sheet_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (guidanceNotes.isNotEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        guidanceNotes.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (matches.isEmpty()) {
                Text(
                    text = stringResource(R.string.insights_empty_terms),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(matches, key = { "${it.entry.id}_${it.startIndex}" }) { match ->
                        TermOverrideCard(
                            match = match,
                            onSaveOverride = { onSaveOverride(match.entry.id, it) },
                            onResetOverride = { onResetOverride(match.entry.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TermOverrideCard(
    match: TerminologyMatch,
    onSaveOverride: (String) -> Unit,
    onResetOverride: () -> Unit
) {
    var draftOverride by remember(match.entry.id, match.effectiveTranslation) {
        mutableStateOf(match.effectiveTranslation)
    }

    GlassCard(modifier = Modifier.fillMaxWidth(), strong = match.isOverridden) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = match.matchedSurface,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (match.entry.sourceLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.titleMedium.fontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusBadge(label = match.entry.category.name)
            }

            if (match.entry.definition.isNotBlank()) {
                Text(
                    text = "${stringResource(R.string.insights_definition_label)}: ${match.entry.definition}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val options = buildList {
                add(match.entry.preferredTranslation)
                addAll(match.entry.alternativeTranslations)
            }.distinct()

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { option ->
                    FilterChip(
                        selected = draftOverride.equals(option, ignoreCase = true),
                        onClick = { draftOverride = option },
                        label = {
                            Text(
                                text = option,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = if (match.entry.targetLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.labelMedium.fontFamily
                                )
                            )
                        }
                    )
                }
            }

            OutlinedTextField(
                value = draftOverride,
                onValueChange = { draftOverride = it },
                label = { Text(stringResource(R.string.insights_override_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("override_input_${match.entry.id}")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (match.isOverridden) {
                    TextButton(
                        onClick = onResetOverride,
                        modifier = Modifier.testTag("reset_override_${match.entry.id}")
                    ) {
                        Text(stringResource(R.string.insights_reset_override))
                    }
                }
                Button(
                    onClick = { onSaveOverride(draftOverride) },
                    enabled = draftOverride.isNotBlank(),
                    modifier = Modifier.testTag("save_override_${match.entry.id}")
                ) {
                    Text(stringResource(R.string.insights_save_override))
                }
            }
        }
    }
}
