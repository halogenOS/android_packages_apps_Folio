// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.engine.audio.LiveResultAudio
import org.halogenos.apps.folio.engine.audio.ResultAudioOutput
import org.halogenos.apps.folio.engine.preview.playback.PlaybackClock
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class AudioLane(
    context: Context,
    private val audio: LiveResultAudio,
    private val sinks: PcmSinks = deviceSinks,
    pause: () -> Unit,
) {
    private val gate = AudioFocusGate(context, pause, ::duck)
    private val plays = Mutex()
    private var play: Job? = null
    @Volatile private var graph: MutableStateFlow<AudioGraphSpec>? = null
    @Volatile private var ducked = false
    @Volatile private var sink: PcmSink? = null
    private val mutableHealth = MutableStateFlow<AudioHealth>(AudioHealth.Playable)

    val health: StateFlow<AudioHealth> = mutableHealth.asStateFlow()

    fun acquireFocus(): Boolean = gate.acquire()

    fun play(scope: CoroutineScope, timeline: ResultTimeline, spec: AudioGraphSpec?, start: ResultTime): PlaybackClock {
        play?.cancel()
        sink?.pause()
        val clock = PlaybackClock(start, SystemMonotonicClock, waitsForAudio = spec != null)
        mutableHealth.value = AudioHealth.Playable
        graph = spec?.let(::MutableStateFlow)?.also { current ->
            play = scope.launch(Dispatchers.IO) { render(timeline, current, start, clock) }
        }
        return clock
    }

    fun applyGraph(spec: AudioGraphSpec) {
        graph?.value = spec
    }

    fun stop() {
        play?.cancel()
        sink?.pause()
        gate.release()
    }

    suspend fun join() {
        play?.join()
    }

    private fun duck(ducked: Boolean) {
        this.ducked = ducked
        sink?.duck(ducked)
    }

    private suspend fun render(
        timeline: ResultTimeline,
        graph: StateFlow<AudioGraphSpec>,
        start: ResultTime,
        clock: PlaybackClock,
    ) = plays.withLock {
        val output = PlayedAudio(start, clock)
        try {
            audio.renderLive(timeline, graph, start, output)
            output.finish()
            awaitCancellation()
        } catch (failure: DecodeFailure) {
            mutableHealth.value = AudioHealth.Failed(failure)
        } finally {
            clock.dropAudio()
            output.close()
        }
    }

    private inner class PlayedAudio(private val start: ResultTime, private val clock: PlaybackClock) :
        ResultAudioOutput {
        private var playback: BufferedPcmPlayback? = null

        override fun open(format: PcmFormat) {
            check(playback == null) { "The result audio opens its output once" }
            val opened = sinks.open(format).also { sink = it }
            opened.duck(ducked)
            playback = BufferedPcmPlayback(opened, format, format.frameNearest(start), clock)
        }

        override suspend fun write(pcm: ResultPcm) =
            checkNotNull(playback) { "Result PCM arrived before its output" }.write(pcm)

        fun finish() = checkNotNull(playback) { "The result audio ended without an output" }.finish()

        fun close() {
            sink?.close()
            sink = null
        }
    }
}
