// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope

internal suspend fun PointerInputScope.detectMediaTaps(
    isImmediate: (Offset) -> Boolean,
    onTap: (Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit,
) = awaitEachGesture {
    val first = awaitTap() ?: return@awaitEachGesture
    if (isImmediate(first.position)) {
        onTap(first.position)
        return@awaitEachGesture
    }
    val earliestSecondDown = first.uptimeMillis + viewConfiguration.doubleTapMinTimeMillis
    val deadline = first.uptimeMillis + viewConfiguration.doubleTapTimeoutMillis
    var latestUp = first.uptimeMillis
    while (latestUp < deadline) {
        val down = withTimeoutOrNull(deadline - latestUp) { awaitFirstDown() } ?: break
        down.consume()
        val up = waitForUpOrCancellation()?.also(PointerInputChange::consume) ?: break
        when {
            isImmediate(up.position) -> return@awaitEachGesture onTap(up.position)
            down.uptimeMillis >= earliestSecondDown -> return@awaitEachGesture onDoubleTap(up.position)
        }
        latestUp = up.uptimeMillis
    }
    onTap(first.position)
}

private suspend fun AwaitPointerEventScope.awaitTap(): PointerInputChange? {
    awaitFirstDown().consume()
    return waitForUpOrCancellation()?.also(PointerInputChange::consume)
}
