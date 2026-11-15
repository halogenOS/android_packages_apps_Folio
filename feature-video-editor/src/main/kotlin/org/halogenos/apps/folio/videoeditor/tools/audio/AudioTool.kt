// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.MutableStateFlow
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.tools.audio.AudioJoinsModule
import org.halogenos.apps.folio.edit.tools.audio.AudioNormalizeModule
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeModule
import org.halogenos.apps.folio.edit.tools.audio.RemoveAudioModule
import org.halogenos.apps.folio.edit.video.AudioEditBlocker
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.InfoLine
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark
import org.halogenos.apps.folio.videoeditor.tools.AudioEditToolBlocker
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.LaneProvider
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.TrackChoice
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.partsWithOwnState

internal object AudioToolKey : ToolKey

internal class AudioTool(private val waveform: OriginalAudioWaveform) : VideoTool {
    private val chosenTrack = MutableStateFlow(0)
    private val original = TrackChoice(
        R.string.video_audio_original,
        pinnedRow = { host -> if (host.facts.hasAudio) MuteChip(host) },
        panel = { host -> OriginalTrackPanel(host) },
    )

    override val key = AudioToolKey
    override val tab = TabDescriptor(R.string.video_audio_tab, AppIcon.AUDIO)
    override val modules = listOf(AudioVolumeModule, AudioJoinsModule, AudioNormalizeModule, RemoveAudioModule)

    override fun availability(context: ToolContext): Availability = when {
        context.saveBusy -> Availability.Restricted
        context.facts.audioEditBlocker() == AudioEditBlocker.SEVERAL_TRACKS ->
            Availability.Unavailable(AudioEditToolBlocker(AudioEditBlocker.SEVERAL_TRACKS))
        else -> Availability.Available
    }

    override fun contributions(context: ToolContext) = ToolContributions(
        saveActions = listOf(
            HostAction(
                label = R.string.video_audio_save_only,
                availability = context.audioSaveAvailability(),
                run = { saves.audio() },
            ),
        ),
        partBadge = context.partsWithOwnState(AudioVolumeModule),
        lanes = if (context.saveBusy || context.facts.audioEditBlocker() != null) {
            emptyMap()
        } else {
            mapOf(key to originalLane(context.plan, context.document.originalLaneMarks(context.plan)))
        },
    )

    private fun originalLane(plan: RenderPlan<*>, marks: Set<LaneMark>): LaneProvider = { axis, _ ->
        val analysis by waveform.state.collectAsState()
        OriginalWaveformLane(axis, analysis, plan.audio, marks)
    }

    @Composable
    private fun tracks(host: ToolHost): List<TrackChoice> {
        val document by host.document.collectAsState()
        return remember(document) { listOf(original) + host.trackChoices(key) }
    }

    @Composable
    override fun PinnedRow(host: ToolHost) {
        LaunchedEffect(host.facts) { if (host.facts.hasAudio) waveform.analyze(host.facts) }
        val tracks = tracks(host)
        val chosen by chosenTrack.collectAsState()
        AudioChoiceRow(tracks, chosen.coerceIn(tracks.indices), onSelect = { chosenTrack.value = it }) {
            tracks[chosen.coerceIn(tracks.indices)].pinnedRow(host)
        }
    }

    @Composable
    override fun Panel(host: ToolHost) {
        val tracks = tracks(host)
        val chosen by chosenTrack.collectAsState()
        tracks[chosen.coerceIn(tracks.indices)].panel(host)
    }

    @Composable
    override fun BlockedPanel(host: ToolHost, availability: Availability.Blocked) {
        val severalTracks = host.facts.audioEditBlocker() == AudioEditBlocker.SEVERAL_TRACKS
        if (availability != Availability.Restricted && severalTracks) {
            ChipStrip(listOf(OriginalAudioChip.Remove)) { RemoveAudioChip(host) }
        }
    }
}

@Composable
private fun OriginalTrackPanel(host: ToolHost) {
    if (!host.facts.hasAudio) {
        InfoLine(stringResource(R.string.video_audio_no_track), Modifier.padding(EditorSpacing.Margin))
        return
    }
    val document by host.document.collectAsState()
    val audioGraph = host.transport?.capabilities?.collectAsState()?.value?.audioGraph == true
    Column {
        if (!audioGraph && host.plan(document).audio?.identity == false) {
            InfoLine(stringResource(R.string.video_audio_preview_unavailable), Modifier.padding(EditorSpacing.Margin))
        }
        OriginalAudioPanel(host)
    }
}

private fun VideoDocument.originalLaneMarks(plan: RenderPlan<*>): Set<LaneMark> {
    val levels = modules.all(AudioVolumeModule)
    val removed = modules.effective(RemoveAudioModule, EditScope.Whole).removed
    val ducked = plan.audio?.added?.processors.orEmpty().any { it is AudioProcessorSpec.Duck }
    return buildSet {
        if (removed || levels.any { it.silent }) add(AudioMarks.MUTED)
        if (levels.any { !it.silent && it.level.fades.any }) add(AudioMarks.FADED)
        if (ducked) add(AudioMarks.DUCKED)
    }
}

private fun ToolContext.audioSaveAvailability(): Availability {
    val unsupported = facts.saveBlocker
    return when {
        saveBusy -> Availability.Restricted
        unsupported != null -> Availability.Unavailable(UnsupportedSourceBlocker(unsupported))
        !resultHasAudio -> Availability.Unavailable(AudioBlocker.NO_RESULT)
        else -> Availability.Available
    }
}
