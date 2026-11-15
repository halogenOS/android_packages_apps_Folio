// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.photo

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.geometry.GeometryRecipe
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.geometry.toRecipe
import org.halogenos.apps.folio.edit.strictJson
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState

@Serializable
data class PhotoRecipe(
    @Required val geometry: GeometryState = GeometryState(),
    @Required val color: ColorState = ColorState(),
    @Required val filter: FilterState = FilterState(),
    @Required val markup: MarkupAnnotations = MarkupAnnotations(),
) {
    val changed: Boolean
        get() = filter.renders || copy(filter = DEFAULT.filter) != DEFAULT

    val geometryRecipe: GeometryRecipe get() = geometry.operations.toRecipe()

    fun turned(): PhotoRecipe = copy(geometry = geometry.turned())

    fun withoutGeometry(): PhotoRecipe = PhotoRecipe(color = color, filter = filter)

    fun withAdjustmentsOf(other: PhotoRecipe): PhotoRecipe = copy(color = other.color, filter = other.filter)

    fun encode(): String = strictJson.encodeToString(serializer(), this)

    companion object {
        private val DEFAULT = PhotoRecipe()

        fun decode(text: String): PhotoRecipe = strictJson.decodeFromString(serializer(), text)
    }
}
