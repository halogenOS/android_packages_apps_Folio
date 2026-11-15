// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.audio

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm

interface ResultAudioOutput {
    fun open(format: PcmFormat)

    suspend fun write(pcm: ResultPcm)
}

fun interface ResultAudio {
    suspend fun render(timeline: ResultTimeline, graph: AudioGraphSpec, start: ResultTime, output: ResultAudioOutput)
}

fun interface LiveResultAudio {
    suspend fun renderLive(
        timeline: ResultTimeline,
        graph: StateFlow<AudioGraphSpec>,
        start: ResultTime,
        output: ResultAudioOutput,
    )
}
