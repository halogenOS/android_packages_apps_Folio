// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.engine.export.plan.ExportFailure
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.plan.exportFailureReason
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.registry.ExportHandle
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.registry.ExportSpec
import org.halogenos.apps.folio.engine.export.registry.ExportStart
import org.halogenos.apps.folio.engine.export.registry.ExportStatus
import org.halogenos.apps.folio.engine.export.run.ExportStop
import org.halogenos.apps.folio.engine.export.save.FrameSaveRun
import org.halogenos.apps.folio.engine.export.save.SaveRun
import org.halogenos.apps.folio.engine.export.staged.ExportInput
import org.halogenos.apps.folio.engine.preview.PreviewTransport
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.Resolution
import org.halogenos.apps.folio.videoeditor.export.behavior
import org.halogenos.apps.folio.videoeditor.export.finished
import org.halogenos.apps.folio.videoeditor.export.notice
import org.halogenos.apps.folio.videoeditor.export.withProgress
import org.halogenos.apps.folio.videoeditor.save.SaveAvailability
import org.halogenos.apps.folio.videoeditor.save.SaveNotice
import org.halogenos.apps.folio.videoeditor.save.SaveSheetModel
import org.halogenos.apps.folio.videoeditor.save.VideoEditorSaveServices
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.state.EditorStateHolder
import org.halogenos.apps.folio.videoeditor.tools.SaveHost
import org.halogenos.apps.folio.videoeditor.transport.VideoEditorPlaybackScope

private val INTERRUPTED = ExportFailureReason.Classified(FailureClass.INTERRUPTED)

private sealed interface SaveRequest {
    val kind: SaveKind

    data class Render(val rendered: RenderedKind) : SaveRequest {
        override val kind get() = SaveKind.Rendered(rendered)
    }

    data class Frame(val transport: PreviewTransport<SourceTime>, val shown: SourceTime) : SaveRequest {
        override val kind get() = SaveKind.Frame
    }
}

