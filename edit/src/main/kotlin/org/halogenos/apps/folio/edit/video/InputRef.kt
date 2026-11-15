// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import java.time.Instant
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.ContentUri

@Serializable
data class InputRef(
    val uri: ContentUri,
    val size: Long?,
    @Serializable(with = EpochMillisecondSerializer::class) val modified: Instant?,
    val name: String,
    val digest: String?,
) {
    init {
        require(size == null || size >= 0) { "An input size cannot be negative" }
        require(name.isNotEmpty()) { "An input needs a name" }
        require(digest == null || SHA_256.matches(digest)) { "A digest is a lower-case SHA-256" }
    }

    fun matches(other: InputRef): Boolean =
        uri == other.uri && if (digest != null && other.digest != null) digest == other.digest else sameFile(other)

    private fun sameFile(other: InputRef): Boolean =
        size != null && modified != null && size == other.size && modified == other.modified

    companion object {
        private val SHA_256 = Regex("[0-9a-f]{64}")
    }
}
