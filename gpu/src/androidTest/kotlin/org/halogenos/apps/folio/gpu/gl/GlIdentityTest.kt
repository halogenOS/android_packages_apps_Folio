// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.addRgb
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.deviceBudget
import org.halogenos.apps.folio.gpu.testing.drawOnce
import org.halogenos.apps.folio.gpu.testing.forcedFormat
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BRIGHT = 235
private const val DARK = 16
private const val NEUTRAL = 128
private const val BRIGHTNESS_SPLIT = 128

class GlIdentityTest {
    @Test
    fun planeInputInRgba16fReadsBackTheDecodedBlocksAndColors() = planeIdentity(WorkingFormat.RGBA16F)

    @Test
    fun planeInputInRgba8ReadsBackTheDecodedBlocksAndColors() = planeIdentity(WorkingFormat.RGBA8)

    @Test
    fun oesInputInRgba16fReadsBackTheDecodedBlocksAtTheirTimes() = oesIdentity(WorkingFormat.RGBA16F)

    @Test
    fun oesInputInRgba8ReadsBackTheDecodedBlocksAtTheirTimes() = oesIdentity(WorkingFormat.RGBA8)

    @Test
    fun planeInputReadsBackUpright() {
        val shown = onGl {
            PlaneInput(this, UPRIGHT_SIZE, BT601_LIMITED).use { input ->
                ReadbackTarget(this, UPRIGHT_SIZE).use { target ->
                    input.upload(brightTopLeft())
                    drawOnce(input, target, passes = emptyList(), WorkingFormat.RGBA8)
                    target.argbImage()
                }
            }
        }
        assertBrightTopLeft(shown)
    }

    @Test
    fun framesPresentedIntoTheExternalTextureComeBackUpright() {
        val shown = onGl {
            PlaneInput(this, UPRIGHT_SIZE, BT601_LIMITED).use { source ->
                OesInput(this, UPRIGHT_SIZE).use { external ->
                    WindowTarget(this, external.surface).use { window ->
                        ReadbackTarget(this, UPRIGHT_SIZE).use { target ->
                            source.upload(brightTopLeft())
                            drawOnce(source, window, passes = emptyList(), WorkingFormat.RGBA8)
                            external.latch(ResultTime.START.presentationTimestamp)
                            drawOnce(external, target, passes = emptyList(), WorkingFormat.RGBA8)
                            target.argbImage()
                        }
                    }
                }
            }
        }
        assertBrightTopLeft(shown)
    }

    private fun planeIdentity(format: WorkingFormat) = ClipFile(InspectionClips.INSPECTION).use { clip ->
        val budget = deviceBudget()
        val decoded = mutableListOf<Int>()
        val read = mutableListOf<Int>()
        val colors = Difference()
        onGl(budget) {
            ImageFrames(clip.size).use { images ->
                PlaneInput(this, clip.size, BT601_LIMITED).use { input ->
                    ReadbackTarget(this, clip.size).use { target ->
                        identityGraph(clip.size, format).use { graph ->
                            clip.decode(clip.frames.count, images.surface) { frame ->
                                val planes = images.next()
                                input.upload(planes)
                                graph.render(input, target, ResultTime(frame.time.us), FrameTime.Source)
                                val readback = target.argbImage()
                                decoded += planes.inspectionIndex()
                                read += readback.inspectionIndex()
                                colors.addRgb(planes, readback, BT601_LIMITED)
                            }
                        }
                    }
                }
            }
        }
        assertEquals((0 until clip.frames.count).toList(), decoded)
        assertEquals(decoded, read)
        assertTrue("Colors differ $colors", roundingTolerance.allows(colors))
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    private fun oesIdentity(format: WorkingFormat) = ClipFile(InspectionClips.INSPECTION).use { clip ->
        val budget = deviceBudget()
        val read = mutableListOf<Int>()
        onGl(budget) {
            OesInput(this, clip.size).use { input ->
                ReadbackTarget(this, clip.size).use { target ->
                    identityGraph(clip.size, format).use { graph ->
                        clip.decode(clip.frames.count, input.surface) { frame ->
                            input.latch(frame.time.presentationTimestamp)
                            graph.render(input, target, ResultTime(frame.time.us), FrameTime.Source)
                            read += target.argbImage().inspectionIndex()
                        }
                    }
                }
            }
        }
        assertEquals((0 until clip.frames.count).toList(), read)
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    private fun GlResources.identityGraph(size: PixelSize, format: WorkingFormat) =
        FrameGraph(this, size, passes = emptyList(), forcedFormat(format, size))

    private fun brightTopLeft() = yuvPlanes(
        UPRIGHT_SIZE,
        luma = { x, y -> if (x < UPRIGHT_SIZE.width / 2 && y < UPRIGHT_SIZE.height / 2) BRIGHT else DARK },
        blue = NEUTRAL,
        red = NEUTRAL,
    )

    private fun assertBrightTopLeft(shown: ArgbImage) {
        val right = shown.width - 1
        val bottom = shown.height - 1
        val corners = listOf(0 to 0, right to 0, 0 to bottom, right to bottom).map { (x, y) ->
            shown[x, y].sample(RgbChannel.GREEN) > BRIGHTNESS_SPLIT
        }
        assertEquals(listOf(true, false, false, false), corners)
    }

    private companion object {
        val UPRIGHT_SIZE = PixelSize(64, 32)

        val roundingTolerance = SampleTolerance(maxSteps = 2, maxMeanSteps = 0.5)
    }
}
