// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import org.halogenos.apps.folio.photoeditor.save.PhotoSaver
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.PhotoDraftStore
import org.halogenos.apps.folio.store.library.FileVersion
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.photos.DecodedPhoto
import org.halogenos.apps.folio.store.photos.PhotoBounds
import org.halogenos.apps.folio.store.photos.PhotoDecoder
import org.halogenos.apps.folio.store.photos.PhotoVersion
import org.halogenos.apps.folio.store.reads.MediaRead

class PhotoEditorServices(
    val resolver: MediaResolver,
    private val decoder: PhotoDecoder,
    budget: MemoryBudget,
    val drafts: PhotoDraftStore,
    val clipboard: AdjustmentClipboardStore,
    val saver: PhotoSaver,
) {
    private val bounds = PhotoBounds(budget, largest = null)

    suspend fun loadPhoto(file: FileVersion): MediaRead<DecodedPhoto> = decoder.decode(PhotoVersion(file, bounds))
}
