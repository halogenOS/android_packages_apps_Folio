// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal suspend fun copySource(context: Context, source: Uri, result: File, copied: ExportStageSpan) =
    withContext(Dispatchers.IO) {
        openSource(context, source).use { input ->
            result.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.readSource(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    copied.advance(read.toLong())
                }
                output.fd.sync()
            }
        }
        copied.finish()
    }

private fun openSource(context: Context, source: Uri): InputStream {
    val opened = try {
        context.contentResolver.openInputStream(source)
    } catch (unreadable: IOException) {
        throw DecodeFailure.SourceUnreadable(unreadable)
    } catch (unreadable: SecurityException) {
        throw DecodeFailure.SourceUnreadable(unreadable)
    }
    return checkNotNull(opened) { "The provider gave no stream for the source" }
}

private fun InputStream.readSource(buffer: ByteArray): Int =
    try {
        read(buffer)
    } catch (unreadable: IOException) {
        throw DecodeFailure.SourceUnreadable(unreadable)
    }
