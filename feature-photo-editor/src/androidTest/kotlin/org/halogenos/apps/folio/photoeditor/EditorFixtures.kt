// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.dsp.image.adjustTone
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.save.PhotoEncoding
import org.halogenos.apps.folio.photoeditor.save.PhotoSaver
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.photoeditor.save.SaveResult
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.PhotoDraftStore
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.MediaStoreSource
import org.halogenos.apps.folio.store.library.Resolution
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.library.of
import org.halogenos.apps.folio.store.library.toUri
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.photos.LocationTags
import org.halogenos.apps.folio.store.photos.PhotoDecoder
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishJournal
import org.junit.rules.ExternalResource

private const val FULL_QUALITY = 100

class EditorFixtures : ExternalResource() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val run = UUID.randomUUID().toString().take(8)
    private val directory = File(context.cacheDir, "editor-$run")
    private val created = mutableListOf<Uri>()
    private val sessions = ViewModelStore()
    val scope = MainScope()
    val drafts = PhotoDraftStore(File(directory, "drafts"))
    val clipboard = AdjustmentClipboardStore(AtomicFile(File(directory, "adjustments.json")))
    private val publisher = MediaStorePublisher(resolver, PublishJournal(context), Clock.systemUTC(), scope)
    val saver = PhotoSaver(resolver, publisher, context.cacheDir)
    val services = services(drafts)

    fun services(drafts: PhotoDraftStore) = PhotoEditorServices(
        resolver = MediaResolver(resolver, MediaStoreSource(resolver)),
        decoder = PhotoDecoder(resolver),
        budget = MemoryBudget(Int.MAX_VALUE),
        drafts = drafts,
        clipboard = clipboard,
        saver = saver,
    )

    fun text(@StringRes id: Int): String = context.getString(id)

    fun scratch(name: String): File = File(directory.apply { mkdirs() }, name)

    fun delete(file: MediaFile) = resolver.delete(file.contentUri, null, null)

    fun photo(bitmap: Bitmap, encoding: PhotoEncoding = PhotoEncoding.PNG): MediaFile {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "fixture-$run-${created.size}.${encoding.extension}")
            put(MediaStore.Images.Media.MIME_TYPE, encoding.type.value)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/fixtures-$run/")
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = requireNotNull(resolver.insert(collection, values)).also(created::add)
        requireNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(encoding.format, FULL_QUALITY, it) }
        return file(uri)
    }

    fun file(uri: Uri): MediaFile = runBlocking {
        val found = services.resolver.resolve(requireNotNull(ContentUri.of(uri))) as Resolution.Found
        found.file
    }

    fun saveLibraryCopy(file: MediaFile, recipe: PhotoRecipe): SaveResult =
        runBlocking { saver.save(file, recipe, SaveDestination.LibraryCopy, LocationTags.KEEP) }

    fun target(file: MediaFile, destination: SaveDestination = SaveDestination.LibraryCopy) =
        EditTarget(requireNotNull(ContentUri.of(file.contentUri)), destination, EditCaller.THIS_APP)

    fun session(target: EditTarget, services: PhotoEditorServices = this.services): EditorSession {
        val provider = ViewModelProvider(sessions, EditorSession.factory(target, services))
        return provider[target.source.text, EditorSession::class.java]
    }

    fun edit(file: MediaFile, services: PhotoEditorServices = this.services): PhotoEdit =
        runBlocking { session(target(file), services).editing() }

    fun keep(photo: SavedPhoto) {
        created += photo.uri
    }

    fun saved(photo: SavedPhoto): Bitmap = decode(photo.also(::keep).uri)

    fun decode(uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    fun bytes(file: MediaFile): ByteArray =
        requireNotNull(resolver.openInputStream(file.contentUri)).use { it.readBytes() }

    override fun after() {
        runBlocking(Dispatchers.Main) { sessions.clear() }
        scope.cancel()
        created.forEach { resolver.delete(it, null, null) }
        directory.deleteRecursively()
    }
}

suspend fun EditorSession.editing(): PhotoEdit = phase.filterIsInstance<EditorPhase.Editing>().first().edit

suspend fun EditorSession.finished(): SavedPhoto? = phase.filterIsInstance<EditorPhase.Finished>().first().saved

fun solid(width: Int, height: Int, color: Int): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

fun toned(color: Int, recipe: PhotoRecipe): Int =
    ArgbImage(1, 1).apply {
        pixels.put(0, color)
        adjustTone(recipe.color, recipe.filter)
    }.pixels.get(0)

fun Bitmap.pixelsCount(predicate: (Int) -> Boolean): Int {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return pixels.count(predicate)
}
