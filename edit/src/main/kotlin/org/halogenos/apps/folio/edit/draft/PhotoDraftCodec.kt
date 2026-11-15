// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.halogenos.apps.folio.edit.history.HistoryStack
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.history.HistoryStep
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.strictJson

@Serializable
enum class DraftOrigin {
    @SerialName("library")
    LIBRARY,

    @SerialName("grant")
    GRANT,
}

data class PhotoDraftHeader(val source: String, val origin: DraftOrigin)

data class PhotoDraft(val header: PhotoDraftHeader, val history: HistoryState<PhotoRecipe>)

sealed interface PhotoDraftRead<out T> {
    data class Read<T>(val value: T) : PhotoDraftRead<T>

    data class UnknownVersion(val version: Int) : PhotoDraftRead<Nothing>

    data class Malformed(val failure: DecodeFailure) : PhotoDraftRead<Nothing>
}

@Serializable
private class StoredHeader(val version: Int, val source: String, val origin: DraftOrigin)

@Serializable
private sealed interface StoredRecord {
    @Serializable
    @SerialName("snapshot")
    class Snapshot(val current: PhotoRecipe, val undo: List<PhotoRecipe>, val redo: List<PhotoRecipe>) : StoredRecord

    @Serializable
    @SerialName("change")
    class Change(val recipe: PhotoRecipe) : StoredRecord

    @Serializable
    @SerialName("undo")
    data object Undo : StoredRecord

    @Serializable
    @SerialName("redo")
    data object Redo : StoredRecord
}

object PhotoDraftCodec {
    const val FORMAT_VERSION = 1
    private const val RECORD_END = '\n'

    fun start(draft: PhotoDraft): String {
        val header = StoredHeader(FORMAT_VERSION, draft.header.source, draft.header.origin)
        val history = draft.history
        val snapshot = StoredRecord.Snapshot(history.committed, history.undo.toList(), history.redo.toList())
        return line(StoredHeader.serializer(), header) + line(StoredRecord.serializer(), snapshot)
    }

    fun step(step: HistoryStep<PhotoRecipe>): String {
        val record = when (step) {
            is HistoryStep.Changed -> StoredRecord.Change(step.after.current)
            is HistoryStep.Undone -> StoredRecord.Undo
            is HistoryStep.Redone -> StoredRecord.Redo
        }
        return line(StoredRecord.serializer(), record)
    }

    fun readHeader(text: String): PhotoDraftRead<PhotoDraftHeader> {
        val header = decodeOrElse({ decode(StoredHeader.serializer(), records(text).firstOrNull()) }) {
            return PhotoDraftRead.Malformed(it)
        }
        if (header.version != FORMAT_VERSION) return PhotoDraftRead.UnknownVersion(header.version)
        return PhotoDraftRead.Read(PhotoDraftHeader(header.source, header.origin))
    }

    fun read(text: String): PhotoDraftRead<PhotoDraft> {
        val header = when (val read = readHeader(text)) {
            is PhotoDraftRead.Read -> read.value
            is PhotoDraftRead.UnknownVersion -> return read
            is PhotoDraftRead.Malformed -> return read
        }
        val history = decodeOrElse({ replay(records(text).drop(1)) }) { return PhotoDraftRead.Malformed(it) }
        return PhotoDraftRead.Read(PhotoDraft(header, history))
    }

    private fun records(text: String): List<String> = text.split(RECORD_END).dropLast(1)

    private fun replay(lines: List<String>): HistoryState<PhotoRecipe> {
        val snapshot = decode(StoredRecord.serializer(), lines.firstOrNull())
        require(snapshot is StoredRecord.Snapshot) { "A photo draft starts from a snapshot" }
        val start = HistoryState(snapshot.current, HistoryStack.of(snapshot.undo), HistoryStack.of(snapshot.redo))
        return lines.drop(1).fold(start) { history, line -> decode(StoredRecord.serializer(), line).applyTo(history) }
    }

    private fun StoredRecord.applyTo(history: HistoryState<PhotoRecipe>): HistoryState<PhotoRecipe> =
        when (this) {
            is StoredRecord.Snapshot -> throw IllegalArgumentException("A photo draft holds one snapshot")
            is StoredRecord.Change -> history.changedTo(recipe)
            StoredRecord.Undo -> requireNotNull(history.undone()) { "A photo draft undoes past its first change" }
            StoredRecord.Redo -> requireNotNull(history.redone()) { "A photo draft redoes past its last change" }
        }

    private fun <T> decode(serializer: KSerializer<T>, line: String?): T =
        strictJson.decodeFromString(serializer, line ?: throw SerializationException("A photo draft record is missing"))

    private fun <T> line(serializer: KSerializer<T>, value: T): String =
        strictJson.encodeToString(serializer, value) + RECORD_END
}
