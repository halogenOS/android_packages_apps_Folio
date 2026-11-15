// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.store.extensions.android.util.replaceText

private const val RECEIPT_EXTENSION = "json"

class TimingReceipts(private val directory: File) {
    suspend fun write(receipt: TimingReceipt) = withContext(Dispatchers.IO) {
        AtomicFile(File(directory, "${receipt.id}.$RECEIPT_EXTENSION"))
            .replaceText(Json.encodeToString(TimingReceipt.serializer(), receipt))
    }
}
