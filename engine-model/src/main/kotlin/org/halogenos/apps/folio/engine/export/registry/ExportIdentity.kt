// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.digest.digestToHex
import org.halogenos.apps.folio.core.digest.sha256Digest
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.engine.export.plan.SaveKind

@Serializable(with = ExportIdSerializer::class)
@JvmInline
value class ExportId(val value: UUID) {
    companion object {
        fun random() = ExportId(UUID.randomUUID())
    }
}

object ExportIdSerializer : KSerializer<ExportId> {
    override val descriptor = PrimitiveSerialDescriptor("ExportId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ExportId) = encoder.encodeString(value.value.toString())

    override fun deserialize(decoder: Decoder) = ExportId(UUID.fromString(decoder.decodeString()))
}

@Serializable
@JvmInline
value class ExportSource(val contentUri: String) {
    init {
        require(contentUri.isNotBlank()) { "An export source names its content" }
    }

    val digest: String get() = sha256Digest().apply { update(contentUri.encodeToByteArray()) }.digestToHex()
}

val ContentUri.exportSource: ExportSource get() = ExportSource(text)

@Serializable
data class ExportIdentity(val id: ExportId, val source: ExportSource, val kind: SaveKind) {
    fun toText(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun ofText(text: String): ExportIdentity = Json.decodeFromString(serializer(), text)
    }
}
