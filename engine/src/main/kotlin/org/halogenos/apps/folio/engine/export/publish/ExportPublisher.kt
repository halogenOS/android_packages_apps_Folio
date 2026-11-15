// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.publish

import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.engine.export.plan.ResultContainer
import org.halogenos.apps.folio.engine.export.render.withStorageFull
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.engine.export.staged.StagedRender
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishRequest
import org.halogenos.apps.folio.store.publish.PublishResult
import org.halogenos.apps.folio.store.publish.publishStem

private const val EDITED_SUFFIX = "edited"
private const val AUDIO_SUFFIX = "audio"

class ExportPublisher(private val publisher: MediaStorePublisher) : StagedRenderPublisher {
    override suspend fun publish(source: MediaFile, staged: StagedRender, copied: (bytes: Long) -> Unit): SavedMedia {
        val container = staged.container
        val folder = source.libraryItem?.relativePath
        val duration = staged.duration.duration
        val request = when (container) {
            ResultContainer.MP4_VIDEO -> PublishRequest.Video(
                stem = source.publishStem(EDITED_SUFFIX),
                originalFolder = folder,
                type = container.mime,
                extension = container.extension,
                size = staged.geometry.display,
                duration = duration,
                taken = source.libraryItem?.dates?.taken,
            )
            ResultContainer.MP4_AUDIO -> PublishRequest.Audio(
                stem = source.publishStem(AUDIO_SUFFIX),
                originalFolder = folder,
                type = container.mime,
                extension = container.extension,
                duration = duration,
            )
        }
        return when (val result = publisher.publish(request) { output -> staged.file.streamInto(output, copied) }) {
            is PublishResult.Published -> SavedMedia(result.uri.toString(), request.type)
            is PublishResult.Failed -> throw result.cause.withStorageFull()
        }
    }
}

private suspend fun File.streamInto(output: OutputStream, copied: (bytes: Long) -> Unit) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    inputStream().use { input ->
        generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach { count ->
            currentCoroutineContext().ensureActive()
            output.write(buffer, 0, count)
            copied(count.toLong())
        }
    }
}
