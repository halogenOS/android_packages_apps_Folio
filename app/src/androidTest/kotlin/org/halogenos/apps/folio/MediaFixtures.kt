// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.Manifest
import android.content.ContentUris
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import org.halogenos.apps.folio.core.library.LibraryStatus
import org.junit.rules.ExternalResource

private const val SIDE = 96
private const val JPEG_QUALITY = 90

class Fixture(val name: String, val uri: Uri) {
    val id: Long get() = ContentUris.parseId(uri)
}

class MediaFixtures(private val count: Int) : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val run = UUID.randomUUID().toString().take(8)
    private val directory =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "fixtures-$run")

    lateinit var items: List<Fixture>
        private set

    override fun before() {
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO).forEach {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it)
        }
        shell("mkdir -p ${directory.path}")
        items = runBlocking { (0 until count).map { write("fixture-$run-$it.jpg", shade = it) } }
    }

    override fun after() {
        items.forEach { shell("content delete --uri ${it.uri}") }
        shell("rm -r ${directory.path}")
    }

    fun awaitFlag(fixture: Fixture, column: String) = runBlocking {
        changes().map { flag(fixture, column) }.first { it }
    }

    fun awaitLibrary(application: FolioApplication) = runBlocking {
        val names = items.map(Fixture::name).toSet()
        application.services.library.state.first { state ->
            state.status == LibraryStatus.Current && names.all { name -> state.media.items.any { it.name == name } }
        }
    }

    private suspend fun write(name: String, shade: Int): Fixture {
        val file = File(directory, name)
        val (output, input) = instrumentation.uiAutomation.executeShellCommandRw("dd of=${file.path}")
        ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write(jpeg(shade)) }
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        return Fixture(name, scan(file))
    }

    private fun jpeg(shade: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.HSVToColor(floatArrayOf(shade * 47f % 360f, 0.6f, 0.8f)))
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            .toByteArray()
    }

    private suspend fun scan(file: File): Uri = suspendCancellableCoroutine { scanned ->
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf("image/jpeg")) { _, uri ->
            scanned.resume(requireNotNull(uri))
        }
    }

    private fun changes() = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        context.contentResolver.registerContentObserver(files, true, observer)
        send(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun flag(fixture: Fixture, column: String): Boolean {
        val arguments = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        val cursor = requireNotNull(context.contentResolver.query(fixture.uri, arrayOf(column), arguments, null))
        return cursor.use { it.moveToFirst() && it.getInt(0) == 1 }
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }
}
