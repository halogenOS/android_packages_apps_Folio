// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp

internal sealed interface ControlBehavior {
    val chosen: Boolean get() = false
    val ringed: Boolean get() = chosen

    data object Action : ControlBehavior

    data class Choice(val selected: Boolean) : ControlBehavior {
        override val chosen: Boolean get() = selected
    }

    data class Toggle(val on: Boolean) : ControlBehavior {
        override val chosen: Boolean get() = on
        override val ringed: Boolean get() = false
    }
}

internal fun Modifier.minimumTarget(target: Dp = EditorSpacing.Target): Modifier =
    sizeIn(minWidth = target, minHeight = target)

internal fun Modifier.touchable(
    behavior: ControlBehavior,
    interaction: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
): Modifier = when (behavior) {
    ControlBehavior.Action ->
        clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    is ControlBehavior.Choice ->
        selectable(behavior.selected, interaction, null, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    is ControlBehavior.Toggle ->
        toggleable(behavior.on, interaction, null, enabled = enabled, role = Role.Switch) { onClick() }
}
