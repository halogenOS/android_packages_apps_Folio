// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.editortest

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ReceivedPhoto(
    val uri: String,
    val type: String?,
    val resultType: String?,
    val decodedType: String?,
    val width: Int,
    val height: Int,
    val cornerAlpha: Int,
)

@Serializable
data class EditReceipt(val result: Int, val sourceUnchanged: Boolean, val photo: ReceivedPhoto? = null) {
    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String): EditReceipt = Json.decodeFromString(serializer(), text)
    }
}
