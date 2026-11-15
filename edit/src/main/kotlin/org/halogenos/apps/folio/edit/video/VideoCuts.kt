// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime

data class VideoSection(val source: SourceInterval, val visible: SourceInterval, val removed: Boolean)

const val MAX_CUTS = 2_000

enum class SplitBlocker {
    TOO_MANY_CUTS,
    AT_CUT,
    AT_OUTER_END,
    IN_REMOVED,
    OUTSIDE_KEPT,
}

sealed interface SplitResult {
    data class Splits internal constructor(val at: SourceTime) : SplitResult

    data class Blocked(val blocker: SplitBlocker) : SplitResult
}

enum class CutsMismatch {
    OTHER_DURATION,
    NO_FRAME_KEPT,
    CUT_BETWEEN_FRAMES,
}

enum class TrimBlocker {
    BEYOND_VIDEO,
    EMPTY,
    KEEPS_NO_PART,
    KEEPS_NO_FRAME,
}

sealed interface TrimResult {
    data class Trimmed(val cuts: VideoCuts) : TrimResult

    data class Blocked(val blocker: TrimBlocker) : TrimResult
}

enum class RemoveBlocker {
    NOT_A_KEPT_PART,
    LAST_KEPT_PART,
    KEEPS_NO_FRAME,
}

sealed interface RemoveResult {
    data class Removed(val cuts: VideoCuts) : RemoveResult

    data class Blocked(val blocker: RemoveBlocker) : RemoveResult
}

@Serializable
data class VideoCuts(
    @Serializable(with = MediaDurationSerializer::class) val duration: MediaDuration,
    @Required @Serializable(with = SourceTimeSerializer::class) val start: SourceTime = SourceTime.START,
    @Required @Serializable(with = SourceTimeSerializer::class) val end: SourceTime = SourceTime.START + duration,
    @Required val splits: List<@Serializable(with = SourceTimeSerializer::class) SourceTime> = emptyList(),
    @Required
    @Serializable(with = SourceIntervalSetSerializer::class)
    val removed: Set<SourceInterval> = emptySet(),
) {
    val sourceEnd: SourceTime get() = SourceTime.START + duration

    val parts: List<SourceInterval> by lazy { boundaries.zipWithNext { first, last -> SourceInterval(first, last) } }

    val sections: List<VideoSection> by lazy {
        val bounds = SourceInterval(start, end)
        parts.mapNotNull { part -> part.intersection(bounds)?.let { VideoSection(part, it, part in removed) } }
    }

    init {
        require(!duration.isZero && end <= sourceEnd && start < end) { "Invalid trim: $this" }
        require(splits.zipWithNext().all { (earlier, later) -> earlier < later }) { "Cuts must be ascending" }
        require(splits.all { it > SourceTime.START && it < sourceEnd }) { "Cuts must lie inside the video" }
        require(removed.all(::hasPart)) { "Only parts between cuts can be removed" }
        require(sections.any { !it.removed }) { "Cuts must keep a part" }
    }

    val boundaries: List<SourceTime> get() = listOf(SourceTime.START) + splits + sourceEnd

    val keptSections: List<VideoSection> get() = sections.filterNot(VideoSection::removed)

    val changed: Boolean
        get() = start != SourceTime.START || end != sourceEnd || splits.isNotEmpty() || removed.isNotEmpty()

    val resultDuration: MediaDuration
        get() = keptSections.fold(MediaDuration.ZERO) { total, section -> total + section.visible.duration }

    val removedDuration: MediaDuration get() = duration - resultDuration

    fun hasFrames(frames: FrameIndex): Boolean =
        CutPlan.from(this).spans.any { span -> frames.atOrAfter(span.start)?.time?.let { it in span } == true }

    fun mismatchWith(facts: SourceFacts): CutsMismatch? =
        when {
            duration != facts.duration -> CutsMismatch.OTHER_DURATION
            !hasFrames(facts.frames) -> CutsMismatch.NO_FRAME_KEPT
            splits.any { facts.frames.editBoundary(it, sourceEnd) != it } -> CutsMismatch.CUT_BETWEEN_FRAMES
            else -> null
        }

    fun splitAt(frames: FrameIndex, position: SourceTime): SplitResult {
        val at = frames.editBoundary(position, sourceEnd)
        return splitBlocker(frames, at)?.let(SplitResult::Blocked) ?: SplitResult.Splits(at)
    }

    fun split(cut: SplitResult.Splits): VideoCuts = copy(splits = (splits + cut.at).sorted())

    fun partAt(time: SourceTime): SourceInterval {
        require(time < sourceEnd) { "${time.us} lies outside the video" }
        val found = splits.binarySearch(time)
        val index = if (found >= 0) found + 1 else -found - 1
        return SourceInterval(boundary(index), boundary(index + 1))
    }

    fun hasPart(interval: SourceInterval): Boolean = interval.start < sourceEnd && partAt(interval.start) == interval

    fun trim(start: SourceTime, end: SourceTime, frames: FrameIndex): TrimResult {
        if (end > sourceEnd) return TrimResult.Blocked(TrimBlocker.BEYOND_VIDEO)
        if (start >= end) return TrimResult.Blocked(TrimBlocker.EMPTY)
        val bounds = SourceInterval(start, end)
        val keepsPart = parts.any { it !in removed && it.intersection(bounds) != null }
        if (!keepsPart) return TrimResult.Blocked(TrimBlocker.KEEPS_NO_PART)
        val trimmed = copy(start = start, end = end)
        if (!trimmed.hasFrames(frames)) return TrimResult.Blocked(TrimBlocker.KEEPS_NO_FRAME)
        return TrimResult.Trimmed(trimmed)
    }

    fun remove(part: SourceInterval, frames: FrameIndex): RemoveResult {
        if (keptSections.none { it.source == part }) return RemoveResult.Blocked(RemoveBlocker.NOT_A_KEPT_PART)
        if (keptSections.size == 1) return RemoveResult.Blocked(RemoveBlocker.LAST_KEPT_PART)
        val remaining = copy(removed = removed + part)
        if (!remaining.hasFrames(frames)) return RemoveResult.Blocked(RemoveBlocker.KEEPS_NO_FRAME)
        return RemoveResult.Removed(remaining)
    }

    fun restore(part: SourceInterval): VideoCuts = copy(removed = removed - part)

    private fun boundary(index: Int): SourceTime =
        if (index == 0) SourceTime.START else splits.getOrElse(index - 1) { sourceEnd }

    private fun splitBlocker(frames: FrameIndex, at: SourceTime): SplitBlocker? {
        if (splits.size >= MAX_CUTS) return SplitBlocker.TOO_MANY_CUTS
        if (splits.binarySearch(at) >= 0) return SplitBlocker.AT_CUT
        if (at == start || at == end) return SplitBlocker.AT_OUTER_END
        if (at < start || at > end) return SplitBlocker.OUTSIDE_KEPT
        val part = partAt(at)
        if (part in removed) return SplitBlocker.IN_REMOVED
        val keptStart = maxOf(part.start, start)
        val previousFrame = frames.at(at - MediaDuration(1)).time
        return when {
            previousFrame >= keptStart && previousFrame < at -> null
            keptStart == start -> SplitBlocker.AT_OUTER_END
            else -> SplitBlocker.AT_CUT
        }
    }
}

