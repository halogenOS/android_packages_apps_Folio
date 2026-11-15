// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.audio.PreviewResultAudio
import org.halogenos.apps.folio.engine.preview.audio.PcmSinks
import org.halogenos.apps.folio.engine.preview.audio.deviceSinks
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.video.LaneGlSetup
import org.halogenos.apps.folio.engine.preview.video.PreviewSource
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.decode.CodecBudget

class EditorPreviewOpener(
    private val context: Context,
    private val availability: PreviewGlAvailability,
    private val codecs: CodecBudget,
    private val gl: LaneGlSetup,
    private val inputs: AudioInputReader,
    private val sinks: PcmSinks = deviceSinks,
) {
    fun <T : TimePoint<T>> open(
        scope: CoroutineScope,
        source: PreviewSource,
        initial: T,
        positions: PlanPositions<T>,
        plan: RenderPlan<*>,
    ): StateFlow<PreviewClocks?> = flow {
        val start = positions.sourceOf(initial)
        if (!availability.available()) return@flow emit(playerClocks(source.uri, start, positions, plan))
        val audio = PreviewResultAudio(context, source.uri, source.audio, codecs, inputs)
        val engine = GlPreviewEngine(context, source, start, positions, plan, codecs, gl, availability, audio, sinks)
        emit(PreviewClocks(engine, zoom = engine))
        engine.start()
        engine.state.first { it.health.failedOnGl }
        val reached = engine.readClock()
        val reachedPositions = engine.positions
        val latestPlan = engine.plan
        engine.releaseAndJoin()
        emit(playerClocks(source.uri, reached, reachedPositions, latestPlan))
    }.stateIn(scope, SharingStarted.Eagerly, initialValue = null)

    private fun playerClocks(source: Uri, at: SourceTime, positions: PlanPositions<*>, plan: RenderPlan<*>) =
        PreviewClocks(PlayerPreviewEngine(context, source, at, positions, plan), zoom = null)

    private val TransportHealth.failedOnGl: Boolean
        get() = (this as? TransportHealth.Failed)?.reason is TransportFailure.Gl
}
