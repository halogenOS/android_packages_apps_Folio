// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.engine.preview.PreviewTransport
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.timeline.PositionKind
import org.halogenos.apps.folio.engine.preview.video.PreviewSource

internal class PreviewRequest<T : TimePoint<T>> private constructor(
    val source: PreviewSource,
    val initial: T,
    private val kind: PositionKind<T>,
    val plans: StateFlow<RenderPlan<*>>,
    val transportOf: (PreviewClocks) -> PreviewTransport<T>,
) {
    fun positionsOver(plan: RenderPlan<*>): PlanPositions<T> = kind.over(KeptFrames(source.frames, plan.timeline))

    companion object {
        fun onSource(source: PreviewSource, initial: SourceTime, plans: StateFlow<RenderPlan<*>>) =
            PreviewRequest(source, initial, PositionKind.Source, plans, PreviewClocks::source)

        fun onResult(source: PreviewSource, initial: ResultTime, plans: StateFlow<RenderPlan<*>>) =
            PreviewRequest(source, initial, PositionKind.Result, plans, PreviewClocks::result)
    }
}
