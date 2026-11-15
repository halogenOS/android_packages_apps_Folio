// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular

internal data class ValueReadout(val name: String, val value: String)

@Stable
internal class DragFeedback {
    var dragged by mutableStateOf<ValueReadout?>(null)
        private set

    fun begin(readout: ValueReadout) {
        dragged = readout
    }

    fun update(readout: ValueReadout) {
        if (dragged != null) dragged = readout
    }

    fun end() {
        dragged = null
    }
}

internal val LocalDragFeedback = staticCompositionLocalOf<DragFeedback> { error("No drag feedback is provided") }

@Composable
internal fun ProvideDragFeedback(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDragFeedback provides remember { DragFeedback() }, content = content)
}

@Composable
internal fun Modifier.dimmedWhileDragging(): Modifier {
    val feedback = LocalDragFeedback.current
    val level by animateFloatAsState(
        if (feedback.dragged != null) EditorMotion.DIMMED_ALPHA else 1f,
        tween(EditorMotion.SELECT_MS),
        label = "dim",
    )
    return graphicsLayer { alpha = level }
}

@Composable
internal fun ValueHud(modifier: Modifier = Modifier) {
    val dragged = LocalDragFeedback.current.dragged
    var shown by remember { mutableStateOf<ValueReadout?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged != null) {
            shown = dragged
            visible = true
        } else {
            delay(EditorMotion.HudHold)
            visible = false
        }
    }
    AnimatedVisibility(
        visible,
        modifier,
        enter = fadeIn(tween(EditorMotion.HUD_IN_MS)),
        exit = fadeOut(tween(EditorMotion.HUD_OUT_MS)),
    ) {
        shown?.let { readout ->
            Row(
                Modifier.clearAndSetSemantics {}
                    .background(EditorColors.plateOverPicture, EditorShapes.Control)
                    .padding(horizontal = EditorSpacing.Margin, vertical = EditorSpacing.Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(readout.name, style = EditorType.Title, color = EditorColors.contentVariant)
                Text(
                    readout.value,
                    Modifier.padding(start = EditorSpacing.Gap),
                    style = EditorType.Title.tabular(),
                    color = EditorColors.accent,
                )
            }
        }
    }
}
