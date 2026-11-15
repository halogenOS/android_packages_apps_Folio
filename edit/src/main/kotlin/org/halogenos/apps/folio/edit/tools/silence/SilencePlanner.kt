// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.silence

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.analysis.RmsWindows
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.video.RemoveBlocker
import org.halogenos.apps.folio.edit.video.RemoveResult
import org.halogenos.apps.folio.edit.video.SplitBlocker
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.VideoCuts

data class SilenceSettings(
    val threshold: Decibels = DEFAULT_THRESHOLD,
    val minimumLength: MediaDuration = DEFAULT_MINIMUM_LENGTH,
) {
    init {
        require(threshold in THRESHOLD_RANGE) { "A threshold lies in $THRESHOLD_RANGE" }
        require(minimumLength in LENGTH_RANGE) { "A minimum length lies in $LENGTH_RANGE" }
    }

    companion object {
        val THRESHOLD_RANGE = Decibels.of(-60)..Decibels.of(-20)
        val LENGTH_RANGE = MediaDuration.ofMilliseconds(500)..MediaDuration.ofSeconds(5)
        val DEFAULT_THRESHOLD = Decibels.of(-45)
        val DEFAULT_MINIMUM_LENGTH = MediaDuration.ofSeconds(1)
    }
}

enum class SilenceBlocker {
    NO_SILENT_PARTS,
    NO_SOUND_IN_KEPT_PARTS,
}

sealed interface SilencePlan {
    data class Proposed(val proposals: List<SourceInterval>) : SilencePlan

    data class Blocked(val blocker: SilenceBlocker) : SilencePlan
}

sealed interface SilenceApplyBlocker {
    data class SplitRefused(val blocker: SplitBlocker) : SilenceApplyBlocker

    data object ProposalOutsideParts : SilenceApplyBlocker

    data class RemovalRefused(val blocker: RemoveBlocker) : SilenceApplyBlocker

    data object NoFrameKept : SilenceApplyBlocker
}

sealed interface SilenceApplyResult {
    data class Applied(val document: VideoDocument) : SilenceApplyResult

    data class Blocked(val blocker: SilenceApplyBlocker) : SilenceApplyResult
}

object SilencePlanner {
    fun propose(rms: RmsWindows, cuts: VideoCuts, frames: FrameIndex, settings: SilenceSettings): SilencePlan {
        val quiet = quietIntervals(rms, cuts, settings)
        val kept = cuts.keptSections
        val proposals = kept.flatMap { section ->
            quiet.mapNotNull { quietPart ->
                quietPart.intersection(section.visible)?.onFrames(frames, cuts.sourceEnd, section.visible.end)
            }
        }.distinct().sortedWith(compareBy(SourceInterval::start, SourceInterval::end))
        return when {
            kept.all { section -> section.visible in proposals } ->
                SilencePlan.Blocked(SilenceBlocker.NO_SOUND_IN_KEPT_PARTS)
            proposals.isEmpty() -> SilencePlan.Blocked(SilenceBlocker.NO_SILENT_PARTS)
            else -> SilencePlan.Proposed(proposals)
        }
    }

    fun apply(document: VideoDocument, plan: SilencePlan.Proposed, frames: FrameIndex): SilenceApplyResult {
        val split = newBoundaries(document.cuts, plan.proposals).fold(document) { next, boundary ->
            when (val cut = next.cuts.splitAt(frames, boundary)) {
                is SplitResult.Splits -> next.split(cut)
                is SplitResult.Blocked ->
                    return SilenceApplyResult.Blocked(SilenceApplyBlocker.SplitRefused(cut.blocker))
            }
        }
        val removed = plan.proposals.fold(split) { next, proposal ->
            val section = next.cuts.keptSections.singleOrNull { it.visible == proposal }
                ?: return SilenceApplyResult.Blocked(SilenceApplyBlocker.ProposalOutsideParts)
            when (val removal = next.cuts.remove(section.source, frames)) {
                is RemoveResult.Removed -> next.copy(cuts = removal.cuts)
                is RemoveResult.Blocked ->
                    return SilenceApplyResult.Blocked(SilenceApplyBlocker.RemovalRefused(removal.blocker))
            }
        }
        if (!removed.cuts.hasFrames(frames)) return SilenceApplyResult.Blocked(SilenceApplyBlocker.NoFrameKept)
        return SilenceApplyResult.Applied(removed)
    }

    private fun quietIntervals(rms: RmsWindows, cuts: VideoCuts, settings: SilenceSettings): List<SourceInterval> {
        if (rms.meanSquares.isEmpty()) return listOf(SourceInterval(SourceTime.START, cuts.sourceEnd))
        val threshold = settings.threshold.powerRatio
        val runs = mutableListOf<IntRange>()
        var start: Int? = null
        for (index in 0..rms.meanSquares.size) {
            val silent = index < rms.meanSquares.size && rms.meanSquares[index] < threshold
            val runStart = start
            if (silent && runStart == null) start = index
            if (!silent && runStart != null) {
                runs += runStart until index
                start = null
            }
        }
        return runs.mapNotNull { run ->
            val first = SourceTime.START + RmsWindows.WINDOW * run.first.toLong()
            val last = minOf(SourceTime.START + RmsWindows.WINDOW * (run.last + 1L), cuts.sourceEnd)
            if (first < cuts.sourceEnd && last - first >= settings.minimumLength) SourceInterval(first, last) else null
        }
    }

    private fun SourceInterval.onFrames(frames: FrameIndex, end: SourceTime, keptEnd: SourceTime): SourceInterval? {
        val first = minOf(frames.editBoundary(start, end), keptEnd)
        val last = minOf(frames.editBoundary(this.end, end), keptEnd)
        return if (last > first) SourceInterval(first, last) else null
    }

    private fun newBoundaries(cuts: VideoCuts, proposals: List<SourceInterval>): List<SourceTime> =
        proposals.flatMap { listOf(it.start, it.end) }.distinct().sorted()
            .filter { it != cuts.start && it != cuts.end && it !in cuts.splits }
}
