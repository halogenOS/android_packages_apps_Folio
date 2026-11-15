// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import android.graphics.Bitmap
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.EditorPreviewOpener
import org.halogenos.apps.folio.engine.preview.PreviewClocks

internal class VideoEditorPlaybackScope(private val opener: EditorPreviewOpener) {
    private val transitions = Mutex()
    private val retiring = Retirements<PreviewClocks> { it.source.releaseAndJoin() }
    private val mutableClocks = MutableStateFlow<PreviewClocks?>(null)
    private val mutablePausedFrame = MutableStateFlow<Bitmap?>(null)
    private var closed = false

    val clocks: StateFlow<PreviewClocks?> = mutableClocks.asStateFlow()

    val pausedFrame: StateFlow<Bitmap?> = mutablePausedFrame.asStateFlow()

    internal suspend fun <T : TimePoint<T>> preview(request: PreviewRequest<T>): Nothing {
        val refused = transitions.withLock {
            retiring.joinAll()
            closed
        }
        if (refused) awaitCancellation()
        var shown: PreviewClocks? = null
        try {
            coroutineScope {
                val first = request.plans.value
                val opened = opener.open(this, request.source, request.initial, request.positionsOver(first), first)
                launch {
                    opened.filterNotNull().combine(request.plans, ::Pair).collect { (clocks, plan) ->
                        clocks.source.setPlan(plan)
                    }
                }
                opened.collect { clocks ->
                    shown = clocks
                    mutableClocks.value = clocks
                }
            }
        } finally {
            shown?.let(::retire)
        }
    }

    fun keepShownFrame() {
        mutableClocks.value?.source?.readShownFrame()?.let { mutablePausedFrame.value = it }
    }

    fun dropShownFrame() {
        mutablePausedFrame.value = null
    }

    fun trimMemory() {
        mutableClocks.value?.source?.trimMemory()
    }

    suspend fun closeAndJoin() = transitions.withLock {
        closed = true
        mutablePausedFrame.value = null
        mutableClocks.value?.let(::retire)
        retiring.joinAll()
    }

    private fun retire(clocks: PreviewClocks) {
        if (mutableClocks.value === clocks) mutableClocks.value = null
        retiring.add(clocks)
        clocks.source.release()
    }
}
