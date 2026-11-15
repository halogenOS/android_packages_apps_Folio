// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.util.EnumMap
import java.util.EnumSet
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm

class CoordinatedAudioGraph(private val graph: AudioGraph, private val write: suspend (ResultPcm) -> Unit) :
    AutoCloseable {
    private val pending = AtomicReference<AudioGraphSpec?>(null)
    private val turn = Mutex()
    private val revisions = MutableStateFlow(0L)
    private val reached = EnumMap<GraphLane, ResultTime>(GraphLane::class.java)
    private val finished = EnumSet.noneOf(GraphLane::class.java)

    val output: PcmFormat get() = graph.output

    fun firstFrameOf(lane: GraphLane): FrameCount = graph.firstFrameOf(lane)

    fun update(spec: AudioGraphSpec) = pending.set(spec)

    suspend fun process(lane: GraphLane, block: FloatPcm, start: FrameCount) {
        val format = graph.formatOf(lane)
        val startTime = format.timeOf(start)
        while (true) {
            val waitingFor = turn.withLock {
                applyPending()
                if (!mayRunAt(lane, startTime)) return@withLock revisions.value
                graph.process(lane, block).forEach { write(it) }
                reached[lane] = format.timeOf(FrameCount(start.value + block.frames))
                revisions.value += 1
                null
            } ?: return
            revisions.first { it > waitingFor }
        }
    }

    suspend fun finishLane(lane: GraphLane) = turn.withLock {
        applyPending()
        check(finished.add(lane)) { "The $lane lane finished already" }
        graph.finishLane(lane).forEach { write(it) }
        revisions.value += 1
    }

    suspend fun finish() = turn.withLock {
        applyPending()
        check(finished == graph.lanes) { "The audio graph finishes after each of its lanes" }
        graph.finish().forEach { write(it) }
    }

    override fun close() = graph.close()

    private fun applyPending() {
        pending.getAndSet(null)?.let(graph::update)
    }

    private fun mayRunAt(lane: GraphLane, start: ResultTime): Boolean =
        (graph.lanes - lane).all { other ->
            other in finished || start <= (reached[other] ?: graph.start) + LANE_SKEW_OF_TWO_BLOCKS
        }

    private companion object {
        val LANE_SKEW_OF_TWO_BLOCKS = PCM_BLOCK_AS_LONG_AS_A_VIDEO_FRAME_AT_50_FPS * 2
    }
}
