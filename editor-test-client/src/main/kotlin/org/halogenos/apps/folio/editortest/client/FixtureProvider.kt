// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.editortest.client

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.FileObserver
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.editortest.EDITOR_PACKAGE
import org.halogenos.apps.folio.editortest.OutputFixture
import org.halogenos.apps.folio.editortest.PIPE_WRITE_STARTED_ACTION
import org.halogenos.apps.folio.editortest.RELEASE_FILE
import org.halogenos.apps.folio.editortest.SourceFixture

class FixtureProvider : ContentProvider() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pipes = ConcurrentHashMap<String, Job>()

    override fun onCreate() = true

    override fun getType(uri: Uri): String? =
        uri.output()?.let { output -> if (fileOf(uri).length() > 0) output.writtenType else output.type }
            ?: uri.source()?.type

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = fileOf(uri)
        val output = uri.output()
        if (output != null && output.writesThroughPipe && 'w' in mode) {
            return pipeInto(file, held = output == OutputFixture.HELD_PIPE)
        }
        pipes[file.name]?.let { runBlocking { it.join() } }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        args: Array<String>?,
        order: String?,
    ): Cursor? {
        val file = uri.storedName()?.let(requireContext()::fixtureFile) ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(
                columns.map { column ->
                    when (column) {
                        OpenableColumns.DISPLAY_NAME -> file.name
                        OpenableColumns.SIZE -> file.length()
                        else -> null
                    }
                },
            )
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    private fun pipeInto(file: File, held: Boolean): ParcelFileDescriptor {
        val (read, write) = ParcelFileDescriptor.createPipe()
        val context = requireContext()
        pipes[file.name] = scope.launch {
            ParcelFileDescriptor.AutoCloseInputStream(read).use { input ->
                context.sendBroadcast(Intent(PIPE_WRITE_STARTED_ACTION).setPackage(EDITOR_PACKAGE))
                if (held) context.fixtureFile(RELEASE_FILE).awaitCreation()
                file.outputStream().use(input::copyTo)
            }
        }
        return write
    }

    private fun fileOf(uri: Uri): File =
        requireContext().fixtureFile(uri.storedName() ?: throw FileNotFoundException(uri.toString()))

    private fun Uri.storedName(): String? = output()?.storedName ?: source()?.fileName

    private fun Uri.output(): OutputFixture? = OutputFixture.entries.find { it.fileName == lastPathSegment }

    private fun Uri.source(): SourceFixture? = SourceFixture.entries.find { it.fileName == lastPathSegment }
}

private suspend fun File.awaitCreation() {
    val directory = requireNotNull(parentFile)
    callbackFlow {
        val observer = object : FileObserver(directory, CREATE) {
            override fun onEvent(event: Int, path: String?) {
                trySend(path)
            }
        }
        observer.startWatching()
        send(null)
        awaitClose(observer::stopWatching)
    }.first { exists() }
}
