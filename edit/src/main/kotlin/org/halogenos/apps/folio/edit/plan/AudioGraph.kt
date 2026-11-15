// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.ResultTimeline

@Serializable
data class OriginalLane(val processors: List<AudioProcessorSpec>)

@Serializable
data class AddedLane(
    val input: InputRef,
    val trimStart: MediaDuration,
    val trimEnd: MediaDuration,
    val offset: ResultTime,
    val loop: Boolean,
    val processors: List<AudioProcessorSpec>,
) : AudioGraphEdit {
    init {
        require(trimEnd > trimStart) { "Invalid added audio placement" }
    }

    override fun applyTo(graph: AudioGraphDraft): AudioGraphDraft = graph.copy(added = this)
}

data object AddedLaneSlot : ExclusiveSlot

data class AudioGraphDraft(val original: OriginalLane?, val added: AddedLane? = null) {
    val graph: AudioGraphSpec? get() = if (original == null && added == null) null else AudioGraphSpec(original, added)
}

@Serializable
data class AudioGraphSpec(
    val original: OriginalLane?,
    val added: AddedLane?,
    val master: List<AudioProcessorSpec> = emptyList(),
) {
    init {
        require(original != null || added != null) { "An audio graph mixes at least one lane" }
    }

    val identity: Boolean get() = original?.processors?.isEmpty() == true && added == null && master.isEmpty()
}

interface AudioGraphEdit : PlanPart {
    fun applyTo(graph: AudioGraphDraft): AudioGraphDraft?
}

interface MasterPart : PlanPart {
    fun resolve(graph: AudioGraphSpec, timeline: ResultTimeline, loudness: LoudnessLookup): AudioProcessorSpec
}

@Serializable
sealed interface Loudness {
    @Serializable
    data object Pending : Loudness

    @Serializable
    data class Measured(val gain: Decibels) : Loudness
}

val Loudness.amplitude: Float
    get() = when (this) {
        Loudness.Pending -> 1f
        is Loudness.Measured -> gain.amplitude
    }

fun interface LoudnessLookup {
    fun loudnessOf(timeline: ResultTimeline, audio: AudioGraphSpec): Loudness

    companion object {
        val PENDING = LoudnessLookup { _, _ -> Loudness.Pending }
    }
}
