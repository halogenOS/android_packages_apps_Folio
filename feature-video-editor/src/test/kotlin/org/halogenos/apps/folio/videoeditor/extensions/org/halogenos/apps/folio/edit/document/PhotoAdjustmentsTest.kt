// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.tools.fade.FadeEnd
import org.halogenos.apps.folio.edit.tools.fade.FadeModule
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoAdjustmentsTest {
    @Test
    fun photoAdjustmentsRoundTripWithoutGeometryAndWithoutTouchingFades() {
        val color = Adjustment.entries.fold(ColorState()) { state, adjustment ->
            state.with(adjustment, adjustment.fixedRange.last / 3)
        }
        val photo = PhotoRecipe(
            geometry = GeometryState().turned(),
            color = color,
            filter = FilterState(FilterStyle.entries.last(), strength = 4_321),
        )
        val fade = FadeModule.default.with(FadeEnd.IN, MediaDuration.ofSeconds(1))
        val document = twoSecondFacts().wholeDocument().with(FadeModule, EditScope.Whole, fade)

        val pasted = document.withPhotoAdjustments(EditScope.Whole, photo)

        assertEquals(photo.withoutGeometry(), pasted.photoAdjustments(EditScope.Whole))
        assertEquals(fade, pasted.modules[FadeModule, EditScope.Whole])
        assertEquals(document.cuts, pasted.cuts)
    }
}
