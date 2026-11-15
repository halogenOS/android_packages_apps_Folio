// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.gpu.FramePrecision
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.deviceBudget
import org.halogenos.apps.folio.gpu.testing.drawOnce
import org.halogenos.apps.folio.gpu.testing.onGl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlOutputTest {
    @Test
    fun aFlatColorComesBackFromThePackedPlanesInRgba16f() = flatColor(WorkingFormat.RGBA16F)

    @Test
    fun aFlatColorComesBackFromThePackedPlanesInRgba8() = flatColor(WorkingFormat.RGBA8)

    @Test
    fun packedPlanesOfDecodedFramesKeepTheirTimesOrderAndLuma() = ClipFile(InspectionClips.INSPECTION).use { clip ->
        val budget = deviceBudget()
        val sources = mutableMapOf<ResultTime, YuvPlanes>()
        val packed = mutableListOf<ResultTime>()
        val planes = List(PLANES) { Difference() }
        onGl(budget) {
            ImageFrames(clip.size).use { images ->
                PlaneInput(this, clip.size, BT601_LIMITED).use { input ->
                    PlaneOutput(this, clip.size, BT601_LIMITED).use { output ->
                        val format =
                            WorkingFormat.choose(clip.size, budget, capabilities, FramePrecision.ABOVE_EIGHT_BIT)
                        FrameGraph(this, clip.size, passes = emptyList(), format).use { graph ->
                            fun takeOldest() = output.takeOldest { frame ->
                                val unpacked = YuvPlanes(clip.size).also(frame::copyInto)
                                planes.addPlanes(sources.getValue(frame.time), unpacked)
                                packed += frame.time
                            }
                            clip.decode(clip.frames.count, images.surface) { frame ->
                                val time = ResultTime(frame.time.us)
                                val source = images.next().also { sources[time] = it }
                                input.upload(source)
                                graph.render(input, output, time, FrameTime.Source)
                                if (!output.accepts) takeOldest()
                            }
                            while (output.waiting > 0) takeOldest()
                        }
                    }
                }
            }
        }
        assertEquals(clip.inOrder.map { ResultTime(it.time.us) }.toList(), packed)
        assertTrue("Packed luma differs ${planes.first()}", planes.first().max <= MAX_LUMA_ROUNDING_STEPS)
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    private fun flatColor(format: WorkingFormat) {
        val source = yuvPlanes(FLAT_SIZE, luma = { _, _ -> FLAT_LUMA }, blue = FLAT_BLUE, red = FLAT_RED)
        val unpacked = YuvPlanes(FLAT_SIZE)
        onGl {
            PlaneInput(this, FLAT_SIZE, BT601_LIMITED).use { input ->
                PlaneOutput(this, FLAT_SIZE, BT601_LIMITED).use { output ->
                    input.upload(source)
                    drawOnce(input, output, passes = emptyList(), format)
                    output.takeOldest { it.copyInto(unpacked) }
                }
            }
        }
        val planes = List(PLANES) { Difference() }.apply { addPlanes(source, unpacked) }
        assertTrue("Planes differ ${planes.map(Difference::max)}", planes.all { it.max <= MAX_FLAT_ROUNDING_STEPS })
    }

    private companion object {
        const val PLANES = 3
        const val MAX_LUMA_ROUNDING_STEPS = 1
        const val MAX_FLAT_ROUNDING_STEPS = 1
        val FLAT_SIZE = PixelSize(64, 32)
        const val FLAT_LUMA = 120
        const val FLAT_BLUE = 100
        const val FLAT_RED = 160
    }
}
