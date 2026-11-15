// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.draft.DraftOrigin
import org.halogenos.apps.folio.edit.draft.PhotoDraft
import org.halogenos.apps.folio.edit.draft.PhotoDraftCodec
import org.halogenos.apps.folio.edit.draft.PhotoDraftHeader
import org.halogenos.apps.folio.edit.draft.PhotoDraftRead
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.history.HistoryStep
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.store.extensions.android.util.replaceText
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.Resolution

private const val DRAFT_EXTENSION = "draft"
private const val UNREADABLE_EXTENSION = ".unreadable"

class PhotoDraftStore(private val directory: File) {
    suspend fun read(source: ContentUri): StoredRead<PhotoDraft> = withContext(Dispatchers.IO) {
        val file = fileOf(source)
        val read = file.readStored { PhotoDraftCodec.read(it).toStored() }
        when (read) {
            is StoredRead.Read -> file.compactOrKeepAsIs(read.value)
            is StoredRead.Unreadable -> file.moveAsideOrKeepInPlace()
            StoredRead.Missing -> Unit
        }
        read
    }

    suspend fun start(source: ContentUri, origin: DraftOrigin, history: HistoryState<PhotoRecipe>) =
        withContext(Dispatchers.IO) {
            val draft = PhotoDraft(PhotoDraftHeader(source.text, origin), history)
            fileOf(source).replaceText(PhotoDraftCodec.start(draft))
        }

    suspend fun append(source: ContentUri, step: HistoryStep<PhotoRecipe>) = withContext(Dispatchers.IO) {
        FileOutputStream(fileOf(source).baseFile, true).use { stream ->
            stream.write(PhotoDraftCodec.step(step).encodeToByteArray())
            stream.fd.sync()
        }
    }

    suspend fun delete(source: ContentUri) = withContext(Dispatchers.IO) { fileOf(source).delete() }

    suspend fun deleteDraftsOfLostPhotos(resolver: MediaResolver) = withContext(Dispatchers.IO) {
        val drafts = directory.listFiles { file -> file.extension == DRAFT_EXTENSION }.orEmpty().sorted()
        drafts.map(::AtomicFile).forEach { file ->
            when (val read = file.readStored { PhotoDraftCodec.readHeader(it).toStored() }) {
                is StoredRead.Read -> if (!read.value.keptWith(resolver)) file.delete()
                is StoredRead.Unreadable -> file.moveAsideOrKeepInPlace()
                StoredRead.Missing -> Unit
            }
        }
    }

    private suspend fun PhotoDraftHeader.keptWith(resolver: MediaResolver): Boolean {
        val content = ContentUri.of(source) ?: return false
        return when (resolver.resolve(content)) {
            is Resolution.Found, Resolution.Unavailable -> true
            Resolution.Missing, Resolution.NotMedia -> false
            is Resolution.Denied -> when (origin) {
                DraftOrigin.LIBRARY -> true
                DraftOrigin.GRANT -> false
            }
        }
    }

    private fun fileOf(source: ContentUri): AtomicFile = directory.draftOf(source, DRAFT_EXTENSION)

    private fun AtomicFile.compactOrKeepAsIs(draft: PhotoDraft) {
        try {
            replaceText(PhotoDraftCodec.start(draft))
        } catch (_: IOException) {
        }
    }

    private fun AtomicFile.moveAsideOrKeepInPlace() {
        try {
            val aside = File.createTempFile(baseFile.nameWithoutExtension, UNREADABLE_EXTENSION, directory)
            Files.move(baseFile.toPath(), aside.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
        }
    }

    private fun <T> PhotoDraftRead<T>.toStored(): StoredRead<T> = when (this) {
        is PhotoDraftRead.Read -> StoredRead.Read(value)
        is PhotoDraftRead.UnknownVersion -> StoredRead.Unreadable(StoredFailure.UnknownVersion(version))
        is PhotoDraftRead.Malformed -> StoredRead.Unreadable(StoredFailure.Malformed(failure))
    }
}
