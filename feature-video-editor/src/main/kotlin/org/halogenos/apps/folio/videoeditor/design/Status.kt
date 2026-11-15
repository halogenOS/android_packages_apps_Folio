// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage

private val SpinnerStroke = 2.dp
private val StatusPaddingVertical = 6.dp
private val StatusGap = 6.dp
private val LineGap = 8.dp
private val LineIconTopInset = 1.dp

@Composable
internal fun EditorSpinner(modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier.size(EditorSpacing.SmallIconSize),
        color = EditorColors.accent,
        strokeWidth = SpinnerStroke,
        trackColor = EditorColors.raised,
    )
}

internal fun busyStatusChipWidth(label: Dp): Dp =
    EditorSpacing.ChipPaddingHorizontal * 2 + EditorSpacing.SmallIconSize + StatusGap + label

@Composable
internal fun StatusChip(
    label: String,
    modifier: Modifier = Modifier,
    icon: AppIcon? = null,
    busy: Boolean = false,
    container: Color = EditorColors.control,
) {
    Row(
        modifier
            .semantics(mergeDescendants = true) {}
            .clip(EditorShapes.Control)
            .background(container)
            .padding(horizontal = EditorSpacing.ChipPaddingHorizontal, vertical = StatusPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StatusGap),
    ) {
        when {
            busy -> EditorSpinner(Modifier.clearAndSetSemantics {})
            icon != null -> AppIconImage(icon, size = EditorSpacing.SmallIconSize, tint = EditorColors.accent)
        }
        Text(label, style = EditorType.Label, color = EditorColors.content, maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun InfoLine(
    text: String,
    modifier: Modifier = Modifier,
    icon: AppIcon = AppIcon.INFO,
    color: Color = EditorColors.contentVariant,
) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(LineGap),
    ) {
        AppIconImage(icon, Modifier.padding(top = LineIconTopInset), size = EditorSpacing.SmallIconSize, tint = color)
        Text(text, style = EditorType.Caption, color = color)
    }
}
