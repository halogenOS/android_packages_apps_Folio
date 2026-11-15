// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceContainerTest {
    @Test
    fun onlyAnMp4TrackDurationDeclaresTheEndOfItsPresentation() {
        val duration = MediaDuration(2_000_000)

        assertEquals(SourceTime(2_000_000), SourceContainer.MP4.presentationEnd(duration))
        assertNull(SourceContainer.MATROSKA.presentationEnd(duration))
        assertNull(SourceContainer.MP4.presentationEnd(null))
    }
}
