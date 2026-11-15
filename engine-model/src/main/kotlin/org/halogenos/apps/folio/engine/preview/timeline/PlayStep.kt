// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.CutPlan

sealed interface PlayStep {
    data class Until(val end: SourceTime) : PlayStep

    data class Jump(val start: SourceTime) : PlayStep

    data object End : PlayStep

    companion object {
        fun of(cut: CutPlan, time: SourceTime): PlayStep {
            val span = cut.spans.firstOrNull { time < it.end } ?: return End
            return if (time >= span.start) Until(span.end) else Jump(span.start)
        }

        fun playStart(cut: CutPlan, time: SourceTime, lastFrame: SourceTime?): SourceTime? =
            when (val step = of(cut, time)) {
                is Jump -> step.start
                End -> cut.spans.first().start
                is Until -> cut.spans.first().start.takeIf { lastFrame != null && time >= lastFrame }
            }
    }
}
