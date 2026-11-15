// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.music

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ReadsInputs
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AddedLaneSlot
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.FadedPart
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.plan.gained
import org.halogenos.apps.folio.edit.tools.audio.AudioLevel
import org.halogenos.apps.folio.edit.tools.audio.levelRamps
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.MediaDurationSerializer
import org.halogenos.apps.folio.edit.video.ResultTimeSerializer

@Serializable
data class AddedAudio(
    val input: InputRef,
    @Serializable(with = MediaDurationSerializer::class) val length: MediaDuration,
    @Serializable(with = MediaDurationSerializer::class) val trimEnd: MediaDuration,
    @Required @Serializable(with = MediaDurationSerializer::class) val trimStart: MediaDuration = MediaDuration.ZERO,
    @Required @Serializable(with = ResultTimeSerializer::class) val offset: ResultTime = ResultTime.START,
    @Required val loop: Boolean = false,
    @Required val level: AudioLevel = AudioLevel(),
    @Required val ducking: Gain = Gain.SILENT,
    @Required val replacesOriginal: Boolean = false,
) {
    init {
        require(ducking <= Gain.UNITY) { "Ducking reaches up to unity" }
        require(!length.isZero && trimEnd > trimStart && trimEnd <= length) { "The trim lies inside the added audio" }
        require(offset.us <= Long.MAX_VALUE - (trimEnd - trimStart).us) { "The added audio ends after the last time" }
    }

    fun withTrimStart(trim: MediaDuration) = copy(trimStart = minOf(trim, trimEnd - SHORTEST_CLIP))

    fun withTrimEnd(trim: MediaDuration) = copy(trimEnd = trim.coerceIn(trimStart + SHORTEST_CLIP, length))

    fun withOffset(start: ResultTime, resultEnd: ResultTime) = copy(offset = minOf(start, resultEnd - SHORTEST_CLIP))

    fun clip(resultEnd: ResultTime): ResultInterval? {
        if (offset >= resultEnd) return null
        val end = if (loop) resultEnd else minOf(resultEnd, offset + (trimEnd - trimStart))
        return ResultInterval(offset, end)
    }
}

private val SHORTEST_CLIP = MediaDuration(1)

@Serializable
data class MusicState(@Required val added: AddedAudio? = null) : ModuleState, ReadsInputs {
    override val inputs: List<InputRef> get() = listOfNotNull(added?.input)
}

object MusicModule : EditModule<MusicState> {
    override val id = ModuleId("music.added")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<MusicState>()
    override val default = MusicState()
    override val fills = setOf(AddedLaneSlot)

    override fun contribute(state: MusicState, scope: EditScope, context: PlanContext): List<PlanPart> {
        val added = state.added ?: return emptyList()
        val duck = listOfNotNull(added.ducking.takeUnless(Gain::silent)?.let(AudioProcessorSpec::Duck))
        val lane = AddedLane(added.input, added.trimStart, added.trimEnd, added.offset, added.loop, duck)
        val music = added.clip(context.timeline.end)?.let { AddedLevel(lane, it, added.level) } ?: lane
        val silenced = context.timeline.whole.gained(GainRamp.steady(Gain.SILENT)).takeIf { added.replacesOriginal }
        return listOfNotNull(music, silenced)
    }
}

data class AddedLevel(val lane: AddedLane, override val range: ResultInterval, val level: AudioLevel) : FadedPart {
    override val fades: Fades get() = level.fades

    override fun shown(fades: Fades): List<PlanPart> =
        listOf(lane.copy(processors = levelRamps(range, level.volume, fades) + lane.processors))
}
