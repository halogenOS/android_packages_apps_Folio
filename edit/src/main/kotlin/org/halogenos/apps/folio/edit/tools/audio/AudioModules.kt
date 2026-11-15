// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.audio

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.AudioGraphDraft
import org.halogenos.apps.folio.edit.plan.AudioGraphEdit
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.MasterPart
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.plan.gainedUntil
import org.halogenos.apps.folio.edit.video.ResultTimeline

@Serializable
data class AudioVolumeState(@Required val level: AudioLevel = AudioLevel(), @Required val muted: Boolean = false) :
    ModuleState {
    val applied: Gain get() = if (muted) Gain.SILENT else level.volume

    val silent: Boolean get() = applied.silent
}

@Serializable
data class AudioJoinsState(@Required val smooth: Boolean = true) : ModuleState

@Serializable
data class AudioNormalizeState(@Required val on: Boolean = false) : ModuleState

@Serializable
data class RemoveAudioState(@Required val removed: Boolean = false) : ModuleState

data object AudioRemoved : AudioGraphEdit {
    override fun applyTo(graph: AudioGraphDraft): AudioGraphDraft? = null
}

data object LoudnessNormalized : MasterPart {
    override fun resolve(graph: AudioGraphSpec, timeline: ResultTimeline, loudness: LoudnessLookup) =
        AudioProcessorSpec.Normalize(loudness.loudnessOf(timeline, graph))
}

object AudioVolumeModule : EditModule<AudioVolumeState> {
    override val id = ModuleId("audio.volume")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<AudioVolumeState>()
    override val default = AudioVolumeState()

    override fun contribute(state: AudioVolumeState, scope: EditScope, context: PlanContext): List<PlanPart> {
        val ranges = when (scope) {
            EditScope.Whole -> listOf(context.timeline.whole)
            is EditScope.Part -> context.resultRangesOf(scope.source)
        }
        return ranges.map { LevelOver(it, state.applied, state.level.fades) }
    }
}

object AudioJoinsModule : EditModule<AudioJoinsState> {
    private val JOIN_RAMP = MediaDuration(4_000)

    override val id = ModuleId("audio.joins")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<AudioJoinsState>()
    override val default = AudioJoinsState()

    override fun contribute(state: AudioJoinsState, scope: EditScope, context: PlanContext): List<PlanPart> {
        if (!state.smooth) return emptyList()
        return context.timeline.spans.zipWithNext().flatMap { (earlier, later) ->
            if (earlier.source.end == later.source.start) return@flatMap emptyList()
            val ramp = minOf(JOIN_RAMP, earlier.resultDuration / 2, later.resultDuration / 2)
            val join = later.resultStart
            listOfNotNull(
                (join - ramp).gainedUntil(join, GainRamp.FADE_OUT),
                join.gainedUntil(join + ramp, GainRamp.FADE_IN),
            )
        }
    }
}

object AudioNormalizeModule : EditModule<AudioNormalizeState> {
    override val id = ModuleId("audio.normalize")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<AudioNormalizeState>()
    override val default = AudioNormalizeState()

    override fun contribute(state: AudioNormalizeState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(LoudnessNormalized.takeIf { state.on })
}

object RemoveAudioModule : EditModule<RemoveAudioState> {
    override val id = ModuleId("audio.removeAudio")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<RemoveAudioState>()
    override val default = RemoveAudioState()

    override fun contribute(state: RemoveAudioState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(AudioRemoved.takeIf { state.removed })
}
