// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

internal fun Modifier.dimmed(enabled: Boolean, pressed: Boolean = false): Modifier = alpha(
    when {
        !enabled -> EditorColors.DISABLED_ALPHA
        pressed -> EditorColors.PRESSED_ALPHA
        else -> 1f
    },
)

@Composable
internal fun Modifier.selectionRing(chosen: Boolean, shape: Shape): Modifier {
    val ring by animateColorAsState(
        if (chosen) EditorColors.accent else Color.Transparent,
        tween(EditorMotion.SELECT_MS),
        label = "ring",
    )
    return border(EditorSpacing.RingWidth, ring, shape)
}

@Composable
internal fun Modifier.selectableSurface(
    shape: Shape,
    chosen: Boolean,
    pressed: Boolean,
    rest: Color = EditorColors.control,
    ringed: Boolean = chosen,
): Modifier {
    val container by animateColorAsState(
        when {
            chosen -> EditorColors.selected
            pressed -> EditorColors.raised
            else -> rest
        },
        tween(EditorMotion.SELECT_MS),
        label = "surface",
    )
    return clip(shape).background(container).selectionRing(ringed, shape)
}
