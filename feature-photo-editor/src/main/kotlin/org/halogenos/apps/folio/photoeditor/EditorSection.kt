// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.annotation.StringRes
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.photo.PhotoRecipe

enum class EditorSection(@param:StringRes val label: Int) {
    ADJUST(R.string.editor_adjust),
    FILTERS(R.string.editor_filters),
    CROP(R.string.editor_crop),
    MARKUP(R.string.editor_markup),
    ;

    fun shown(recipe: PhotoRecipe): PhotoRecipe =
        when (this) {
            ADJUST, FILTERS -> recipe
            CROP -> recipe.copy(geometry = recipe.geometry.withoutCrop())
            MARKUP -> recipe.copy(markup = MarkupAnnotations())
        }
}
