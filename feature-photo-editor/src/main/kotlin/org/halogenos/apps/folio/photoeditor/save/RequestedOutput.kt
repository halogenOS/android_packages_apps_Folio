// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import java.io.File
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.library.toUri

private const val READ = "r"
private const val APPEND_WITHOUT_TRUNCATING = "wa"

internal class RequestedOutput private constructor(
    private val output: Uri,
    private val descriptor: ParcelFileDescriptor,
    override val encoding: PhotoEncoding,
) : SaveTarget {
    override suspend fun commit(staged: File, size: PixelSize): SavedPhoto = failingAs(SaveFailure.NOT_WRITTEN) {
        try {
            if (OsConstants.S_ISREG(Os.fstat(descriptor.fileDescriptor).st_mode)) {
                Os.ftruncate(descriptor.fileDescriptor, 0)
                Os.lseek(descriptor.fileDescriptor, 0, OsConstants.SEEK_SET)
            }
        } catch (failure: ErrnoException) {
            throw failure.rethrowAsIOException()
        }
        ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { stream ->
            staged.inputStream().use { it.copyTo(stream) }
        }
        SavedPhoto(output, encoding.type)
    }

    override fun close() = descriptor.close()

    companion object {
        fun open(resolver: ContentResolver, source: Uri, sourceType: MimeType?, output: ContentUri): RequestedOutput {
            if (resolver.canonical(source) == resolver.canonical(output.toUri())) {
                throw SaveException(SaveFailure.OUTPUT_IS_SOURCE)
            }
            val outputType = providerCall(SaveFailure.NOT_WRITTEN) { resolver.getType(output.toUri()) }
                ?.let(MimeType::parse)
            val encoding = PhotoEncoding.requested(outputType, sourceType)
                ?: throw SaveException(SaveFailure.UNSUPPORTED_OUTPUT)
            val descriptor = providerCall(SaveFailure.NOT_WRITTEN) {
                resolver.openFileDescriptor(output.toUri(), APPEND_WITHOUT_TRUNCATING)
            } ?: throw SaveException(SaveFailure.NOT_WRITTEN)
            try {
                val read = providerCall(SaveFailure.UNREADABLE_SOURCE) { resolver.openFileDescriptor(source, READ) }
                    ?: throw SaveException(SaveFailure.UNREADABLE_SOURCE)
                if (read.use { it.sameFileAs(descriptor) }) throw SaveException(SaveFailure.OUTPUT_IS_SOURCE)
            } catch (failure: Exception) {
                descriptor.close()
                throw failure
            }
            return RequestedOutput(output.toUri(), descriptor, encoding)
        }

        private fun ContentResolver.canonical(uri: Uri): Uri =
            providerCall(SaveFailure.NOT_WRITTEN) { canonicalize(uri) } ?: uri

        private fun ParcelFileDescriptor.sameFileAs(other: ParcelFileDescriptor): Boolean {
            val first = stat()
            val second = other.stat()
            return OsConstants.S_ISREG(first.st_mode) && OsConstants.S_ISREG(second.st_mode) &&
                first.st_dev == second.st_dev && first.st_ino == second.st_ino
        }

        private fun ParcelFileDescriptor.stat(): StructStat =
            try {
                Os.fstat(fileDescriptor)
            } catch (failure: ErrnoException) {
                throw SaveException(SaveFailure.NOT_WRITTEN, failure)
            }
    }
}
