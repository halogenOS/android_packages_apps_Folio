// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.Rotation
import org.junit.Assert.assertEquals
import org.junit.Test

class GraphSegmentsTest {
    private val first = listOf(ToneMapPass(ColorTransfer.HLG))
    private val second = listOf(BoxHalving(PixelSize(960, 540)))

    private val result = listOf(
        GraphSegment(TimeInterval(ResultTime(0), ResultTime(500)), first),
        GraphSegment(TimeInterval(ResultTime(500), ResultTime(1_000)), second),
    )

    private val geometry = OutputGeometry(PixelSize(1920, 1080), Rotation.DEGREES_0)

    @Test
    fun `a time takes the passes of the segment it lies in and the end those of the last`() {
        assertEquals(first, result.passesAt(ResultTime(499)))
        assertEquals(second, result.passesAt(ResultTime(500)))
        assertEquals(second, result.passesAt(ResultTime(1_000)))
    }

    @Test
    fun `source segments decide where the graph has them`() {
        val source = listOf(GraphSegment(TimeInterval(SourceTime(0), SourceTime(2_000)), second))
        val graph = VideoGraphSpec(result, geometry, sourceSegments = source)
        assertEquals(second, graph.passesAt(SourceTime(100), ResultTime(100)))
        assertEquals(first, graph.copy(sourceSegments = emptyList()).passesAt(SourceTime(100), ResultTime(100)))
    }
}
