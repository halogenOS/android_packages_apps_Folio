// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import android.content.Context
import android.database.Cursor
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.digest.digestToHex
import org.halogenos.apps.folio.core.digest.sha256Digest
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.media.decode.TrackKind
import org.halogenos.apps.folio.media.decode.firstTrackOf

enum class AudioInputFailure(val failureClass: FailureClass) {
    FORMAT(FailureClass.UNSUPPORTED_CONTENT),
    CHANGED(FailureClass.ADDED_AUDIO),
    UNAVAILABLE(FailureClass.ADDED_AUDIO),
    GRANT(FailureClass.ADDED_AUDIO),
}

class AudioInputException(val failure: AudioInputFailure, cause: Throwable? = null) :
    IOException("The added audio cannot be used: $failure", cause),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = failure.failureClass
}

class AcceptedAudioInput(
    val input: InputRef,
    val trackIndex: Int,
    val format: MediaFormat,
    val maxSampleSize: Int,
    val duration: MediaDuration,
) {
    fun sourceTrack(container: AudioContainerFacts): SourceAudioTrack =
        SourceAudioTrack(trackIndex, format, maxSampleSize, container.presentationEnd, container.trimmedDelay)
}

data class AudioContainerFacts(
    val presentationEnd: SourceTime?,
    val trimmedDelay: TrimmedCodecDelay?,
)

class AudioInputReader(private val context: Context) {
    suspend fun read(uri: Uri, expected: InputRef? = null): AcceptedAudioInput = withContext(Dispatchers.IO) {
        try {
            val input = fingerprint(uri)
            if (expected != null && !expected.matches(input)) throw AudioInputException(AudioInputFailure.CHANGED)
            probe(uri, input)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: AudioInputException) {
            throw failure
        } catch (failure: SecurityException) {
            throw AudioInputException(AudioInputFailure.GRANT, failure)
        } catch (failure: IOException) {
            throw AudioInputException(AudioInputFailure.UNAVAILABLE, failure)
        } catch (failure: IllegalArgumentException) {
            throw AudioInputException(AudioInputFailure.UNAVAILABLE, failure)
        }
    }

    private suspend fun fingerprint(uri: Uri): InputRef {
        val described = context.contentResolver.query(uri, DESCRIPTION, null, null, null)?.use(::describe)
            ?: DescribedDocument(name = null, size = null, modified = null)
        currentCoroutineContext().ensureActive()
        val size = described.size ?: lengthOf(uri)
        val digest = if (size == null || described.modified == null) digestOf(uri) else null
        return InputRef(
            uri = ContentUri.of(uri.toString()) ?: throw AudioInputException(AudioInputFailure.UNAVAILABLE),
            size = size,
            modified = described.modified,
            name = described.name ?: uri.lastPathSegment ?: uri.toString(),
            digest = digest,
        )
    }

    private fun lengthOf(uri: Uri): Long? =
        context.contentResolver.openAssetFileDescriptor(uri, READ)?.use { descriptor ->
            descriptor.length.takeIf { it >= 0 }
        }

    private suspend fun digestOf(uri: Uri): String {
        val digest = sha256Digest()
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("The audio input cannot be opened")
        input.use { it.copyCancellably(DigestOutputStream(OutputStream.nullOutputStream(), digest)) }
        return digest.digestToHex()
    }

    private suspend fun probe(uri: Uri, input: InputRef): AcceptedAudioInput {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val index = extractor.firstTrackOf(TrackKind.AUDIO) ?: throw AudioInputException(AudioInputFailure.FORMAT)
            val format = extractor.getTrackFormat(index)
            if (MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) == null) {
                throw AudioInputException(AudioInputFailure.FORMAT)
            }
            extractor.selectTrack(index)
            val samples = extractor.readSamples()
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                samples.lastTimeUs + 1
            }
            if (samples.encrypted || duration <= 0) throw AudioInputException(AudioInputFailure.FORMAT)
            return AcceptedAudioInput(input, index, format, samples.largestSize, MediaDuration(duration))
        } finally {
            extractor.release()
        }
    }

    private class ReadSamples(val encrypted: Boolean, val largestSize: Int, val lastTimeUs: Long)

    private suspend fun MediaExtractor.readSamples(): ReadSamples {
        var encrypted = false
        var largestSize = 0
        var lastTimeUs = -1L
        while (sampleTime >= 0) {
            currentCoroutineContext().ensureActive()
            encrypted = encrypted || sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0
            largestSize = maxOf(largestSize, Math.toIntExact(sampleSize))
            lastTimeUs = sampleTime
            advance()
        }
        if (largestSize == 0) throw AudioInputException(AudioInputFailure.FORMAT)
        return ReadSamples(encrypted, largestSize, lastTimeUs)
    }

    private class DescribedDocument(val name: String?, val size: Long?, val modified: Instant?)

    private fun describe(cursor: Cursor): DescribedDocument {
        if (!cursor.moveToFirst()) return DescribedDocument(name = null, size = null, modified = null)
        return DescribedDocument(
            name = cursor.valueOf(OpenableColumns.DISPLAY_NAME, Cursor::getString),
            size = cursor.valueOf(OpenableColumns.SIZE, Cursor::getLong)?.takeIf { it >= 0 },
            modified = cursor.valueOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, Cursor::getLong)
                ?.takeIf { it > 0 }
                ?.let(Instant::ofEpochMilli),
        )
    }

    private fun <T> Cursor.valueOf(column: String, read: Cursor.(Int) -> T): T? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let { read(it) }

    private companion object {
        const val READ = "r"
        val DESCRIPTION = arrayOf(
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
    }
}

private suspend fun InputStream.copyCancellably(target: OutputStream) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = read(buffer)
        if (count < 0) return
        target.write(buffer, 0, count)
    }
}
