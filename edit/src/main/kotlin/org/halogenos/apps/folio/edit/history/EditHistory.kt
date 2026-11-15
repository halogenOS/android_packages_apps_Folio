// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class HistoryState<T : Any>(
    val current: T,
    val undo: HistoryStack<T> = HistoryStack.empty(),
    val redo: HistoryStack<T> = HistoryStack.empty(),
    val gestureStart: T? = null,
) {
    val committed: T get() = gestureStart ?: current

    val gestureActive: Boolean get() = gestureStart != null

    val canUndo: Boolean get() = !gestureActive && undo.isNotEmpty()

    val canRedo: Boolean get() = !gestureActive && redo.isNotEmpty()

    fun changedTo(next: T): HistoryState<T> = recorded(committed).copy(current = next, gestureStart = null)

    fun undone(): HistoryState<T>? =
        undo.last?.let { previous -> HistoryState(previous, undo.dropped(), redo.pushed(committed)) }

    fun redone(): HistoryState<T>? =
        redo.last?.let { next -> HistoryState(next, undo.pushed(committed), redo.dropped()) }

    internal fun recorded(before: T): HistoryState<T> = copy(undo = undo.pushed(before), redo = HistoryStack.empty())
}

sealed interface HistoryStep<T : Any> {
    val after: HistoryState<T>

    data class Changed<T : Any>(override val after: HistoryState<T>) : HistoryStep<T>

    data class Undone<T : Any>(override val after: HistoryState<T>) : HistoryStep<T>

    data class Redone<T : Any>(override val after: HistoryState<T>) : HistoryStep<T>
}

class EditHistory<T : Any>(initial: HistoryState<T>) {
    constructor(initial: T) : this(HistoryState(initial))

    private val mutableState = MutableStateFlow(initial)
    private val committedSteps = MutableSharedFlow<HistoryStep<T>>(extraBufferCapacity = Int.MAX_VALUE)
    private val gestures = mutableSetOf<Gesture>()
    private var restoreOnCancel: () -> Unit = {}

    val state: StateFlow<HistoryState<T>> = mutableState.asStateFlow()

    val steps: SharedFlow<HistoryStep<T>> = committedSteps.asSharedFlow()

    val current: T get() = mutableState.value.current

    fun change(next: T) {
        val state = mutableState.value
        when {
            next == state.current -> Unit
            state.gestureActive -> mutableState.value = state.copy(current = next)
            else -> commit(HistoryStep.Changed(state.changedTo(next)))
        }
    }

    fun beginGesture(onCancel: () -> Unit = {}): Gesture {
        if (gestures.isEmpty()) {
            restoreOnCancel = onCancel
            mutableState.value = mutableState.value.let { it.copy(gestureStart = it.current) }
        }
        return Gesture().also(gestures::add)
    }

    fun commitGestures() {
        gestures.clear()
        val state = mutableState.value
        val start = state.gestureStart ?: return
        val ended = state.copy(gestureStart = null)
        if (start == state.current) mutableState.value = ended else commit(HistoryStep.Changed(ended.recorded(start)))
    }

    fun restore(current: T, undo: List<T>, redo: List<T>) {
        gestures.clear()
        mutableState.value = HistoryState(current, HistoryStack.of(undo), HistoryStack.of(redo))
    }

    fun undo(): Boolean = step { state -> state.undone()?.let { HistoryStep.Undone(it) } }

    fun redo(): Boolean = step { state -> state.redone()?.let { HistoryStep.Redone(it) } }

    private fun step(next: (HistoryState<T>) -> HistoryStep<T>?): Boolean {
        val state = mutableState.value
        if (state.gestureActive) return false
        commit(next(state) ?: return false)
        return true
    }

    private fun commit(step: HistoryStep<T>) {
        mutableState.value = step.after
        check(committedSteps.tryEmit(step)) { "An unbounded step buffer takes every step" }
    }

    inner class Gesture internal constructor() : EditGesture {
        override fun commit() = end(::commitGestures)

        override fun cancel() = end {
            mutableState.value = mutableState.value.let { state ->
                state.gestureStart?.let { HistoryState(it, state.undo, state.redo) } ?: state
            }
            restoreOnCancel()
        }

        private fun end(last: () -> Unit) {
            if (gestures.remove(this) && gestures.isEmpty()) last()
        }
    }
}
