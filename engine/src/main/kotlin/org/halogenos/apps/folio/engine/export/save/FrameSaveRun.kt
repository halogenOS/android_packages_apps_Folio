// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.save

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.export.plan.ExportFailure
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.publish.FramePublisher
import org.halogenos.apps.folio.engine.export.run.ExportResult
import org.halogenos.apps.folio.engine.export.run.ExportRun
import org.halogenos.apps.folio.engine.preview.PreviewTransport

class FrameSaveRun(
    private val transport: PreviewTransport<SourceTime>,
    private val plan: RenderPlan<*>,
    private val shown: SourceTime,
    private val original: MediaFile,
    private val publisher: FramePublisher,
) : ExportRun {
    override suspend fun run(report: (ExportProgress) -> Unit): ExportResult {
        val frame = transport.readPausedFrame(plan.video.geometry.display, plan)
            ?: throw ExportFailure(FailureClass.GRAPHICS)
        if (transport.state.value.acknowledged != shown) throw ExportFailure(FailureClass.INTERRUPTED)
        return ExportResult(publisher.publish(original, frame, shown), measured = null)
    }

    override suspend fun discardResult() = Unit
}
