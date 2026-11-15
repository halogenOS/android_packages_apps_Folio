// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.abs
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.Lanczos3
import org.halogenos.apps.folio.edit.render.SharperUpscale
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.RgbInput
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.colors
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.rendered
import org.halogenos.apps.folio.gpu.testing.sample
import org.halogenos.apps.folio.gpu.testing.size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val OPAQUE = 0xff000000.toInt()
private const val SAMPLE_MASK = 0xff
private const val DARK = 40
private const val LIGHT = 200

private fun opaque(red: Int, green: Int, blue: Int): Int =
    OPAQUE or (red shl RgbChannel.RED.shift) or (green shl RgbChannel.GREEN.shift) or (blue shl RgbChannel.BLUE.shift)

private data class Upscales(val standard: ArgbImage, val sharper: ArgbImage)

private data class SamplePosition(val x: Int, val y: Int, val channel: RgbChannel)

private val ArgbImage.samplePositions: List<SamplePosition>
    get() = (0 until height).flatMap { y ->
        (0 until width).flatMap { x -> RgbChannel.entries.map { SamplePosition(x, y, it) } }
    }

private operator fun ArgbImage.get(position: SamplePosition): Int =
    this[position.x, position.y].sample(position.channel)

private fun ArgbImage.neighbourhoodRange(position: SamplePosition): IntRange {
    val samples = (-1..1).flatMap { dy ->
        (-1..1).map { dx ->
            val x = (position.x + dx).coerceIn(0, width - 1)
            val y = (position.y + dy).coerceIn(0, height - 1)
            this[x, y].sample(position.channel)
        }
    }
    return samples.min()..samples.max()
}

private val IntRange.isSingleValue: Boolean get() = first == last

private fun ArgbImage.row(y: Int): List<Int> = List(width) { x -> this[x, y].sample(RgbChannel.GREEN) }

private fun ArgbImage.column(x: Int): List<Int> = List(height) { y -> this[x, y].sample(RgbChannel.GREEN) }

private fun List<Int>.steepestStep(): Int = zipWithNext { left, right -> abs(right - left) }.max()

class GlSharperTest {
    private val rectangle = argbImage(PixelSize(48, 24)) { x, y ->
        val level = if (x in 12 until 36 && y in 6 until 18) LIGHT else DARK
        opaque(level, level, level)
    }

    private val chart = argbImage(PixelSize(40, 30)) { x, y ->
        opaque(
            red = (x * 53 + y * 19) and SAMPLE_MASK,
            green = (x * 7 + y * 61) and SAMPLE_MASK,
            blue = (x * 31 + y * 41) and SAMPLE_MASK,
        )
    }

    @Test
    fun edgesGetSteeperThanWithLanczosAlone() = WorkingFormat.entries.forEach { format ->
        val (standard, sharper) = upscaled(rectangle, PixelSize(96, 48), format)
        val across = standard.height / 2
        val down = standard.width / 2
        assertTrue("$format across", sharper.row(across).steepestStep() > standard.row(across).steepestStep())
        assertTrue("$format down", sharper.column(down).steepestStep() > standard.column(down).steepestStep())
    }

    @Test
    fun flatAreasOfTheLanczosFrameStayUnchanged() = WorkingFormat.entries.forEach { format ->
        val (standard, sharper) = upscaled(rectangle, PixelSize(96, 48), format)
        val flat = standard.samplePositions.filter { standard.neighbourhoodRange(it).isSingleValue }
        assertTrue("$format has flat areas", flat.isNotEmpty())
        assertEquals("$format", flat.map { standard[it] }, flat.map { sharper[it] })
    }

    @Test
    fun noSampleLeavesTheRangeOfItsNeighbourhoodInTheLanczosFrame() = WorkingFormat.entries.forEach { format ->
        val (standard, sharper) = upscaled(chart, PixelSize(100, 60), format)
        val overshooting = sharper.samplePositions.filter { sharper[it] !in standard.neighbourhoodRange(it) }
        assertEquals("$format", emptyList<SamplePosition>(), overshooting)
    }

    @Test
    fun aFrameKeptAtItsSizeStaysAsItIs() = WorkingFormat.entries.forEach { format ->
        val shown = onGl {
            RgbInput(this, chart).use { input ->
                rendered(input, format, listOf(SharperUpscale(chart.size)))
            }
        }
        assertEquals("$format", chart.colors, shown.colors)
    }

    private fun upscaled(image: ArgbImage, to: PixelSize, format: WorkingFormat): Upscales = onGl {
        RgbInput(this, image).use { input ->
            val lanczos = listOf(
                Lanczos3(Axis.HORIZONTAL, image.size.copy(width = to.width)),
                Lanczos3(Axis.VERTICAL, to),
            )
            Upscales(
                standard = rendered(input, format, lanczos),
                sharper = rendered(input, format, listOf(SharperUpscale(to))),
            )
        }
    }
}
