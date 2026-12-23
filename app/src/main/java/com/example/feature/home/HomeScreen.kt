package com.example.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.database.TranslationHistoryEntity
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import com.example.ui.components.DomainModeSelector
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguagePairBar
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ArabicSansFamily

private enum class HomePickerTarget { NONE, SOURCE, TARGET }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onLaunchTranslator: (SupportedLanguage, SupportedLanguage, TranslationDomain) -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    contentPadding: PaddingValues,
    recentHistory: List<TranslationHistoryEntity> = emptyList(),
    onReopenHistory: (TranslationHistoryEntity) -> Unit = {}
) {
    var quickSource by rememberSaveable { mutableStateOf(SupportedLanguage.ARABIC) }
    var quickTarget by rememberSaveable { mutableStateOf(SupportedLanguage.TURKISH) }
    var quickDomain by rememberSaveable { mutableStateOf(TranslationDomain.RELIGIOUS) }
    var pickerTarget by rememberSaveable { mutableStateOf(HomePickerTarget.NONE) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.lisan_ai_icon_1797828938831),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenModels,
                    modifier = Modifier.testTag("home_models_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = stringResource(R.string.cd_open_models),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                strong = true,
                accentBorder = if (quickDomain == TranslationDomain.RELIGIOUS) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.secondary
                }
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusBadge(
                            label = stringResource(R.string.badge_offline_only),
                            icon = Icons.Filled.Shield
                        )
                        StatusBadge(
                            label = stringResource(R.string.badge_local_db_active),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.home_hero_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_hero_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = stringResource(R.string.home_quick_translate_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LanguagePairBar(
                        source = quickSource,
                        target = quickTarget,
                        onSourceClick = { pickerTarget = HomePickerTarget.SOURCE },
                        onTargetClick = { pickerTarget = HomePickerTarget.TARGET },
                        onSwapClick = {
                            val previousSource = quickSource
                            quickSource = quickTarget
                            quickTarget = previousSource
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DomainModeSelector(
                        selectedDomain = quickDomain,
                        onDomainSelected = { quickDomain = it }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { onLaunchTranslator(quickSource, quickTarget, quickDomain) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_open_translator_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.home_action_translator))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_quick_translate_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .testTag("home_open_documents_card"),
                onClick = onOpenDocuments
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(11.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_action_documents),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.home_action_documents_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_section_domains),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                val religiousCd = stringResource(R.string.cd_open_domain_religious)
                DomainSummaryCard(
                    title = stringResource(R.string.domain_religious_title),
                    description = stringResource(R.string.domain_religious_desc),
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    onClick = { onLaunchTranslator(quickSource, quickTarget, TranslationDomain.RELIGIOUS) },
                    modifier = Modifier
                        .semantics { contentDescription = religiousCd }
                        .testTag("home_domain_religious_card")
                )
                val newsCd = stringResource(R.string.cd_open_domain_news)
                DomainSummaryCard(
                    title = stringResource(R.string.domain_news_title),
                    description = stringResource(R.string.domain_news_desc),
                    icon = Icons.Filled.Newspaper,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = { onLaunchTranslator(quickSource, quickTarget, TranslationDomain.NEWS) },
                    modifier = Modifier
                        .semantics { contentDescription = newsCd }
                        .testTag("home_domain_news_card")
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_section_languages),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TranslationDirection.ALL_INITIAL_DIRECTIONS.forEach { direction ->
                        Surface(
                            onClick = {
                                quickSource = direction.source
                                quickTarget = direction.target
                                onLaunchTranslator(direction.source, direction.target, quickDomain)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag(
                                "quick_pair_${direction.source.code}_${direction.target.code}"
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = direction.source.nativeName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = if (direction.source.isRtl) ArabicSansFamily else MaterialTheme.typography.labelMedium.fontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "→",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = direction.target.nativeName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = if (direction.target.isRtl) ArabicSansFamily else MaterialTheme.typography.labelMedium.fontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_section_recent),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (recentHistory.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_recent_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.home_recent_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    recentHistory.take(3).forEach { entry ->
                        val srcLang = SupportedLanguage.fromCode(entry.sourceLang) ?: SupportedLanguage.ARABIC
                        val tgtLang = SupportedLanguage.fromCode(entry.targetLang) ?: SupportedLanguage.TURKISH
                        val domain = TranslationDomain.entries.firstOrNull {
                            it.id.equals(entry.domain, ignoreCase = true)
                        } ?: TranslationDomain.GENERAL
                        val domainColor = when (domain) {
                            TranslationDomain.RELIGIOUS -> MaterialTheme.colorScheme.tertiary
                            TranslationDomain.NEWS -> MaterialTheme.colorScheme.secondary
                            TranslationDomain.GENERAL -> MaterialTheme.colorScheme.primary
                        }
                        val domainLabel = when (domain) {
                            TranslationDomain.RELIGIOUS -> stringResource(R.string.domain_religious_short)
                            TranslationDomain.NEWS -> stringResource(R.string.domain_news_short)
                            TranslationDomain.GENERAL -> stringResource(R.string.domain_general_short)
                        }
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_recent_item_${entry.id}"),
                            accentBorder = domainColor.copy(alpha = 0.5f),
                            onClick = { onReopenHistory(entry) }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusBadge(
                                            label = "${srcLang.code.uppercase()} → ${tgtLang.code.uppercase()}",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                        StatusBadge(
                                            label = domainLabel,
                                            containerColor = domainColor.copy(alpha = 0.16f),
                                            contentColor = domainColor
                                        )
                                    }
                                    if (entry.isFavorite) {
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = stringResource(R.string.history_filter_favorites),
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides if (srcLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                                ) {
                                    Text(
                                        text = entry.sourceText,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = if (srcLang.isRtl) ArabicSansFamily else MaterialTheme.typography.bodyMedium.fontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides if (tgtLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                                ) {
                                    Text(
                                        text = entry.translatedText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (tgtLang.isRtl) ArabicSansFamily else MaterialTheme.typography.bodySmall.fontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    when (pickerTarget) {
        HomePickerTarget.SOURCE -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_source_title),
            selectedLanguage = quickSource,
            onLanguageSelected = { selected ->
                if (selected == quickTarget) {
                    quickTarget = quickSource
                }
                quickSource = selected
                pickerTarget = HomePickerTarget.NONE
            },
            onDismiss = { pickerTarget = HomePickerTarget.NONE }
        )

        HomePickerTarget.TARGET -> LanguagePickerBottomSheet(
            title = stringResource(R.string.picker_target_title),
            selectedLanguage = quickTarget,
            onLanguageSelected = { selected ->
                if (selected == quickSource) {
                    quickSource = quickTarget
                }
                quickTarget = selected
                pickerTarget = HomePickerTarget.NONE
            },
            onDismiss = { pickerTarget = HomePickerTarget.NONE }
        )

        HomePickerTarget.NONE -> Unit
    }
}

@Composable
private fun DomainSummaryCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        accentBorder = accentColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
