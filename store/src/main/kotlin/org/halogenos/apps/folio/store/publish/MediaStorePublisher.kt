// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.publish

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize

private const val PENDING = 1
private const val PUBLISHED = 0
private const val WRITE = "w"
private const val MATCHES_NAME_AND_FOLDER =
    "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"

sealed interface PublishRequest {
    val stem: String
    val originalFolder: String?
    val type: MimeType
    val extension: String

    data class Image(
        override val stem: String,
        override val originalFolder: String?,
        override val type: MimeType,
        override val extension: String,
        val size: PixelSize,
        val taken: Instant?,
    ) : PublishRequest

    data class Video(
        override val stem: String,
        override val originalFolder: String?,
        override val type: MimeType,
        override val extension: String,
        val size: PixelSize,
        val duration: Duration,
        val taken: Instant?,
    ) : PublishRequest

    data class Audio(
        override val stem: String,
        override val originalFolder: String?,
        override val type: MimeType,
        override val extension: String,
        val duration: Duration,
    ) : PublishRequest
}

sealed interface PublishResult {
    data class Published(val uri: Uri) : PublishResult

    data class Failed(val cause: Exception) : PublishResult
}

class PublishRefusedException(step: String) : IOException("MediaStore refused to $step")

class MediaStorePublisher(
    private val resolver: ContentResolver,
    private val journal: PublishJournal,
    private val clock: Clock,
    scope: CoroutineScope,
) {
    private val recovered: Deferred<Unit> = scope.async(Dispatchers.IO) { finishInterruptedPublishing() }

    suspend fun publish(request: PublishRequest, write: suspend (OutputStream) -> Unit): PublishResult {
        recovered.await()
        val caller = currentCoroutineContext().job
        return withContext(Dispatchers.IO + NonCancellable) {
            providerCall({ publishRow(request) { output -> withContext(caller) { write(output) } } }) {
                PublishResult.Failed(it)
            }
        }
    }

    private suspend fun publishRow(request: PublishRequest, write: suspend (OutputStream) -> Unit): PublishResult {
        val displayName = "${request.stem}-${clock.millis()}.${request.extension}"
        val entry = journal.begin(request.collection, displayName, request.folder)
        var row: Uri? = null
        val result = providerCall({
            val inserted = resolver.insert(entry.collection, request.pendingValues(entry))
                ?: throw PublishRefusedException("add a row")
            row = inserted
            journal.inserted(entry.id, inserted)
            val output = resolver.openOutputStream(inserted, WRITE) ?: throw PublishRefusedException("open the row")
            output.use { write(it) }
            journal.written(entry.id)
            inserted.publish()
            PublishResult.Published(inserted)
        }) { PublishResult.Failed(it) }
        when (result) {
            is PublishResult.Published -> tryOrLeaveForNextStart { journal.finish(entry.id) }
            is PublishResult.Failed -> tryOrLeaveForNextStart { entry.copy(row = row).discard() }
        }
        return result
    }

    private fun finishInterruptedPublishing() {
        tryOrLeaveForNextStart {
            journal.entries().forEach { entry ->
                tryOrLeaveForNextStart { if (entry.written) entry.publish() else entry.discard() }
            }
        }
    }

    private inline fun tryOrLeaveForNextStart(step: () -> Unit) {
        providerCall({ step() }) { }
    }

    private fun PublishEntry.publish() {
        requireNotNull(row) { "A written entry names its row" }.publish()
        journal.finish(id)
    }

    private fun PublishEntry.discard() {
        if (row != null) resolver.delete(row, null, null) else deletePendingRows()
        journal.finish(id)
    }

    private fun PublishEntry.deletePendingRows() {
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, MATCHES_NAME_AND_FOLDER)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(displayName, relativePath))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
        }
        resolver.delete(collection, query)
    }

    private fun Uri.publish() {
        val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, PUBLISHED) }
        if (resolver.update(this, published, null, null) != 1) throw PublishRefusedException("publish the row")
    }

    private fun PublishRequest.pendingValues(entry: PublishEntry) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, entry.displayName)
        put(MediaStore.MediaColumns.MIME_TYPE, type.value)
        put(MediaStore.MediaColumns.RELATIVE_PATH, entry.relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, PENDING)
        when (this@pendingValues) {
            is PublishRequest.Image -> putVisual(size, duration = null, taken)
            is PublishRequest.Video -> putVisual(size, duration, taken)
            is PublishRequest.Audio -> put(MediaStore.MediaColumns.DURATION, duration.inWholeMilliseconds)
        }
    }

    private fun ContentValues.putVisual(size: PixelSize, duration: Duration?, taken: Instant?) {
        put(MediaStore.MediaColumns.WIDTH, size.width)
        put(MediaStore.MediaColumns.HEIGHT, size.height)
        duration?.let { put(MediaStore.MediaColumns.DURATION, it.inWholeMilliseconds) }
        taken?.let { put(MediaStore.MediaColumns.DATE_TAKEN, it.toEpochMilli()) }
    }

    private inline fun <T> providerCall(call: () -> T, failed: (Exception) -> T): T =
        try {
            call()
        } catch (failure: IOException) {
            failed(failure)
        } catch (failure: RuntimeException) {
            failed(failure)
        }
}

private val PublishRequest.collection: Uri
    get() = when (this) {
        is PublishRequest.Image -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        is PublishRequest.Video -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        is PublishRequest.Audio -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

private val PublishRequest.homeFolder: String
    get() = when (this) {
        is PublishRequest.Image -> Environment.DIRECTORY_PICTURES
        is PublishRequest.Video -> Environment.DIRECTORY_MOVIES
        is PublishRequest.Audio -> Environment.DIRECTORY_MUSIC
    }

private val PublishRequest.otherFolders: Set<String>
    get() = when (this) {
        is PublishRequest.Image, is PublishRequest.Video -> setOf(Environment.DIRECTORY_DCIM)
        is PublishRequest.Audio -> emptySet()
    }

private val PublishRequest.folder: String
    get() = originalFolder
        ?.takeIf { path -> path.substringBefore(File.separatorChar).let { it == homeFolder || it in otherFolders } }
        ?: "$homeFolder${File.separatorChar}"
