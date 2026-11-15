// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.publish

import java.time.Instant
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameFactsTest {
    @Test
    fun `the frame time extends the capture date of the source`() {
        assertEquals(
            Instant.ofEpochMilli(1_700_000_016_016L),
            frameTaken(Instant.ofEpochMilli(1_700_000_000_000L), SourceTime(16_016_000)),
        )
    }

    @Test
    fun `a source without a capture date gives the frame none`() {
        assertNull(frameTaken(null, SourceTime(16_016_000)))
    }

    @Test
    fun `the capture date becomes an exact UTC EXIF date`() {
        assertEquals(
            ExifDate("2023:11:14 22:13:36", "+00:00", "016"),
            Instant.ofEpochMilli(1_700_000_016_016L).toExifDate(),
        )
    }

    @Test
    fun `the frame suffix names minutes, seconds and milliseconds`() {
        assertEquals("frame-01m02s003", frameSuffix(SourceTime(62_003_400)))
    }
}
