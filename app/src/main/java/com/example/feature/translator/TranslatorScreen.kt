package com.example.feature.translator

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.WarningSeverity
import com.example.ui.components.DomainModeSelector
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguagePairBar
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ArabicSansFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslatorScreen(
    viewModel: TranslatorViewModel,
    onOpenModels: () -> Unit,
    contentPadding: PaddingValues
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val msgPasted = stringResource(R.string.msg_pasted)
    val msgClipboardEmpty = stringResource(R.string.msg_clipboard_empty)
    val msgCleared = stringResource(R.string.msg_cleared)
    val msgCopied = stringResource(R.string.msg_copied)
    val msgEnterTextFirst = stringResource(R.string.msg_enter_text_first)
    val msgHistorySaved = stringResource(R.string.history_saved_msg)
    val msgNoOutput = stringResource(R.string.msg_no_output_yet)
    val msgOverrideSaved = stringResource(R.string.msg_override_saved)

    fun showMessage(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val domainAccent = when (state.domain) {
        TranslationDomain.GENERAL -> MaterialTheme.colorScheme.primary
        TranslationDomain.RELIGIOUS -> MaterialTheme.colorScheme.tertiary
        TranslationDomain.NEWS -> MaterialTheme.colorScheme.secondary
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.translator_screen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(
                        label = stringResource(
                            if (state.modelStatus is ModelStatus.Ready) {
                                R.string.translator_engine_ready_badge
                            } else {
                                R.string.badge_offline_only
                            }
                        ),
                        icon = if (state.modelStatus is ModelStatus.Ready) Icons.Filled.CheckCircle else Icons.Filled.Shield
                    )
                    IconButton(
                        onClick = onOpenModels,
                        modifier = Modifier.testTag("translator_models_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = stringResource(R.string.cd_open_models),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                LanguagePairBar(
                    source = state.sourceLanguage,
                    target = state.targetLanguage,
                    onSourceClick = { viewModel.openPicker(LanguagePickerTarget.SOURCE) },
                    onTargetClick = { viewModel.openPicker(LanguagePickerTarget.TARGET) },
                    onSwapClick = viewModel::swapLanguages,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DomainModeSelector(
                        selectedDomain = state.domain,
                        onDomainSelected = viewModel::selectDomain
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = state.preserveQuotations,
                            onClick = viewModel::togglePreserveQuotations,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.FormatQuote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.preserve_quotations_label)) },
                            modifier = Modifier.testTag("preserve_quotations_chip")
                        )
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = domainAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    when (state.domain) {
                                        TranslationDomain.GENERAL -> R.string.domain_general_guardrail
                                        TranslationDomain.RELIGIOUS -> R.string.domain_religious_guardrail
                                        TranslationDomain.NEWS -> R.string.domain_news_guardrail
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Source input card
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    strong = true,
                    accentBorder = domainAccent
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stringResource(R.string.translator_input_label)} • ${state.sourceLanguage.nativeName}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = if (state.sourceLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.labelLarge.fontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text.orEmpty()
                                    if (clipText.isNotEmpty()) {
                                        viewModel.updateInputText(clipText)
                                        showMessage(msgPasted)
                                    } else {
                                        showMessage(msgClipboardEmpty)
                                    }
                                },
                                modifier = Modifier.testTag("translator_paste_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = stringResource(R.string.cd_paste),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (state.inputText.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        viewModel.clearInput()
                                        showMessage(msgCleared)
                                    },
                                    modifier = Modifier.testTag("translator_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        val inputDirection = if (state.sourceLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        val inputTextStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = if (state.sourceLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.bodyLarge.fontFamily,
                            textAlign = if (state.sourceLanguage.isRtl) TextAlign.End else TextAlign.Start
                        )
                        val placeholderRes = when (state.sourceLanguage) {
                            SupportedLanguage.ARABIC -> R.string.translator_input_placeholder_ar
                            SupportedLanguage.TURKISH -> R.string.translator_input_placeholder_tr
                            SupportedLanguage.ENGLISH -> R.string.translator_input_placeholder_en
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides inputDirection) {
                            BasicTextField(
                                value = state.inputText,
                                onValueChange = viewModel::updateInputText,
                                textStyle = inputTextStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp)
                                    .padding(vertical = 8.dp)
                                    .testTag("translator_input_field"),
                                decorationBox = { innerTextField ->
                                    if (state.inputText.isEmpty()) {
                                        Text(
                                            text = stringResource(placeholderRes),
                                            style = inputTextStyle.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.translator_counts_format,
                                    state.wordCount,
                                    state.characterCount
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.direction.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Live Domain Analysis & Terminology Panel
            state.analysis?.let { analysis ->
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("translator_insights_panel"),
                        accentBorder = domainAccent
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.insights_panel_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = viewModel::openTerminologySheet,
                                    modifier = Modifier.testTag("translator_inspect_terms_button")
                                ) {
                                    Text(stringResource(R.string.insights_inspect_button))
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusBadge(
                                    label = stringResource(R.string.insights_terms_count, analysis.matchedTerms.size),
                                    containerColor = domainAccent.copy(alpha = 0.16f),
                                    contentColor = domainAccent
                                )
                                StatusBadge(
                                    label = stringResource(R.string.insights_spans_count, analysis.protectedSpans.size),
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                analysis.matchedTerms.take(3).forEach { match ->
                                    StatusBadge(
                                        label = "${match.matchedSurface} → ${match.effectiveTranslation}",
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                if (state.isTranslating) {
                    OutlinedButton(
                        onClick = viewModel::cancelTranslation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("translator_cancel_button"),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(vertical = 15.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(stringResource(R.string.translator_cancel_button))
                    }
                } else {
                    Button(
                        onClick = {
                            if (state.inputText.isBlank()) {
                                showMessage(msgEnterTextFirst)
                            } else {
                                viewModel.onTranslateRequested()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("translator_translate_button"),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(vertical = 15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.translator_translate_button),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Output card
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stringResource(R.string.translator_output_label)} • ${state.targetLanguage.nativeName}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = if (state.targetLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.labelLarge.fontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (state.outputText.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(state.outputText))
                                        showMessage(msgCopied)
                                    } else {
                                        showMessage(msgNoOutput)
                                    }
                                },
                                modifier = Modifier.testTag("translator_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (state.outputText.isNotBlank()) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, state.outputText)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, null))
                                    } else {
                                        showMessage(msgNoOutput)
                                    }
                                },
                                modifier = Modifier.testTag("translator_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.cd_share),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (state.outputText.isNotBlank()) {
                                        viewModel.saveCurrentToHistory {
                                            showMessage(msgHistorySaved)
                                        }
                                    } else {
                                        showMessage(msgNoOutput)
                                    }
                                },
                                modifier = Modifier.testTag("translator_save_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkBorder,
                                    contentDescription = stringResource(R.string.cd_save_history),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        when {
                            state.isTranslating && state.outputText.isBlank() -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    Text(
                                        text = stringResource(R.string.translator_translating),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            state.outputText.isNotBlank() -> {
                                val outDirection = if (state.targetLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                                CompositionLocalProvider(LocalLayoutDirection provides outDirection) {
                                    Text(
                                        text = state.outputText,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = if (state.targetLanguage.isRtl) ArabicSansFamily else MaterialTheme.typography.bodyLarge.fontFamily,
                                            textAlign = if (state.targetLanguage.isRtl) TextAlign.End else TextAlign.Start
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .testTag("translator_output_text")
                                    )
                                }
                                if (state.isTranslating) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.translator_translating),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                state.lastLatencyBreakdown?.let { breakdown ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.latency_breakdown_format,
                                            breakdown.preprocessingMs,
                                            breakdown.inferenceMs,
                                            breakdown.postProcessingMs
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            state.errorMessage != null -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = state.errorMessage!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            state.hasAttemptedTranslate -> {
                                AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        StatusBadge(
                                            label = stringResource(R.string.models_status_not_bundled),
                                            icon = Icons.Filled.Memory,
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Text(
                                            text = stringResource(R.string.translator_engine_notice_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = stringResource(R.string.translator_engine_notice_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        OutlinedButton(
                                            onClick = onOpenModels,
                                            modifier = Modifier.testTag("translator_inspect_models_button")
                                        ) {
                                            Text(stringResource(R.string.translator_inspect_models))
                                        }
                                    }
                                }
                            }

                            else -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.translator_output_idle_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.translator_output_idle_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Validation warnings card
            if (state.warnings.isNotEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .testTag("translator_warnings_panel"),
                        accentBorder = MaterialTheme.colorScheme.tertiary
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.warnings_panel_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            state.warnings.forEach { warning ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val tint = when (warning.severity) {
                                        WarningSeverity.ERROR -> MaterialTheme.colorScheme.error
                                        WarningSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
                                        WarningSeverity.INFO -> MaterialTheme.colorScheme.secondary
                                    }
                                    Icon(
                                        imageVector = if (warning.severity == WarningSeverity.INFO) {
                                            Icons.Filled.Info
                                        } else {
                                            Icons.Filled.WarningAmber
                                        },
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column {
                                        Text(
                                            text = warning.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        warning.detail?.let { detail ->
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        )
    }

    if (state.showTerminologySheet) {
        TerminologyInspectorSheet(
            matches = state.analysis?.matchedTerms.orEmpty(),
            guidanceNotes = state.analysis?.guidanceNotes.orEmpty(),
            onSaveOverride = { entryId, value ->
                viewModel.saveTerminologyOverride(entryId, value)
                showMessage(msgOverrideSaved)
            },
            onResetOverride = viewModel::clearTerminologyOverride,
            onDismiss = viewModel::dismissTerminologySheet
        )
    }

    when (state.pickerTarget) {
        LanguagePickerTarget.SOURCE -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_source_title),
            selectedLanguage = state.sourceLanguage,
            onLanguageSelected = viewModel::selectSourceLanguage,
            onDismiss = viewModel::dismissPicker
        )

        LanguagePickerTarget.TARGET -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_target_title),
            selectedLanguage = state.targetLanguage,
            onLanguageSelected = viewModel::selectTargetLanguage,
            onDismiss = viewModel::dismissPicker
        )

        LanguagePickerTarget.NONE -> Unit
    }
}
