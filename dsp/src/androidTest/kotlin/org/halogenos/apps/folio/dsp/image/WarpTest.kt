// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.dsp.NativeCallException
import org.halogenos.apps.folio.dsp.NativeFailure
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WarpTest {
    private val translation = ProjectiveMatrix.translation(2.0, 1.0)

    @Test
    fun aTranslationReadsTheShiftedSourcePixel() {
        val source = ArgbImage(8, 6).apply { repeat(48) { pixels.put(it, 0xff000000.toInt() or it) } }
        val target = ArgbImage(4, 4)
        source.warpInto(target, translation)
        assertEquals(0xff000000.toInt() or (1 * 8 + 2), target.pixels[0])
        assertEquals(0xff000000.toInt() or (4 * 8 + 5), target.pixels[3 * 4 + 3])
    }

    @Test
    fun anImageCannotBeWarpedIntoItself() {
        val image = ArgbImage(4, 4)
        val failure = assertThrows(NativeCallException::class.java) { image.warpInto(image, translation) }
        assertEquals(NativeFailure.OVERLAPPING, failure.failure)
    }
}
