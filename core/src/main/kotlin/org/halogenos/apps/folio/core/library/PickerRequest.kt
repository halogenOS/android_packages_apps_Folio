// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.halogenos.apps.folio.core.media.MIME_WILDCARD
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.isMimePart

@Serializable(with = MimePatternSerializer::class)
data class MimePattern private constructor(val group: String, val subtype: String) {
    val value: String get() = "$group/$subtype"

    fun matches(type: MimeType): Boolean =
        group == MIME_WILDCARD || (group == type.group && (subtype == MIME_WILDCARD || subtype == type.subtype))

    fun matches(file: MediaFile): Boolean =
        file.type?.let(::matches) ?: (subtype == MIME_WILDCARD && (group == MIME_WILDCARD || group == file.kind.group))

    companion object {
        val ANY = MimePattern(MIME_WILDCARD, MIME_WILDCARD)

        fun of(type: MimeType) = MimePattern(type.group, type.subtype)

        fun of(kind: MediaKind) = MimePattern(kind.group, MIME_WILDCARD)

        fun parse(text: String): MimePattern? {
            val normalized = text.trim().lowercase()
            val group = normalized.substringBefore('/')
            return when (normalized) {
                ANY.value -> ANY
                "$group/$MIME_WILDCARD" -> MimePattern(group, MIME_WILDCARD).takeIf { isMimePart(group) }
                else -> MimeType.parse(normalized)?.let(::of)
            }
        }

        fun covering(files: Collection<MediaFile>): MimePattern {
            require(files.isNotEmpty()) { "Shared media needs at least one file" }
            files.map(MediaFile::type).distinct().singleOrNull()?.let { return of(it) }
            return files.map(MediaFile::kind).distinct().singleOrNull()?.let(::of) ?: ANY
        }
    }
}

internal object MimePatternSerializer : KSerializer<MimePattern> {
    override val descriptor = PrimitiveSerialDescriptor("MimePattern", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: MimePattern) = encoder.encodeString(value.value)

    override fun deserialize(decoder: Decoder): MimePattern {
        val text = decoder.decodeString()
        return MimePattern.parse(text) ?: throw SerializationException("\"$text\" is no MIME pattern")
    }
}

data class PickerRequest(val accepted: List<MimePattern>, val multiple: Boolean)
