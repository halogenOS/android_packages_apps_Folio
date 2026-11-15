// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import org.halogenos.apps.folio.edit.output.ShortSide
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportWorkloadTest {
    @Test
    fun aShortSideFallsIntoTheSmallestBucketThatHoldsIt() {
        assertEquals(ExportSizeBucket.UP_TO_480, ExportSizeBucket.of(ShortSide(480)))
        assertEquals(ExportSizeBucket.UP_TO_720, ExportSizeBucket.of(ShortSide(481)))
        assertEquals(ExportSizeBucket.UP_TO_1080, ExportSizeBucket.of(ShortSide(1_080)))
        assertEquals(ExportSizeBucket.UP_TO_2160, ExportSizeBucket.of(ShortSide(2_160)))
        assertEquals(ExportSizeBucket.ABOVE_2160, ExportSizeBucket.of(ShortSide(2_161)))
    }
}
