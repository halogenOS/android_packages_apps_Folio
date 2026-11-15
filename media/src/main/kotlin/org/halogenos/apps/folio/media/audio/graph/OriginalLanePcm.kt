// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow

enum class TerminalSilence {
    WHEN_EMPTY {
        override fun padsAfter(emitted: Boolean): Boolean = !emitted
    },
    THROUGH_RESULT {
        override fun padsAfter(emitted: Boolean): Boolean = true
    },
    ;

    abstract fun padsAfter(emitted: Boolean): Boolean
}

internal interface LanePlacement : AutoCloseable {
    suspend fun append(buffer: ByteBuffer, window: SourceWindow)

    fun resume()

    suspend fun finish()

    override fun close() = Unit
}

class OriginalLanePcm(
    timeline: ResultTimeline,
    format: DecodedPcmFormat,
    spec: AudioGraphSpec,
    graph: CoordinatedAudioGraph,
    silence: TerminalSilence,
) : AutoCloseable {
    private val plan = timeline.plan
    private val feed = LaneFeed(graph, GraphLane.ORIGINAL, format)
    private val placement = if (timeline.spans.all { it.rate == Rate.NORMAL }) {
        CutPlacement(plan, format, feed, silence)
    } else {
        SpeedPlacement(timeline, format, spec.stretches, feed, silence)
    }

    suspend fun append(buffer: ByteBuffer, window: SourceWindow) = placement.append(buffer, window)

    fun resume() = placement.resume()

    fun seekPastRemoved(position: SourceTime, preroll: MediaDuration): SourceTime? =
        plan.seekPastRemoved(position, preroll)

    suspend fun finish() {
        placement.finish()
        feed.finish()
    }

    override fun close() = placement.close()
}

private class CutPlacement(
    plan: CutPlan,
    format: DecodedPcmFormat,
    private val feed: LaneFeed,
    private val silence: TerminalSilence,
) : LanePlacement {
    private val placement = ResultPcmPlacement(plan, format.pcm.rate, feed.position)

    override suspend fun append(buffer: ByteBuffer, window: SourceWindow) {
        for (piece in placement.place(window.timeUs, window.frames)) {
            when (piece) {
                is PcmPiece.Silence -> feed.silence(piece.frames)
                is PcmPiece.Decoded -> feed.decoded(buffer, window.offset, piece.first, piece.frames)
            }
        }
    }

    override fun resume() = placement.resume()

    override suspend fun finish() {
        if (silence.padsAfter(feed.emitted)) placement.finish()?.let { feed.silence(it.frames) }
    }
}
