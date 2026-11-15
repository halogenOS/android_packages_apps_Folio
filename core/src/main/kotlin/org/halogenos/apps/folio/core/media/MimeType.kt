// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

internal const val MIME_WILDCARD = "*"

internal fun isMimePart(part: String) = part.isNotEmpty() && '/' !in part && MIME_WILDCARD !in part

data class MimeType private constructor(val group: String, val subtype: String) {
    constructor(text: String) : this(text.lowercase().substringBefore('/'), text.lowercase().substringAfter('/', ""))

    init {
        require(isMimePart(group) && isMimePart(subtype)) { "Not a MIME type: $group/$subtype" }
    }

    val value: String get() = "$group/$subtype"

    val kind: MediaKind? get() = MediaKind.of(this)

    companion object {
        fun parse(text: String): MimeType? =
            text.lowercase().split('/').takeIf { parts -> parts.size == 2 && parts.all(::isMimePart) }
                ?.let { (group, subtype) -> MimeType(group, subtype) }
    }
}

enum class MediaKind(val group: String) {
    IMAGE("image"),
    VIDEO("video"),
    ;

    companion object {
        fun of(type: MimeType): MediaKind? = entries.singleOrNull { it.group == type.group }
    }
}
