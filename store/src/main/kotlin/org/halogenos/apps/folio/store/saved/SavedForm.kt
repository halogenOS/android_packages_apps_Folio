// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.saved

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

fun <T> KSerializer<T>.save(value: T): String = Json.encodeToString(this, value)

fun <T> KSerializer<T>.restore(saved: String): T? =
    try {
        Json.decodeFromString(this, saved)
    } catch (_: IllegalArgumentException) {
        null
    }
