// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceIntervalSerializer
import org.halogenos.apps.folio.edit.video.SourceTimeSerializer
import org.halogenos.apps.folio.edit.video.VideoCuts

@Serializable(with = SalvagedSerializer::class)
internal sealed interface Salvaged<out T> {
    data class Read<T>(val value: T) : Salvaged<T>

    data class Unreadable(val stored: JsonElement, val failure: DecodeFailure) : Salvaged<Nothing>
}

internal class SalvagedSerializer<T>(private val value: KSerializer<T>) : KSerializer<Salvaged<T>> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun serialize(encoder: Encoder, value: Salvaged<T>) {
        val json = encoder as? JsonEncoder ?: throw SerializationException("A draft part is written as JSON")
        when (value) {
            is Salvaged.Read -> json.encodeSerializableValue(this.value, value.value)
            is Salvaged.Unreadable -> json.encodeJsonElement(value.stored)
        }
    }

    override fun deserialize(decoder: Decoder): Salvaged<T> {
        val json = decoder as? JsonDecoder ?: throw SerializationException("A draft part is read from JSON")
        val stored = json.decodeJsonElement()
        return decodeOrElse({ Salvaged.Read(json.json.decodeFromJsonElement(value, stored)) }) {
            Salvaged.Unreadable(stored, it)
        }
    }
}

@Serializable
internal class StoredDraft(
    val version: Int,
    val source: SourceIdentity,
    val document: StoredDocument,
    val undo: List<Salvaged<StoredDocument>>? = null,
    val redo: List<Salvaged<StoredDocument>>? = null,
    val output: Salvaged<OutputPreset>? = null,
    val position: Salvaged<@Serializable(with = SourceTimeSerializer::class) SourceTime>? = null,
    val ui: Salvaged<VideoDraftUi>? = null,
)

@Serializable
internal class StoredDocument(val cuts: VideoCuts, val modules: List<Salvaged<StoredEntry>>)

@Serializable
internal class StoredEntry(
    val module: ModuleId,
    @Serializable(with = EditScopeSerializer::class) val scope: EditScope,
    val state: JsonElement,
)

internal object EditScopeSerializer : KSerializer<EditScope> {
    private const val WHOLE = "whole"

    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun serialize(encoder: Encoder, value: EditScope) =
        when (value) {
            EditScope.Whole -> encoder.encodeString(WHOLE)
            is EditScope.Part -> encoder.encodeSerializableValue(SourceIntervalSerializer, value.source)
        }

    override fun deserialize(decoder: Decoder): EditScope {
        val json = decoder as? JsonDecoder ?: throw SerializationException("A scope is read from JSON")
        val element = json.decodeJsonElement()
        return if (element is JsonPrimitive && element.isString && element.content == WHOLE) {
            EditScope.Whole
        } else {
            EditScope.Part(json.json.decodeFromJsonElement(SourceIntervalSerializer, element))
        }
    }
}
