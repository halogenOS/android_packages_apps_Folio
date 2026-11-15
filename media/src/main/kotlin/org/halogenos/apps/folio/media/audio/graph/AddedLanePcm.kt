// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.firstFrameAt
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.nearestFrame

class AddedLanePcm(
    private val lane: AddedLane,
    format: DecodedPcmFormat,
    resultDuration: MediaDuration,
    graph: CoordinatedAudioGraph,
    firstLoop: Long = 0,
) {
    init {
        require(firstLoop >= 0) { "Loops are counted from zero, got $firstLoop" }
    }

    private val feed = LaneFeed(graph, GraphLane.ADDED, format)
    private val rate = format.pcm.rate
    private val resultFrames = rate.nearestFrame(resultDuration.us)
    private val loopDuration = lane.trimEnd - lane.trimStart
    private var loop = firstLoop

    val complete: Boolean get() = feed.position >= resultFrames

    suspend fun append(buffer: ByteBuffer, window: SourceWindow) {
        if (complete) return
        val first = rate.firstFrameAt(lane.trimStart.us - window.timeUs).coerceAtMost(window.frames.toLong())
        val end = rate.firstFrameAt(lane.trimEnd.us - window.timeUs).coerceAtMost(window.frames.toLong())
        if (first >= end) return
        val resultUs = lane.offset.us + Math.multiplyExact(loop, loopDuration.us) + window.timeUs +
            rate.framesToUs(first) - lane.trimStart.us
        val target = rate.nearestFrame(resultUs.coerceAtLeast(0))
        feed.silenceUntil(minOf(target, resultFrames))
        val sourceFirst = first + (feed.position - target).coerceIn(0, end - first)
        val frames = minOf(end - sourceFirst, resultFrames - feed.position)
        if (frames > 0) feed.decoded(buffer, window.offset, Math.toIntExact(sourceFirst), Math.toIntExact(frames))
    }

    fun nextLoop() {
        check(lane.loop) { "Only looping added audio starts another loop" }
        if (!complete) loop = Math.incrementExact(loop)
    }

    suspend fun finish() {
        feed.silenceUntil(resultFrames)
        feed.finish()
    }
}
