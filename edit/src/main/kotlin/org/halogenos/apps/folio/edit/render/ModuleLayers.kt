// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.PartRule
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.FramingEdit
import org.halogenos.apps.folio.edit.plan.AudioGraphEdit
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.FadedPart
import org.halogenos.apps.folio.edit.plan.MasterPart
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart

internal class Contribution(planned: List<PlanPart>) {
    private val parts = planned.flatMap { part -> (part as? FadedPart)?.shownInItsRange() ?: listOf(part) }

    val passes: List<PixelPass> = parts.filterIsInstance<PixelPass>()
    val audio: List<AudioProcessorSpec> = parts.filterIsInstance<AudioProcessorSpec>()
    val framing: List<FramingEdit> = parts.filterIsInstance<FramingEdit>()
    val audioGraph: List<AudioGraphEdit> = parts.filterIsInstance<AudioGraphEdit>()
    val master: List<MasterPart> = parts.filterIsInstance<MasterPart>()
}

private fun FadedPart.shownInItsRange(): List<PlanPart> = shown(fades.within(range.duration))

internal class PartContribution<T : TimePoint<T>>(val span: TimeInterval<T>, val contribution: Contribution)

internal class ModuleLayer(
    private val rule: PartRule,
    val whole: Contribution,
    val shownParts: List<PartContribution<ResultTime>>,
    val sourceParts: List<PartContribution<SourceTime>>,
) {
    val contributions: List<Contribution> get() = listOf(whole) + sourceParts.map(PartContribution<*>::contribution)

    fun <T : TimePoint<T>> passesAt(time: T, parts: List<PartContribution<T>>): List<PixelPass> =
        rule.shownAt(whole.passes, parts.coveringAt(time)?.contribution?.passes)

    fun audio(): List<AudioProcessorSpec> {
        val partSpans = shownParts.map { it.span }
        val wholeAudio = rule.wholeBesideParts(whole.audio) { it.outside(partSpans) }
        return wholeAudio + shownParts.flatMap { it.contribution.audio }
    }

    companion object {
        fun <S : ModuleState> of(module: EditModule<S>, document: VideoDocument, context: PlanContext): ModuleLayer {
            val parts = document.modules.stored.mapNotNull { entry ->
                val part = (entry.scope as? EditScope.Part)?.takeIf { entry.module.id == module.id }
                part?.let { PartContribution(it.source, Contribution(entry.contribute(context))) }
            }
            val shown = document.cuts.keptSections.associate { it.source to it.visible }
            val shownParts = parts.mapNotNull { part ->
                shown[part.span]?.let(context.timeline::resultInterval)?.let { PartContribution(it, part.contribution) }
            }
            val whole = module.contribute(document.modules.effective(module, EditScope.Whole), EditScope.Whole, context)
            return ModuleLayer(module.partRule, Contribution(whole), shownParts, parts)
        }
    }
}

private fun AudioProcessorSpec.outside(parts: List<TimeInterval<ResultTime>>): AudioProcessorSpec =
    when (this) {
        is AudioProcessorSpec.Ramp -> copy(excluded = excluded + parts)
        is AudioProcessorSpec.Stretch, is AudioProcessorSpec.Normalize, is AudioProcessorSpec.Duck -> this
    }

private fun <T : TimePoint<T>> List<PartContribution<T>>.coveringAt(time: T): PartContribution<T>? {
    val found = binarySearchBy(time) { it.span.start }
    return getOrNull(if (found >= 0) found else -found - 2)?.takeIf { time in it.span }
}
