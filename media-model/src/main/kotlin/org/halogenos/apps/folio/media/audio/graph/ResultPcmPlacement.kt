// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.media.audio.firstFrameAt
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.nearestFrame

sealed interface PcmPiece {
    data class Silence(val frames: Long) : PcmPiece

    data class Decoded(val first: Int, val frames: Int) : PcmPiece
}

class ResultPcmPlacement(private val plan: CutPlan, private val rate: SampleRate, first: Long) {
    var placed = first
        private set

    private var noneSinceResume = true

    fun place(bufferUs: Long, frames: Int): List<PcmPiece> = buildList {
        for (span in plan.spans) {
            val first = rate.firstFrameAt(span.start.us - bufferUs).coerceAtMost(frames.toLong())
            val end = rate.firstFrameAt(span.end.us - bufferUs).coerceAtMost(frames.toLong())
            if (end <= first) continue
            val source = SourceTime(bufferUs + rate.framesToUs(first))
            val target = rate.nearestFrame(plan.resultAt(source).us)
            check(noneSinceResume || target >= placed - OVERLAP_FRAMES_OF_MICROSECOND_TIMESTAMPS) {
                "Decoded audio overlaps audio placed before"
            }
            if (target > placed) {
                add(PcmPiece.Silence(target - placed))
                placed = target
            }
            val from = first + (placed - target)
            if (from < end) {
                add(PcmPiece.Decoded(from.toInt(), (end - from).toInt()))
                placed += end - from
                noneSinceResume = false
            }
        }
    }

    fun resume() {
        noneSinceResume = true
    }

    fun finish(): PcmPiece.Silence? {
        val end = rate.firstFrameAt(plan.duration.us)
        if (end <= placed) return null
        return PcmPiece.Silence(end - placed).also { placed = end }
    }

    private companion object {
        const val OVERLAP_FRAMES_OF_MICROSECOND_TIMESTAMPS = 1L
    }
}

fun CutPlan.seekPastRemoved(position: SourceTime, preroll: MediaDuration): SourceTime? {
    val kept = sourceAt(resultAt(position))
    return (kept.us - preroll.us).takeIf { it > position.us }?.let(::SourceTime)
}
