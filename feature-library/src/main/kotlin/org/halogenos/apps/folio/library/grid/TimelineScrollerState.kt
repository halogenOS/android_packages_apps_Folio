// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

internal sealed interface ScrollRequest {
    data class To(val position: Long) : ScrollRequest

    data object Cancel : ScrollRequest
}

@Stable
internal class TimelineScrollerState {
    private val pending = Channel<ScrollRequest>(Channel.CONFLATED)
    val requests: Flow<ScrollRequest> = pending.receiveAsFlow()

    var dragging by mutableStateOf(false)
        private set
    var draggedProgress by mutableFloatStateOf(0f)
        private set
    var exposed by mutableStateOf(false)
        private set
    var keyboardTarget by mutableStateOf<Long?>(null)
        private set

    fun startDrag() {
        keyboardTarget = null
        dragging = true
    }

    fun dragTo(progress: Float, position: Long?): Boolean {
        draggedProgress = progress
        return position?.let { scrollTo(it) } ?: false
    }

    fun endDrag(end: EdgeDragEnd) {
        dragging = false
        if (end == EdgeDragEnd.CANCELLED) pending.trySend(ScrollRequest.Cancel)
    }

    fun stepTo(position: Long): Boolean {
        keyboardTarget = position
        return scrollTo(position)
    }

    fun releaseKeyboard() {
        keyboardTarget = null
    }

    fun expose(visible: Boolean) {
        exposed = visible
    }

    fun scrollTo(position: Long): Boolean = pending.trySend(ScrollRequest.To(position)).isSuccess

    fun close() {
        pending.close()
    }
}
