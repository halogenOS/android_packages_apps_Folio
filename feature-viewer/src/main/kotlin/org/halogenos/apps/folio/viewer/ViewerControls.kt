// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput

@Stable
internal class ViewerControls {
    var visible by mutableStateOf(true)

    var pressed by mutableStateOf(false)
        private set

    var interactions by mutableIntStateOf(0)
        private set

    fun toggle() {
        visible = !visible
    }

    fun interact() {
        interactions++
    }

    fun press(down: Boolean) {
        if (pressed == down) return
        pressed = down
        interact()
    }
}

internal fun Modifier.reportsInteractions(controls: ViewerControls): Modifier =
    onPreviewKeyEvent {
        controls.interact()
        false
    }.pointerInput(controls) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.changedToDownIgnoreConsumed() }) controls.interact()
                    controls.press(event.changes.any { it.pressed })
                }
            }
        } finally {
            controls.press(false)
        }
    }
