package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.ui.theme.ArabicSansFamily
import com.example.ui.theme.LocalLisanGlassPalette

/**
 * Full-bleed atmospheric gradient background inspired by Liquid Glass aesthetics.
 * Uses GPU-friendly linear and radial gradients (avoiding expensive real-time RenderEffect blur)
 * so mid-range Android devices maintain smooth frame pacing.
 */
@Composable
fun LisanAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLisanGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        glass.gradientTop,
                        glass.gradientMid,
                        glass.gradientBottom
                    )
                )
            )
            .drawBehind {
                val primaryCenter = Offset(size.width * 0.14f, size.height * 0.10f)
                val secondaryCenter = Offset(size.width * 0.90f, size.height * 0.34f)
                val bottomAccent = Offset(size.width * 0.32f, size.height * 0.88f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowPrimary, Color.Transparent),
                        center = primaryCenter,
                        radius = size.maxDimension * 0.50f
                    ),
                    radius = size.maxDimension * 0.50f,
                    center = primaryCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowSecondary, Color.Transparent),
                        center = secondaryCenter,
                        radius = size.maxDimension * 0.44f
                    ),
                    radius = size.maxDimension * 0.44f,
                    center = secondaryCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.glowPrimary.copy(alpha = glass.glowPrimary.alpha * 0.65f), Color.Transparent),
                        center = bottomAccent,
                        radius = size.maxDimension * 0.42f
                    ),
                    radius = size.maxDimension * 0.42f,
                    center = bottomAccent
                )
            },
        content = content
    )
}

/**
 * Translucent glass container with a specular top-to-bottom glossy edge border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    strong: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val glass = LocalLisanGlassPalette.current
    val topBorder = accentBorder?.copy(alpha = if (glass.isDark) 0.55f else 0.45f)
        ?: glass.border.copy(alpha = if (glass.isDark) 0.42f else 0.78f)
    val bottomBorder = accentBorder?.copy(alpha = 0.16f)
        ?: glass.border.copy(alpha = if (glass.isDark) 0.12f else 0.32f)

    val borderStroke = BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(colors = listOf(topBorder, bottomBorder))
    )
    val cardColor = if (strong) glass.surfaceStrong else glass.surface

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = cardColor,
            border = borderStroke,
            tonalElevation = 0.dp,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = cardColor,
            border = borderStroke,
            tonalElevation = 0.dp,
            content = content
        )
    }
}

@Composable
fun StatusBadge(
    label: String,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Interactive direct language-pair bar supporting AR/TR/EN with animated swap.
 */
@Composable
fun LanguagePairBar(
    source: SupportedLanguage,
    target: SupportedLanguage,
    onSourceClick: () -> Unit,
    onTargetClick: () -> Unit,
    onSwapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rotationTarget by remember { mutableFloatStateOf(0f) }
    val swapRotation by animateFloatAsState(
        targetValue = rotationTarget,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
        label = "swap_rotation"
    )

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        strong = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LanguageChipButton(
                language = source,
                onClick = onSourceClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("source_language_button")
            )

            Surface(
                onClick = {
                    rotationTarget += 180f
                    onSwapClick()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("swap_languages_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = stringResource(R.string.cd_swap_languages),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(swapRotation)
                    )
                }
            }

            LanguageChipButton(
                language = target,
                onClick = onTargetClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_language_button")
            )
        }
    }
}

@Composable
private fun LanguageChipButton(
    language: SupportedLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = language.nativeName,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (language.isRtl) ArabicSansFamily else MaterialTheme.typography.titleSmall.fontFamily
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Animated three-segment glass selector switching between General, Religious, and News modes.
 */
@Composable
fun DomainModeSelector(
    selectedDomain: TranslationDomain,
    onDomainSelected: (TranslationDomain) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DomainSegmentItem(
                label = stringResource(R.string.domain_general_short),
                icon = Icons.Filled.SwapHoriz,
                selected = selectedDomain == TranslationDomain.GENERAL,
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onDomainSelected(TranslationDomain.GENERAL) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("domain_general_tab")
            )
            DomainSegmentItem(
                label = stringResource(R.string.domain_religious_short),
                icon = Icons.AutoMirrored.Filled.MenuBook,
                selected = selectedDomain == TranslationDomain.RELIGIOUS,
                accentColor = MaterialTheme.colorScheme.tertiary,
                onClick = { onDomainSelected(TranslationDomain.RELIGIOUS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("domain_religious_tab")
            )
            DomainSegmentItem(
                label = stringResource(R.string.domain_news_short),
                icon = Icons.Filled.Newspaper,
                selected = selectedDomain == TranslationDomain.NEWS,
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = { onDomainSelected(TranslationDomain.NEWS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("domain_news_tab")
            )
        }
    }
}

@Composable
private fun DomainSegmentItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.20f) else Color.Transparent,
        animationSpec = spring(stiffness = 450f),
        label = "domain_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = 450f),
        label = "domain_fg"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = if (selected) BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSurface else contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
