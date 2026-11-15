// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.util.EnumSet
import org.halogenos.apps.folio.dsp.audio.MixerLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.media.audio.PcmFormat

enum class GraphLane(internal val mixerLane: MixerLane) {
    ORIGINAL(MixerLane(0)) {
        override fun processorsIn(spec: AudioGraphSpec): List<AudioProcessorSpec>? = spec.original?.processors
    },
    ADDED(MixerLane(1)) {
        override fun processorsIn(spec: AudioGraphSpec): List<AudioProcessorSpec>? = spec.added?.processors
    },
    ;

    abstract fun processorsIn(spec: AudioGraphSpec): List<AudioProcessorSpec>?
}

data class LaneFormats(val original: PcmFormat?, val added: PcmFormat?) {
    init {
        require(original != null || added != null) { "An audio graph reads at least one lane" }
    }

    val output: PcmFormat get() = original ?: checkNotNull(added)

    operator fun get(lane: GraphLane): PcmFormat? = when (lane) {
        GraphLane.ORIGINAL -> original
        GraphLane.ADDED -> added
    }
}

internal val AudioGraphSpec.lanes: Set<GraphLane>
    get() = GraphLane.entries.filterTo(EnumSet.noneOf(GraphLane::class.java)) { it.processorsIn(this) != null }

val AudioGraphSpec.stretches: List<AudioProcessorSpec.Stretch>
    get() = original?.processors.orEmpty().filterIsInstance<AudioProcessorSpec.Stretch>()

internal val AudioGraphSpec.ducking: Gain?
    get() {
        val ducks = added?.processors.orEmpty().filterIsInstance<AudioProcessorSpec.Duck>()
        require(ducks.size <= 1) { "Added audio is ducked by one strength" }
        return ducks.singleOrNull()?.strength
    }
