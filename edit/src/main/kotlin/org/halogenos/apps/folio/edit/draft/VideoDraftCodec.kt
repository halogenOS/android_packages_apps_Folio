// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleEntry
import org.halogenos.apps.folio.edit.document.ModuleKey
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.ReadsInputs
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.strictJson
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity

object VideoDraftCodec {
    const val FORMAT_VERSION = 1

    @OptIn(ExperimentalSerializationApi::class)
    fun read(input: InputStream, facts: SourceFacts, registry: ModuleRegistry): DraftRead {
        val stored = decodeOrElse({ strictJson.decodeFromStream(StoredDraft.serializer(), input) }) {
            return DraftRead.Rejected(DraftRejection.Malformed(it))
        }
        return DraftReader(facts, registry).read(stored)
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun readSource(input: InputStream): SourceIdentity? =
        decodeOrElse({ strictJson.decodeFromStream(StoredDraft.serializer(), input).source }) { null }

    @OptIn(ExperimentalSerializationApi::class)
    fun readInputs(input: InputStream, registry: ModuleRegistry): Set<ContentUri> {
        val stored = decodeOrElse({ strictJson.decodeFromStream(StoredDraft.serializer(), input) }) {
            return emptySet()
        }
        val documents = listOf(stored.document) + (stored.undo.orEmpty() + stored.redo.orEmpty()).readValues()
        return documents.flatMap { it.modules.readValues() }.flatMapTo(HashSet()) { entry ->
            val module = registry[entry.module] ?: return@flatMapTo emptyList()
            val state = decodeOrElse({ strictJson.decodeFromJsonElement(module.state.serializer, entry.state) }) {
                return@flatMapTo emptyList()
            }
            (state as? ReadsInputs)?.inputs.orEmpty().map { it.uri }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun write(draft: VideoDraft, source: SourceIdentity, output: OutputStream) {
        val stored = StoredDraft(
            version = FORMAT_VERSION,
            source = source,
            document = stored(draft.document),
            undo = draft.undo.map { Salvaged.Read(stored(it)) },
            redo = draft.redo.map { Salvaged.Read(stored(it)) },
            output = Salvaged.Read(draft.output),
            position = Salvaged.Read(draft.sourcePosition),
            ui = Salvaged.Read(draft.ui),
        )
        strictJson.encodeToStream(StoredDraft.serializer(), stored, output)
    }

    private fun stored(document: VideoDocument): StoredDocument =
        StoredDocument(document.cuts, document.modules.stored.map { Salvaged.Read(it.stored()) })

    private fun <S : ModuleState> ModuleEntry<S>.stored(): StoredEntry =
        StoredEntry(module.id, scope, strictJson.encodeToJsonElement(module.state.serializer, state))
}

private fun <T> List<Salvaged<T>>.readValues(): List<T> = filterIsInstance<Salvaged.Read<T>>().map { it.value }

private class DraftReader(private val facts: SourceFacts, private val registry: ModuleRegistry) {
    private val dropped = mutableListOf<DroppedPart>()

    fun read(stored: StoredDraft): DraftRead {
        if (stored.version != VideoDraftCodec.FORMAT_VERSION) {
            return DraftRead.Rejected(DraftRejection.UnknownVersion(stored.version))
        }
        if (stored.source != facts.identity) return DraftRead.Rejected(DraftRejection.OtherSource)
        stored.document.cuts.mismatchWith(facts)?.let { return DraftRead.Rejected(DraftRejection.CutsDoNotFit(it)) }
        val document = document(stored.document)
        val draft = VideoDraft(
            document = document,
            undo = history(stored.undo, DraftPart.UndoHistory, DraftPart::UndoEntry),
            redo = history(stored.redo, DraftPart.RedoHistory, DraftPart::RedoEntry),
            sourcePosition = position(stored.position),
            output = part(stored.output, DraftPart.Output) ?: OutputPreset.Original,
            ui = ui(stored.ui, document),
        )
        return DraftRead.Restored(draft, dropped.toList())
    }

    private fun document(stored: StoredDocument): VideoDocument {
        val seen = HashSet<ModuleKey>()
        val modules = stored.modules.fold(ModuleStates.EMPTY) { states, salvaged ->
            when (salvaged) {
                is Salvaged.Read -> states.withEntry(salvaged.value, stored, seen)
                is Salvaged.Unreadable ->
                    states.also { drop(DraftPart.UnreadableModule, DropReason.Unreadable(salvaged.failure)) }
            }
        }
        return VideoDocument(stored.cuts, modules)
    }

    private fun ModuleStates.withEntry(
        entry: StoredEntry,
        stored: StoredDocument,
        seen: MutableSet<ModuleKey>,
    ): ModuleStates {
        val part = DraftPart.Module(entry.module)
        val module = registry[entry.module] ?: return also { drop(part, DropReason.UnknownModule) }
        val scope = entry.scope
        return when {
            scope.kind !in module.scopes -> also { drop(part, DropReason.ScopeNotOffered) }
            scope is EditScope.Part && !stored.cuts.hasPart(scope.source) -> also { drop(part, DropReason.NotAPart) }
            else -> withDecoded(module, scope, entry.state, part, seen)
        }
    }

    private fun <S : ModuleState> ModuleStates.withDecoded(
        module: EditModule<S>,
        scope: EditScope,
        stored: JsonElement,
        part: DraftPart,
        seen: MutableSet<ModuleKey>,
    ): ModuleStates {
        val state = decodeOrElse({ strictJson.decodeFromJsonElement(module.state.serializer, stored) }) { failure ->
            return also { drop(part, DropReason.Unreadable(failure)) }
        }
        if (!seen.add(ModuleKey(module.id, scope))) return also { drop(part, DropReason.Repeated) }
        return with(module, scope, state)
    }

    private fun history(
        entries: List<Salvaged<StoredDocument>>?,
        whole: DraftPart,
        partAt: (Int) -> DraftPart,
    ): List<VideoDocument> {
        if (entries == null) return emptyList<VideoDocument>().also { drop(whole, DropReason.Missing) }
        return entries.mapIndexedNotNull { index, entry ->
            val stored = part(entry, partAt(index)) ?: return@mapIndexedNotNull null
            val mismatch = stored.cuts.mismatchWith(facts) ?: return@mapIndexedNotNull document(stored)
            null.also { drop(partAt(index), DropReason.CutsDoNotFit(mismatch)) }
        }
    }

    private fun position(stored: Salvaged<SourceTime>?): SourceTime {
        val position = part(stored, DraftPart.Position) ?: return SourceTime.START
        if (position <= facts.end) return position
        drop(DraftPart.Position, DropReason.OutsideSource)
        return SourceTime.START
    }

    private fun ui(stored: Salvaged<VideoDraftUi>?, document: VideoDocument): VideoDraftUi {
        val ui = part(stored, DraftPart.Workspace) ?: return VideoDraftUi()
        val selection = ui.selection ?: return ui
        if (document.cuts.hasPart(selection)) return ui
        drop(DraftPart.Selection, DropReason.NotAPart)
        return ui.copy(selection = null)
    }

    private fun <T> part(stored: Salvaged<T>?, part: DraftPart): T? =
        when (stored) {
            null -> null.also { drop(part, DropReason.Missing) }
            is Salvaged.Read -> stored.value
            is Salvaged.Unreadable -> null.also { drop(part, DropReason.Unreadable(stored.failure)) }
        }

    private fun drop(part: DraftPart, reason: DropReason) {
        dropped += DroppedPart(part, reason)
    }
}
