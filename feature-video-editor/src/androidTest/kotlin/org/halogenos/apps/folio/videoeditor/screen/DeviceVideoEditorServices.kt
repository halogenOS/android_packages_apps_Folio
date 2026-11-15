// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import android.content.Context
import android.os.PowerManager
import android.util.AtomicFile
import java.io.File
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.edit.output.GraphicsCapacity
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.engine.export.output.OutputSettingsStore
import org.halogenos.apps.folio.engine.export.power.PowerManagerThermalStatus
import org.halogenos.apps.folio.engine.export.progress.ExportCostRepository
import org.halogenos.apps.folio.engine.export.publish.ExportPublisher
import org.halogenos.apps.folio.engine.export.publish.FramePublisher
import org.halogenos.apps.folio.engine.export.registry.ExportRegistry
import org.halogenos.apps.folio.engine.export.registry.FileActiveExportMarkers
import org.halogenos.apps.folio.engine.export.render.AndroidResultRenderer
import org.halogenos.apps.folio.engine.export.save.SaveServices
import org.halogenos.apps.folio.engine.export.staged.CacheSpace
import org.halogenos.apps.folio.engine.export.staged.RetainedRender
import org.halogenos.apps.folio.engine.filmstrip.DeviceSpareMemory
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.filmstrip.FilmstripSource
import org.halogenos.apps.folio.engine.preview.EditorPreviewOpener
import org.halogenos.apps.folio.engine.preview.PreviewGlAvailability
import org.halogenos.apps.folio.engine.preview.video.LaneGlSetup
import org.halogenos.apps.folio.engine.source.readVideoSource
import org.halogenos.apps.folio.gpu.gl.GeneratedTextures
import org.halogenos.apps.folio.gpu.gl.GlPlatform
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.media.audio.analysis.AnalysisCache
import org.halogenos.apps.folio.media.audio.analysis.FileAnalysisFiles
import org.halogenos.apps.folio.media.audio.analysis.LoudnessAnalysis
import org.halogenos.apps.folio.media.audio.analysis.WaveformAnalysis
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.encode.DeviceEncoders
import org.halogenos.apps.folio.media.transport.GlExport
import org.halogenos.apps.folio.media.transport.TransportProbes
import org.halogenos.apps.folio.store.access.ResolverReadGrants
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.VideoDraftStore
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.MediaStoreSource
import org.halogenos.apps.folio.store.library.toUri
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishJournal
import org.halogenos.apps.folio.videoeditor.save.ExportNotificationPermission
import org.halogenos.apps.folio.videoeditor.save.ExportWatch
import org.halogenos.apps.folio.videoeditor.save.VideoEditorSaveServices
import org.halogenos.apps.folio.videoeditor.session.AudioToolServices
import org.halogenos.apps.folio.videoeditor.session.FilmstripFactory
import org.halogenos.apps.folio.videoeditor.session.SourceReader
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices
import org.halogenos.apps.folio.videoeditor.tools.markup.annotationLayerTexture

private object NoNotificationAsk : ExportNotificationPermission {
    override val required: Boolean = false

    override fun markAsked() = Unit
}

internal suspend fun Context.deviceVideoEditorServices(
    documents: BuildDocuments,
    directory: File,
    scope: CoroutineScope,
): VideoEditorServices {
    val codecs = CodecBudget()
    val inputs = AudioInputReader(this)
    val platform = GlPlatform.of(this, documents, GeneratedTextures.NONE + annotationLayerTexture)
    val probes = TransportProbes.load(documents)
    val encoders = DeviceEncoders.load(documents)
    val gl = GlExport(platform, probes)
    val publisher = MediaStorePublisher(contentResolver, PublishJournal(this), Clock.systemUTC(), scope)
    val retained = RetainedRender(File(directory, "results"), Dispatchers.IO)
    val analysis = AnalysisCache(FileAnalysisFiles(File(directory, "analysis")), { Long.MAX_VALUE }, Clock.systemUTC())
    val runs = SaveServices(
        renderer = AndroidResultRenderer(this, codecs, encoders, gl, inputs, LoudnessAnalysis(analysis)),
        publisher = ExportPublisher(publisher),
        retained = retained,
        costs = ExportCostRepository(documents),
        thermal = PowerManagerThermalStatus(getSystemService(PowerManager::class.java)),
        clock = SystemMonotonicClock,
    )
    val spareMemory = DeviceSpareMemory(this)
    return VideoEditorServices(
        drafts = VideoDraftStore(File(directory, "drafts")),
        clipboard = AdjustmentClipboardStore(AtomicFile(File(directory, "adjustments.json"))),
        outputs = OutputSettingsStore(documents),
        previews = EditorPreviewOpener(
            this,
            PreviewGlAvailability(platform, documents),
            codecs,
            LaneGlSetup(platform, editPassRenderings, probes),
            inputs,
        ),
        exports = ExportRegistry(FileActiveExportMarkers(File(directory, "markers")), scope, Clock.systemUTC()),
        sources = SourceReader { content -> readVideoSource(this, content.toUri()) },
        filmstrips = FilmstripFactory { source, filmstripScope, shown, exactAllowed ->
            val frames = FilmstripSource(this, source.uri, source.facts.video, codecs)
            Filmstrip(frames, spareMemory, filmstripScope, shown, exactAllowed)
        },
        saving = VideoEditorSaveServices(
            runs = runs,
            frames = FramePublisher(publisher, cacheDir),
            media = MediaResolver(contentResolver, MediaStoreSource(contentResolver)),
            encoders = encoders,
            checkGraphics = { GraphicsCheck.Available(GraphicsCapacity { true }) },
            cacheSpace = CacheSpace(this, retained),
            notifications = NoNotificationAsk,
            watch = ExportWatch {},
        ),
        audio = AudioToolServices(
            this,
            codecs,
            inputs,
            WaveformAnalysis(analysis),
            ResolverReadGrants(contentResolver),
        ),
        closing = scope,
    )
}