internal class SessionExports(
    private val screen: EditorStateHolder,
    private val services: VideoEditorServices,
    private val source: ExportSource,
    private val opened: StateFlow<OpenedVideo?>,
    private val playbacks: VideoEditorPlaybackScope,
    private val scope: CoroutineScope,
) : SaveHost {
    private val saving: VideoEditorSaveServices get() = services.saving
    private val mutableNotice = MutableStateFlow<SaveNotice?>(null)
    private var observation: Job? = null
    private var attached: ExportHandle? = null

    val notice: StateFlow<SaveNotice?> = mutableNotice.asStateFlow()

    val media: MediaResolver get() = saving.media

    fun sheetModels(video: OpenedVideo): Flow<SaveSheetModel> = SessionSaveSheet(video, saving).models

    suspend fun open(view: EditorView) {
        services.exports.attach(source)?.let { return follow(it, view) }
        val editing = EditorState.Editing(view)
        val interrupted = services.exports.interrupted(source)?.kind?.behavior
        screen.show(interrupted?.failed(editing, INTERRUPTED, view) ?: editing)
    }

    fun startOfferedSave() {
        when (val offered = screen.state.value) {
            is EditorState.SaveSheet -> start(SaveRequest.Render(RenderedKind.VIDEO), offered.returnTo)
            is EditorState.Failed -> start(SaveRequest.Render(offered.kind), offered.returnTo)
            else -> Unit
        }
    }

    override fun audio() {
        val video = opened.value ?: return
        val editing = screen.state.value as? EditorState.Editing ?: return
        if (video.tools.saveAvailability.value == SaveAvailability.Allowed && video.plan.value.audio != null) {
            start(SaveRequest.Render(RenderedKind.AUDIO), editing.view)
        }
    }

    override fun frame() {
        val editing = screen.state.value as? EditorState.Editing ?: return
        val transport = playbacks.clocks.value?.source ?: return
        val tools = opened.value?.tools ?: return
        val shown = tools.context.value.shownFrame ?: return
        if (tools.saveAvailability.value == SaveAvailability.Allowed) {
            start(SaveRequest.Frame(transport, shown), editing.view)
        }
    }

    fun stop() {
        val exporting = screen.state.value as? EditorState.Exporting ?: return
        screen.show(EditorState.Stopping(exporting.kind, exporting.progress, exporting.returnTo))
        attached?.stop(ExportStop.REQUESTED)
    }

    fun clearNotice() {
        mutableNotice.value = null
    }

    suspend fun finish() {
        if (attached?.identity?.kind?.behavior?.joinsOnFinish == true) observation?.join()
        observation?.cancelAndJoin()
    }

    private fun start(request: SaveRequest, returnTo: EditorView) {
        val video = opened.value ?: return
        val behavior = request.kind.behavior
        val preset = video.output.value
        playbacks.keepShownFrame()
        screen.show(behavior.running(ExportProgress.STARTING, returnTo))
        observation = scope.launch {
            val started = try {
                services.exports.start(specOf(video, request, preset))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                warn("The ${request.kind} save did not start", failure)
                screen.move { behavior.failed(this, failure.exportFailureReason, returnTo) }
                behavior.failedNotice?.let { mutableNotice.value = it }
                return@launch
            }
            when (started) {
                is ExportStart.Started -> {
                    if (behavior.remembersOutput) services.outputs.save(preset)
                    saving.watch.watch(started.handle.identity)
                    if (screen.state.value is EditorState.Stopping) started.handle.stop(ExportStop.REQUESTED)
                    observe(started.handle, returnTo)
                }
                is ExportStart.Busy -> {
                    screen.move { behavior.refused(this, returnTo) }
                    mutableNotice.value = SaveNotice.AnotherExportRunning
                }
            }
        }
    }

    private fun follow(handle: ExportHandle, returnTo: EditorView) {
        val progress = (handle.status.value as? ExportStatus.Running)?.progress ?: ExportProgress.STARTING
        screen.show(handle.identity.kind.behavior.running(progress, returnTo))
        observation = scope.launch { observe(handle, returnTo) }
    }

    private suspend fun observe(handle: ExportHandle, returnTo: EditorView) {
        val behavior = handle.identity.kind.behavior
        attached = handle
        try {
            val finished = handle.status
                .onEach { status -> (status as? ExportStatus.Running)?.let(::showProgress) }
                .filterIsInstance<ExportStatus.Finished>()
                .first()
            screen.move { behavior.finished(this, finished.outcome, returnTo) }
            behavior.notice(finished.outcome)?.let { mutableNotice.value = it }
        } finally {
            attached = null
            handle.detach()
        }
    }

    private fun showProgress(running: ExportStatus.Running) = screen.move { withProgress(running.progress) }

    private suspend fun specOf(video: OpenedVideo, request: SaveRequest, preset: OutputPreset): ExportSpec {
        val original = original(video)
        return when (request) {
            is SaveRequest.Frame -> {
                val run = FrameSaveRun(
                    request.transport,
                    video.plan.value,
                    request.shown,
                    original,
                    saving.frames,
                )
                ExportSpec(source, request.kind, run)
            }
            is SaveRequest.Render -> {
                val requests = saving.requestsFor(video.source, video.tools.tools.registry)
                val document = video.document.value
                val writable = requests.resolution(document, preset) as? OutputResolution.Writable
                    ?: throw ExportFailure(FailureClass.ENCODER)
                val renderRequest = requests.request(document, writable.output, request.rendered)
                SaveRun(ExportInput(video.content, video.facts), original, renderRequest, saving.runs).toSpec()
            }
        }
    }

    private suspend fun original(video: OpenedVideo): MediaFile =
        (saving.media.resolve(video.content) as? Resolution.Found)?.file
            ?: throw ExportFailure(FailureClass.SOURCE_CHANGED)
}
