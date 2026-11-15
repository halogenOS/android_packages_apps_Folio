// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.ModuleState

fun <S : ModuleState> EditModule<S>.encoded(state: S): JsonObject =
    Json.encodeToJsonElement(this.state.serializer, state).jsonObject

fun <S : ModuleState> EditModule<S>.decoded(json: JsonElement): S = Json.decodeFromJsonElement(state.serializer, json)

fun <S : ModuleState> EditModule<S>.roundTripped(state: S): S = decoded(encoded(state))

fun JsonObject.with(key: String, value: JsonElement): JsonObject = JsonObject(this + (key to value))
