// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.toolset

import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.engine.audio.decodeOriginalAudio
import org.halogenos.apps.folio.store.library.toUri
import org.halogenos.apps.folio.videoeditor.session.ToolServices
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices
import org.halogenos.apps.folio.videoeditor.tools.VideoTools
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioTool
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioToolKey
import org.halogenos.apps.folio.videoeditor.tools.audio.OriginalAudioWaveform
import org.halogenos.apps.folio.videoeditor.tools.color.ColorTool
import org.halogenos.apps.folio.videoeditor.tools.cut.CutOperations
import org.halogenos.apps.folio.videoeditor.tools.cut.CutTool
import org.halogenos.apps.folio.videoeditor.tools.fade.FadeTool
import org.halogenos.apps.folio.videoeditor.tools.filter.FilterTool
import org.halogenos.apps.folio.videoeditor.tools.frame.FrameTool
import org.halogenos.apps.folio.videoeditor.tools.markup.MarkupTool
import org.halogenos.apps.folio.videoeditor.tools.music.AddedAudioGrants
import org.halogenos.apps.folio.videoeditor.tools.music.AndroidMusicInputController
import org.halogenos.apps.folio.videoeditor.tools.music.MusicInputController
import org.halogenos.apps.folio.videoeditor.tools.music.MusicTool
import org.halogenos.apps.folio.videoeditor.tools.output.OutputTool
import org.halogenos.apps.folio.videoeditor.tools.silence.SilenceTool
import org.halogenos.apps.folio.videoeditor.tools.snapshot.SnapshotTool
import org.halogenos.apps.folio.videoeditor.tools.speed.SpeedTool

internal fun VideoEditorServices.toolsFor(content: ContentUri, services: ToolServices): VideoTools {
    val sourceWaveform = OriginalAudioWaveform(audio.waveforms) { output ->
        decodeOriginalAudio(audio.context, content.toUri(), audio.codecs, output)
    }
    val music = AndroidMusicInputController(
        audio.context,
        AddedAudioGrants(audio.grants),
        audio.inputs,
        audio.waveforms,
        audio.codecs,
    )
    return editorToolset(services, sourceWaveform, music)
}

internal fun editorToolset(
    services: ToolServices,
    sourceWaveform: OriginalAudioWaveform,
    music: MusicInputController,
) = VideoTools(
    listOf(
        CutTool(CutOperations(services)),
        SpeedTool(),
        SilenceTool(sourceWaveform::analyze),
        ColorTool(services.sharing),
        FilterTool(),
        FadeTool(),
        FrameTool(),
        MarkupTool(),
        AudioTool(sourceWaveform),
        MusicTool(music, sourceWaveform.state, shownIn = AudioToolKey),
        OutputTool(),
        SnapshotTool(),
    ),
)
