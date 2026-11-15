// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import java.io.File
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishRequest
import org.halogenos.apps.folio.store.publish.PublishResult
import org.halogenos.apps.folio.store.publish.publishStem

private const val EDITED = "edited"

internal class LibraryCopy(private val publisher: MediaStorePublisher, private val source: MediaFile) : SaveTarget {
    override val encoding = PhotoEncoding.copying(source.type)

    override suspend fun commit(staged: File, size: PixelSize): SavedPhoto {
        val request = PublishRequest.Image(
            stem = source.publishStem(EDITED),
            originalFolder = source.libraryItem?.relativePath,
            type = encoding.type,
            extension = encoding.extension,
            size = size,
            taken = source.libraryItem?.dates?.taken,
        )
        val result = publisher.publish(request) { output -> staged.inputStream().use { it.copyTo(output) } }
        return when (result) {
            is PublishResult.Published -> SavedPhoto(result.uri, encoding.type)
            is PublishResult.Failed -> throw SaveException(SaveFailure.NOT_WRITTEN, result.cause)
        }
    }

    override fun close() = Unit
}
