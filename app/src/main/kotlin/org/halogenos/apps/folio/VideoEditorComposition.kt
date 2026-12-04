// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.os.storage.StorageManager
import java.io.File
import java.time.Clock
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.edit.output.GraphicsCapacity
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.engine.export.output.OutputSettingsStore
import org.halogenos.apps.folio.engine.export.power.PowerManagerThermalStatus
import org.halogenos.apps.folio.engine.export.publish.ExportPublisher
import org.halogenos.apps.folio.engine.export.publish.FramePublisher
import org.halogenos.apps.folio.engine.export.render.AndroidResultRenderer
import org.halogenos.apps.folio.engine.export.save.SaveServices
import org.halogenos.apps.folio.engine.export.staged.CacheSpace
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.filmstrip.FilmstripSource
import org.halogenos.apps.folio.engine.preview.EditorPreviewOpener
import org.halogenos.apps.folio.engine.preview.PreviewGlAvailability
import org.halogenos.apps.folio.engine.preview.video.LaneGlSetup
import org.halogenos.apps.folio.engine.source.readVideoSource
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.gl.GeneratedTextures
import org.halogenos.apps.folio.gpu.gl.GlPlatform
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.gpu.memory.DeviceSpareMemory
import org.halogenos.apps.folio.logging.warn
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
import org.halogenos.apps.folio.store.drafts.VideoDraftStore
import org.halogenos.apps.folio.store.library.toUri
import org.halogenos.apps.folio.videoeditor.save.ExportWatch
import org.halogenos.apps.folio.videoeditor.save.VideoEditorSaveServices
import org.halogenos.apps.folio.videoeditor.session.AudioToolServices
import org.halogenos.apps.folio.videoeditor.session.FilmstripFactory
import org.halogenos.apps.folio.videoeditor.session.SourceReader
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices
import org.halogenos.apps.folio.videoeditor.tools.markup.annotationLayerTexture

private const val VIDEO_DRAFTS = "video-drafts"
private const val AUDIO_ANALYSIS = "audio-analysis"

internal suspend fun AppServices.composeVideoEditor(application: Application): VideoEditorServices {
    val documents = exportSaving.documents
    val codecs = CodecBudget()
    val inputs = AudioInputReader(application)
    val platform = GlPlatform.of(application, documents, GeneratedTextures.NONE + annotationLayerTexture)
    val probes = TransportProbes.load(documents)
    val encoders = DeviceEncoders.load(documents)
    val gl = GlExport(platform, probes)
    val analyses = application.audioAnalysisCache()
    val runs = SaveServices(
        renderer = AndroidResultRenderer(
            application,
            codecs,
            encoders,
            gl,
            inputs,
            LoudnessAnalysis(analyses),
        ),
        publisher = ExportPublisher(publisher),
        retained = retainedResult,
        costs = exportSaving.costs,
        thermal = PowerManagerThermalStatus(application.getSystemService(PowerManager::class.java)),
        clock = SystemMonotonicClock,
    )
    val spareMemory = DeviceSpareMemory(application)
    return VideoEditorServices(
        drafts = VideoDraftStore(File(application.filesDir, VIDEO_DRAFTS)),
        clipboard = clipboard,
        outputs = OutputSettingsStore(documents),
        previews = EditorPreviewOpener(
            application,
            PreviewGlAvailability(platform, documents),
            codecs,
            LaneGlSetup(platform, editPassRenderings, probes),
            inputs,
        ),
        exports = exports,
        sources = SourceReader { content -> readVideoSource(application, content.toUri()) },
        filmstrips = FilmstripFactory { source, scope, shown, exactAllowed ->
            val frames = FilmstripSource(application, source.uri, source.facts.video, codecs)
            Filmstrip(frames, spareMemory, scope, shown, exactAllowed)
        },
        saving = VideoEditorSaveServices(
            runs = runs,
            frames = FramePublisher(publisher, application.cacheDir),
            media = resolver,
            encoders = encoders,
            checkGraphics = gl::checkGraphics,
            cacheSpace = CacheSpace(application, retainedResult),
            notifications = NotificationPermissionAsk(application, settings),
            watch = ExportWatch { ExportService.watch(application, it) },
        ),
        audio = AudioToolServices(
            application,
            codecs,
            inputs,
            WaveformAnalysis(analyses),
            ResolverReadGrants(application.contentResolver),
        ),
        closing = scope,
    )
}

private fun Context.audioAnalysisCache(): AnalysisCache {
    val folder = File(cacheDir, AUDIO_ANALYSIS)
    val storage = getSystemService(StorageManager::class.java)
    return AnalysisCache(
        FileAnalysisFiles(folder),
        cacheQuotaBytes = { storage.getCacheQuotaBytes(storage.getUuidForPath(folder)) },
        clock = Clock.systemUTC(),
    )
}

private suspend fun GlExport.checkGraphics(): GraphicsCheck = try {
    val capabilities = capabilities()
    val budget = platform.budget()
    GraphicsCheck.Available(GraphicsCapacity { frame -> budget.refusalOf(frame, capabilities) == null })
} catch (failure: GlFailure) {
    warn("The graphics check for rendered saves failed", failure)
    GraphicsCheck.Failed
}
