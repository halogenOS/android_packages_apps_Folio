// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import java.io.File
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.ResultContainer
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.media.encode.YuvStrides
import org.halogenos.apps.folio.media.transport.GlRun

data class ExportInput(val uri: ContentUri, val facts: SourceFacts)

sealed interface TrackCodecs {
    val track: Int

    data class Video(
        override val track: Int,
        val decoder: String,
        val encoder: String,
        val framesByDecodedStrides: Map<YuvStrides, Long>,
        val gl: GlRun?,
    ) : TrackCodecs

    data class Audio(override val track: Int, val encoder: String) : TrackCodecs
}

data class StagedRender(
    val file: File,
    val container: ResultContainer,
    val duration: MediaDuration,
    val geometry: OutputGeometry,
    val workload: ExportWorkload,
    val codecs: List<TrackCodecs>,
)

fun interface ResultRenderer {
    suspend fun render(input: ExportInput, request: RenderRequest, meter: ExportMeter): StagedRender
}
