// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.draft.VideoDraftCodec
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.store.extensions.android.util.replace
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.Resolution

private const val VIDEO_DRAFT_EXTENSION = "video-draft"

val StoredRead<DraftRead>.restoredDraft: VideoDraft?
    get() = when (this) {
        is StoredRead.Read -> (value as? DraftRead.Restored)?.draft
        StoredRead.Missing, is StoredRead.Unreadable -> null
    }

class VideoDraftStore(private val directory: File) {
    private val turns = Mutex()

    suspend fun read(source: ContentUri, facts: SourceFacts, registry: ModuleRegistry): StoredRead<DraftRead> =
        inTurn {
            try {
                directory.draftOf(source, VIDEO_DRAFT_EXTENSION).openRead().use {
                    StoredRead.Read(VideoDraftCodec.read(it, facts, registry))
                }
            } catch (_: FileNotFoundException) {
                StoredRead.Missing
            } catch (failure: IOException) {
                StoredRead.Unreadable(StoredFailure.Io(failure))
            }
        }

    suspend fun write(source: ContentUri, facts: SourceFacts, draft: VideoDraft) = inTurn {
        directory.draftOf(source, VIDEO_DRAFT_EXTENSION).replace { VideoDraftCodec.write(draft, facts.identity, it) }
    }

    suspend fun delete(source: ContentUri) = inTurn { directory.draftOf(source, VIDEO_DRAFT_EXTENSION).delete() }

    suspend fun inputsOfOtherDrafts(source: ContentUri, registry: ModuleRegistry): Set<ContentUri> = inTurn {
        val own = directory.draftOf(source, VIDEO_DRAFT_EXTENSION).baseFile
        directory.listFiles { file -> file.extension == VIDEO_DRAFT_EXTENSION && file != own }.orEmpty()
            .flatMapTo(HashSet()) { file -> readInputsOf(AtomicFile(file), registry) }
    }

    suspend fun deleteDraftsOfLostVideos(resolver: MediaResolver) {
        val drafts = inTurn {
            directory.listFiles { file -> file.extension == VIDEO_DRAFT_EXTENSION }.orEmpty().sorted()
        }
        drafts.map(::AtomicFile).forEach { file ->
            val source = inTurn { readSourceOf(file) } ?: return@forEach
            val lost = when (resolver.resolve(source)) {
                is Resolution.Found, Resolution.Unavailable, is Resolution.Denied -> false
                Resolution.Missing, Resolution.NotMedia -> true
            }
            if (lost) inTurn { file.delete() }
        }
    }

    private fun readInputsOf(file: AtomicFile, registry: ModuleRegistry): Set<ContentUri> = try {
        file.openRead().use { VideoDraftCodec.readInputs(it, registry) }
    } catch (_: IOException) {
        emptySet()
    }

    private fun readSourceOf(file: AtomicFile): ContentUri? = try {
        file.openRead().use(VideoDraftCodec::readSource)?.let { ContentUri.of(it.value) }
    } catch (_: IOException) {
        null
    }

    private suspend fun <T> inTurn(access: () -> T): T = withContext(Dispatchers.IO) { turns.withLock { access() } }
}
