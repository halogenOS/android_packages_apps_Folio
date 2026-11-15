// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SourceFacts

interface PlanPart

interface ExclusiveSlot

interface FadedPart : PlanPart {
    val range: ResultInterval
    val fades: Fades

    fun shown(fades: Fades): List<PlanPart>
}

data class RateChange(val rate: Rate, val keepsPitch: Boolean) {
    companion object {
        val NONE = RateChange(Rate.NORMAL, keepsPitch = true)
    }
}

class PlanContext(val facts: SourceFacts, val timeline: ResultTimeline) {
    fun resultRangesOf(part: SourceInterval): List<ResultInterval> =
        timeline.spans.mapNotNull { span -> span.source.intersection(part)?.let(span::map) }
}
