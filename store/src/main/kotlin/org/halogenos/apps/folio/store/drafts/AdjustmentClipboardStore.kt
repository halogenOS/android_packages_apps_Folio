// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.edit.draft.decodeOrElse
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.store.extensions.android.util.replaceText

class AdjustmentClipboardStore(private val file: AtomicFile) {
    suspend fun read(): StoredRead<PhotoRecipe> = withContext(Dispatchers.IO) {
        file.readStored { text ->
            decodeOrElse({ StoredRead.Read(PhotoRecipe.decode(text)) }) {
                StoredRead.Unreadable(StoredFailure.Malformed(it))
            }
        }
    }

    suspend fun copy(adjustments: PhotoRecipe) = withContext(Dispatchers.IO) {
        file.replaceText(adjustments.encode())
    }
}
