// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime

interface FrameMoves {
    val frames: FrameIndex?

    val selected: Frame?

    fun pausePlayer()

    suspend fun show(time: SourceTime): Boolean

    fun holdEnded(step: FrameStep)
}

fun FrameIndex.frameOf(time: SourceTime): Frame = atOrAfter(time) ?: last

class FrameStepper(
    private val scope: CoroutineScope,
    private val queue: InspectionQueue,
    private val moves: FrameMoves,
    private val clock: HoldClock,
) : FrameSteps {
    private val held = MutableStateFlow<FrameStep?>(null)
    private val steps = ArrayDeque<FrameStep>()
    private val running = MutableStateFlow<Job?>(null)

    val holding: StateFlow<FrameStep?> = held.asStateFlow()

    val moving: Flow<Boolean> = running.map { it != null }

    override fun step(step: FrameStep) {
        if (moves.frames == null) return
        if (held.value != null) stop()
        if (running.value == null) moves.pausePlayer()
        steps.addLast(step)
        if (running.value?.isActive != true) launchMoves { runSteps() }
    }

    override fun hold(step: FrameStep) {
        val frames = moves.frames ?: return
        if (step == FrameStep.NEXT && queue.requested.end != null) return
        stop()
        moves.pausePlayer()
        held.value = step
        launchMoves {
            holdFrames(frames, step)
            runSteps()
        }
    }

    override fun endHold() {
        held.value = null
    }

    fun stop() {
        running.value?.cancel()
        running.value = null
        steps.clear()
        held.value = null
    }

    private fun launchMoves(block: suspend () -> Unit) {
        val launched = scope.launch { block() }
        running.value = launched
        launched.invokeOnCompletion { running.compareAndSet(launched, null) }
    }

    private suspend fun holdFrames(frames: FrameIndex, step: FrameStep) {
        var deadline = queue.exclusive { clock.markNow() }
        var paced = step == FrameStep.PREVIOUS
        try {
            while (held.value == step) {
                val interval = queue.exclusive {
                    val current = knownOrigin(frames) ?: frames.frameOf(queue.requested.time)
                    frames.adjacent(current, step).takeIf { it != current }?.let { next ->
                        (maxOf(next.time, current.time) - minOf(next.time, current.time)).duration
                    }
                } ?: break
                deadline += interval / HOLD_SPEED
                clock.suspendUntil(deadline)
                if (held.value != step || !moveFrame(step)) break
                if (!paced) {
                    deadline = clock.markNow()
                    paced = true
                }
            }
        } finally {
            if (held.value == step) held.value = null
            if (currentCoroutineContext().isActive) moves.holdEnded(step)
        }
    }

    private suspend fun runSteps() {
        while (steps.isNotEmpty()) if (!moveFrame(steps.removeFirst())) steps.clear()
    }

    private suspend fun moveFrame(step: FrameStep): Boolean {
        val frames = moves.frames ?: return false
        val origin = knownOrigin(frames) ?: shownRequest(frames) ?: return false
        return moves.show(frames.adjacent(origin, step).time)
    }

    private suspend fun shownRequest(frames: FrameIndex): Frame? {
        if (!moves.show(frames.frameOf(queue.requested.time).time)) return null
        return moves.selected
    }

    private fun knownOrigin(frames: FrameIndex): Frame? =
        queue.state.value.takeIf { it.presenting }?.let { frames.frameOf(it.requested.time) } ?: moves.selected
}
