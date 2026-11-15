// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException

enum class TrackKind(val mimeGroup: String) {
    VIDEO("video"),
    AUDIO("audio"),
    ;

    companion object {
        fun of(format: MediaFormat): TrackKind? =
            format.getString(MediaFormat.KEY_MIME)?.substringBefore('/')?.let { group ->
                entries.singleOrNull { it.mimeGroup == group }
            }
    }
}

internal inline fun <T> readingSource(block: () -> T): T =
    try {
        block()
    } catch (failure: IOException) {
        throw DecodeFailure.SourceUnreadable(failure)
    } catch (failure: SecurityException) {
        throw DecodeFailure.SourceUnreadable(failure)
    }

internal inline fun <R> MediaExtractor.releasingOnFailure(block: () -> R): R {
    var succeeded = false
    try {
        return block().also { succeeded = true }
    } finally {
        if (!succeeded) release()
    }
}

internal fun openExtractor(context: Context, source: Uri): MediaExtractor {
    val extractor = MediaExtractor()
    extractor.releasingOnFailure { readingSource { extractor.setDataSource(context, source, null) } }
    return extractor
}

internal inline fun <R> withExtractor(context: Context, source: Uri, block: (MediaExtractor) -> R): R {
    val extractor = openExtractor(context, source)
    try {
        return block(extractor)
    } finally {
        extractor.release()
    }
}

fun MediaExtractor.firstTrackOf(kind: TrackKind): Int? =
    (0 until trackCount).firstOrNull { TrackKind.of(getTrackFormat(it)) == kind }

fun MediaExtractor.firstVideoTrack(): Int = firstTrackOf(TrackKind.VIDEO) ?: throw DecodeFailure.WithoutVideo()

internal fun MediaExtractor.rejectEncryptedSample() {
    if (sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) throw DecodeFailure.Protected()
}
