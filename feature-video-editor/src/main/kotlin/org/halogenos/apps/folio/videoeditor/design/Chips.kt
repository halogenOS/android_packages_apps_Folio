// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R

internal val ChipIconSize = 18.dp
internal val ChipContentGap = 6.dp
private val BadgeMinimum = 20.dp

internal enum class ChipSize(val height: Dp, val layoutTarget: Dp) {
    REGULAR(EditorSpacing.ChipHeight, EditorSpacing.Target),
    COMPACT_WITH_SYSTEM_TARGET(EditorSpacing.CompactDrawnHeight, 0.dp),
}

@Composable
internal fun EditorChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    behavior: ControlBehavior = ControlBehavior.Action,
    enabled: Boolean = true,
    icon: AppIcon? = null,
    value: String? = null,
    badge: String? = null,
    disabledReason: String? = null,
    state: String? = null,
    size: ChipSize = ChipSize.REGULAR,
    showLabel: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val switchedOn = (behavior as? ControlBehavior.Toggle)?.on
    val switchState = switchedOn?.let {
        stringResource(if (it) R.string.video_editor_switch_on else R.string.video_editor_switch_off)
    }
    val spokenState = disabledReason?.takeUnless { enabled } ?: state ?: switchState ?: value
    Box(
        modifier
            .minimumTarget(size.layoutTarget)
            .touchable(behavior, interaction, enabled, onClick)
            .semantics {
                if (!showLabel) contentDescription = label
                spokenState?.let { stateDescription = it }
            },
        contentAlignment = Alignment.Center,
    ) {
        ChipFace(
            label,
            chosen = behavior.chosen,
            pressed = pressed,
            enabled = enabled,
            icon = icon ?: AppIcon.CHECK.takeIf { switchedOn == true },
            value = value,
            badge = badge,
            size = size,
            showLabel = showLabel,
            ringed = behavior.ringed,
        )
    }
}

@Composable
internal fun ChipFace(
    label: String,
    chosen: Boolean,
    pressed: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: AppIcon? = null,
    value: String? = null,
    badge: String? = null,
    size: ChipSize = ChipSize.REGULAR,
    showLabel: Boolean = true,
    container: Color = EditorColors.control,
    ringed: Boolean = chosen,
) {
    val foreground = if (chosen) EditorColors.onSelected else EditorColors.content
    Row(
        modifier
            .heightIn(min = size.height)
            .dimmed(enabled)
            .selectableSurface(EditorShapes.Control, chosen, pressed, container, ringed)
            .padding(horizontal = EditorSpacing.ChipPaddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ChipContentGap),
    ) {
        icon?.let { AppIconImage(it, size = ChipIconSize, tint = foreground) }
        if (showLabel) {
            Text(
                label,
                style = EditorType.Label.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium),
                color = foreground,
                maxLines = 1,
                softWrap = false,
            )
        }
        value?.let {
            Text(it, style = EditorType.Label.tabular(), color = EditorColors.accent, maxLines = 1)
        }
        badge?.let { ChipBadge(it) }
    }
}

@Composable
private fun ChipBadge(text: String) {
    Box(
        Modifier.defaultMinSize(BadgeMinimum, BadgeMinimum)
            .background(EditorColors.raised, EditorShapes.Control)
            .padding(horizontal = EditorSpacing.Unit),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = EditorType.Micro.tabular(), color = EditorColors.content, maxLines = 1)
    }
}
