// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.engine.export.publish.FramePublisher
import org.halogenos.apps.folio.engine.export.registry.ExportIdentity
import org.halogenos.apps.folio.engine.export.save.SaveServices
import org.halogenos.apps.folio.engine.export.staged.CacheSpace
import org.halogenos.apps.folio.engine.source.VideoSource
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.videoeditor.result.ResultRequests

fun interface ExportWatch {
    fun watch(export: ExportIdentity)
}

interface ExportNotificationPermission {
    val required: Boolean

    fun markAsked()
}

class VideoEditorSaveServices(
    val runs: SaveServices,
    val frames: FramePublisher,
    val media: MediaResolver,
    private val encoders: EncoderCaps,
    private val checkGraphics: suspend () -> GraphicsCheck,
    private val cacheSpace: CacheSpace,
    val notifications: ExportNotificationPermission,
    val watch: ExportWatch,
) {
    internal suspend fun requestsFor(source: VideoSource, registry: ModuleRegistry) =
        ResultRequests(source.facts, registry, source.container, encoders, checkGraphics())

    internal suspend fun freeCacheSpace(): ByteSize = cacheSpace.free()
}
