// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.edit.video.InputRef

internal fun VideoDocument.photoAdjustments(scope: EditScope): PhotoRecipe =
    PhotoRecipe(color = modules.effective(ColorModule, scope), filter = modules.effective(FilterModule, scope))

internal fun VideoDocument.withPhotoAdjustments(scope: EditScope, adjustments: PhotoRecipe): VideoDocument =
    with(ColorModule, scope, adjustments.color).with(FilterModule, scope, adjustments.filter)

internal val HistoryState<VideoDocument>.referencedInputs: List<InputRef>
    get() = (listOfNotNull(current, gestureStart) + undo.toList() + redo.toList()).flatMap { it.inputs }
