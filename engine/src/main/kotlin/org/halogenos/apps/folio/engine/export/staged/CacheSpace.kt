// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import android.content.Context
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.bytes.ByteSize

class CacheSpace(private val context: Context, private val retained: RetainedRender) {
    suspend fun free(): ByteSize = withContext(Dispatchers.IO) {
        val storage = checkNotNull(context.getSystemService(StorageManager::class.java))
        ByteSize(storage.getAllocatableBytes(storage.getUuidForPath(context.cacheDir))) + retained.keptBytes
    }
}
