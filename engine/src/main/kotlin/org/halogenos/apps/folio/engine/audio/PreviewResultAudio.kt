// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.audio.graph.TerminalSilence
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority

internal class PreviewResultAudio(
    private val context: Context,
    private val source: Uri,
    private val track: SourceAudioTrack?,
    private val budget: CodecBudget,
    private val inputs: AudioInputReader,
) : LiveResultAudio {
    private val reading = Mutex()
    private var decoded: DecodedResultAudio? = null

    override suspend fun renderLive(
        timeline: ResultTimeline,
        graph: StateFlow<AudioGraphSpec>,
        start: ResultTime,
        output: ResultAudioOutput,
    ) = decodedAudio().renderLive(timeline, graph, start, output)

    private suspend fun decodedAudio(): DecodedResultAudio = reading.withLock {
        decoded ?: DecodedResultAudio(
            context,
            source,
            track,
            budget,
            inputs,
            CodecPriority.PREVIEW,
            TerminalSilence.THROUGH_RESULT,
            decodedSource = null,
        ).also { decoded = it }
    }
}
