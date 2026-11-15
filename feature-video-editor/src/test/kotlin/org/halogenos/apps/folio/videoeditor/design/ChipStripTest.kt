// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import org.junit.Assert.assertEquals
import org.junit.Test

class ChipStripTest {
    @Test
    fun anItemInsideTheViewDoesNotScroll() {
        assertEquals(0, revealDelta(offset = 20, size = 40, start = 0, end = 100))
    }

    @Test
    fun anItemCutOffAtTheStartScrollsBackByTheHiddenPart() {
        assertEquals(-15, revealDelta(offset = -15, size = 40, start = 0, end = 100))
    }

    @Test
    fun anItemCutOffAtTheEndScrollsForwardByTheHiddenPart() {
        assertEquals(25, revealDelta(offset = 85, size = 40, start = 0, end = 100))
    }
}