data class CutPlan(val spans: List<SourceInterval>) {
    init {
        require(spans.isNotEmpty()) { "A cut plan keeps a span" }
        require(spans.zipWithNext().all { (earlier, later) -> earlier.end <= later.start }) { "Spans must be ordered" }
    }

    private val resultStarts = spans.runningFold(ResultTime.START) { total, span -> total + span.duration }

    val duration: MediaDuration get() = resultStarts.last() - ResultTime.START

    fun sourceAt(result: ResultTime): SourceTime {
        val clamped = minOf(result, resultStarts.last())
        val found = resultStarts.binarySearch(clamped)
        val index = if (found >= 0) found else -found - 2
        val span = spans.getOrNull(index) ?: return spans.last().end
        return span.start + (clamped - resultStarts[index])
    }

    fun resultAt(source: SourceTime): ResultTime {
        val found = spans.binarySearchBy(source) { it.end }
        val index = if (found >= 0) found + 1 else -found - 1
        val span = spans.getOrNull(index) ?: return resultStarts.last()
        return resultStarts[index] + if (source > span.start) source - span.start else MediaDuration.ZERO
    }

    fun reviewSourceAt(result: ResultTime): SourceTime =
        if (result >= resultStarts.last()) spans.last().end - MediaDuration(1) else sourceAt(result)

    companion object {
        fun from(cuts: VideoCuts): CutPlan = CutPlan(cuts.keptSections.map(VideoSection::visible).joinedWhereTouching())
    }
}

internal fun List<SourceInterval>.joinedWhereTouching(): List<SourceInterval> =
    fold(mutableListOf()) { joined, interval ->
        val last = joined.lastOrNull()
        if (last?.end == interval.start) joined[joined.lastIndex] = SourceInterval(last.start, interval.end)
        else joined += interval
        joined
    }
