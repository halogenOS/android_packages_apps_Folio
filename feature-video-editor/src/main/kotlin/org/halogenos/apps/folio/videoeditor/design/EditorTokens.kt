// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Duration.Companion.milliseconds

internal object EditorColors {
    const val DISABLED_ALPHA = 0.5f
    const val SCRIM_ALPHA = 0.6f
    const val PRESSED_ALPHA = 0.7f
    private const val PLATE_ALPHA = 0.82f

    val stage: Color @Composable get() = MaterialTheme.colorScheme.surfaceDim
    val surface: Color @Composable get() = MaterialTheme.colorScheme.surface
    val dock: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val control: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val raised: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest
    val groove: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLowest
    val content: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val contentVariant: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val tick: Color @Composable get() = MaterialTheme.colorScheme.outline
    val hairline: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
    val selected: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onSelected: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val destructive: Color @Composable get() = MaterialTheme.colorScheme.error
    val destructiveContainer: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
    val onDestructiveContainer: Color @Composable get() = MaterialTheme.colorScheme.onErrorContainer
    val lanePrimary: Color @Composable get() = MaterialTheme.colorScheme.secondaryContainer
    val onLanePrimary: Color @Composable get() = MaterialTheme.colorScheme.onSecondaryContainer
    val laneSecondary: Color @Composable get() = MaterialTheme.colorScheme.tertiaryContainer
    val onLaneSecondary: Color @Composable get() = MaterialTheme.colorScheme.onTertiaryContainer
    val scrimBehindSheets: Color @Composable get() = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
    val plateOverPicture: Color @Composable get() = stage.copy(alpha = PLATE_ALPHA)
    val disabledContainer: Color @Composable get() = raised
    val disabledContent: Color @Composable get() = content.copy(alpha = DISABLED_ALPHA)
}

internal object EditorShapes {
    val Control: Shape = CircleShape
    val Media = RoundedCornerShape(12.dp)
    val ContainerRadius = 24.dp
    val Container = RoundedCornerShape(ContainerRadius)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Micro = RoundedCornerShape(4.dp)
}

internal object EditorSpacing {
    val Unit = 4.dp
    val Gap = 8.dp
    val Margin = 16.dp
    val Target = 48.dp
    val ChipHeight = 36.dp
    val CompactDrawnHeight = 32.dp
    val Fade = 24.dp
    val StripFade = 48.dp
    val ChipPaddingHorizontal = 14.dp
    val RingWidth = 1.5.dp
    val IconSize = 24.dp
    val SmallIconSize = 16.dp
    val MarkIconSize = 12.dp
}

internal object EditorType {
    const val FONT_SCALE_LIMIT = 1.3f
    const val FONT_SCALE_FIXED = 1f

    val Micro: TextStyle
        @Composable get() = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 12.sp)

    val Caption: TextStyle
        @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp)

    val Label: TextStyle
        @Composable get() = MaterialTheme.typography.labelMedium.copy(
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        )

    val Body: TextStyle
        @Composable get() = MaterialTheme.typography.bodyMedium

    val Title: TextStyle
        @Composable get() = MaterialTheme.typography.titleMedium.copy(
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Medium,
        )

    val Headline: TextStyle
        @Composable get() = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp)

    val Display: TextStyle
        @Composable get() = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 36.sp)
}

internal object EditorMotion {
    const val SELECT_MS = 120
    const val HUD_IN_MS = 100
    const val HUD_OUT_MS = 150
    val HudHold = 400.milliseconds
    const val DIMMED_ALPHA = 0.55f
}

internal fun Density.withFontScaleLimit(limit: Float = EditorType.FONT_SCALE_LIMIT): Density =
    Density(density, fontScale.coerceAtMost(limit))

internal fun fontScaleFitting(slot: Dp, lineHeights: List<TextUnit>): Float {
    require(lineHeights.isNotEmpty() && lineHeights.all { it.isSp }) { "A slot fits one or more lines in sp" }
    return slot.value / lineHeights.sumOf { it.value.toDouble() }.toFloat()
}

@Composable
internal fun FontScaleLimit(limit: Float = EditorType.FONT_SCALE_LIMIT, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limited = remember(density, limit) { density.withFontScaleLimit(limit) }
    CompositionLocalProvider(LocalDensity provides limited, content = content)
}
