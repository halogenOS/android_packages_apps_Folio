// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.engine.preview.PreviewTransport

internal class PlayheadMemory(
    initial: SourceTime,
    private val plan: StateFlow<RenderPlan<PlanTarget.Preview>>,
    views: Flow<EditorView>,
    clocks: StateFlow<PreviewClocks?>,
    scope: CoroutineScope,
) {
    private val mutableSource = MutableStateFlow(initial)
    private val mutableReview = MutableStateFlow(plan.value.timeline.nearestResultAt(initial))

    val source: StateFlow<SourceTime> = mutableSource.asStateFlow()

    val review: StateFlow<ResultTime> = mutableReview.asStateFlow()

    init {
        scope.launch {
            combine(views.distinctUntilChanged(), clocks, ::Pair).collectLatest { (view, shown) ->
                when (view) {
                    EditorView.EDIT -> shown?.source?.targets()?.collect { mutableSource.value = it }
                    EditorView.REVIEW -> shown?.result?.targets()?.collect(::rememberResult)
                }
            }
        }
    }

    fun reviewFromSource() {
        mutableReview.value = plan.value.timeline.nearestResultAt(source.value)
    }

    fun rememberResult(position: ResultTime) {
        mutableReview.value = position
        mutableSource.value = plan.value.timeline.reviewSourceAt(position)
    }

    private fun <T : TimePoint<T>> PreviewTransport<T>.targets(): Flow<T> =
        state.map { it.target }.distinctUntilChanged()
}
