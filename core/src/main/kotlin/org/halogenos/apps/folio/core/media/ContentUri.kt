// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

import kotlinx.serialization.Serializable

private const val CONTENT_SCHEME = "content"

@Serializable
@JvmInline
value class ContentUri(val text: String) {
    init {
        require(text.substringBefore(':', missingDelimiterValue = "") == CONTENT_SCHEME) {
            "Not a content URI: $text"
        }
    }

    companion object {
        fun of(text: String): ContentUri? =
            text.takeIf { it.substringBefore(':', missingDelimiterValue = "") == CONTENT_SCHEME }?.let(::ContentUri)
    }
}
