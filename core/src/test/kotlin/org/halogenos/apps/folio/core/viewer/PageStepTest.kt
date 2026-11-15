// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageStepTest {
    @Test
    fun `the start edge steps back, the middle stays and the end edge steps forward`() {
        assertEquals(PageStep.PREVIOUS, PageStep.atEdge(0f))
        assertNull(PageStep.atEdge(0.5f))
        assertEquals(PageStep.NEXT, PageStep.atEdge(1f))
    }
}
