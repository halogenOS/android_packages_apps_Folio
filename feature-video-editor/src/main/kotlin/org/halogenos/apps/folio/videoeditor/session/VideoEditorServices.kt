// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import org.halogenos.apps.folio.core.access.PersistableReadGrants
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.engine.export.output.OutputSettingsStore
import org.halogenos.apps.folio.engine.export.registry.ExportRegistry
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.preview.EditorPreviewOpener
import org.halogenos.apps.folio.engine.source.VideoSource
import org.halogenos.apps.folio.media.audio.analysis.WaveformAnalysis
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.VideoDraftStore
import org.halogenos.apps.folio.videoeditor.save.VideoEditorSaveServices

fun interface SourceReader {
    suspend fun read(content: ContentUri): VideoSource
}

fun interface FilmstripFactory {
    fun filmstrip(
        source: VideoSource,
        scope: CoroutineScope,
        shown: Flow<Boolean>,
        exactAllowed: Flow<Boolean>,
    ): Filmstrip
}

class AudioToolServices(
    internal val context: Context,
    internal val codecs: CodecBudget,
    internal val inputs: AudioInputReader,
    internal val waveforms: WaveformAnalysis,
    internal val grants: PersistableReadGrants,
)

class VideoEditorServices(
    val drafts: VideoDraftStore,
    val clipboard: AdjustmentClipboardStore,
    val outputs: OutputSettingsStore,
    val previews: EditorPreviewOpener,
    val exports: ExportRegistry,
    val sources: SourceReader,
    val filmstrips: FilmstripFactory,
    val saving: VideoEditorSaveServices,
    val audio: AudioToolServices,
    val closing: CoroutineScope,
)
