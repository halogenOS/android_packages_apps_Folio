// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.testing

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.log10
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.gpu.gl.FrameInput
import org.halogenos.apps.folio.gpu.gl.Framebuffer
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.GlTexture
import org.halogenos.apps.folio.gpu.gl.ReadbackTarget
import org.halogenos.apps.folio.gpu.gl.TextureFilter
import org.halogenos.apps.folio.gpu.program.CopyProgram

private const val RGBA_BYTES = 4
private const val SAMPLE_MASK = 0xff
private const val MAX_SAMPLE = 255.0
private const val DECIBELS = 10
private const val ALPHA_SHIFT = 24

enum class RgbChannel(val shift: Int) {
    RED(shift = 16),
    GREEN(shift = 8),
    BLUE(shift = 0),
}

fun Int.sample(channel: RgbChannel): Int = this ushr channel.shift and SAMPLE_MASK

val Int.alpha: Int get() = this ushr ALPHA_SHIFT and SAMPLE_MASK

val ArgbImage.size: PixelSize get() = PixelSize(width, height)

operator fun ArgbImage.get(x: Int, y: Int): Int = pixels.get(y * width + x)

val ArgbImage.colors: List<Int> get() = List(width * height, pixels::get)

fun argbImage(size: PixelSize, color: (x: Int, y: Int) -> Int): ArgbImage =
    ArgbImage(size.width, size.height).apply {
        for (y in 0 until height) for (x in 0 until width) pixels.put(y * width + x, color(x, y))
    }

fun argbImage(width: Int, vararg colors: Int): ArgbImage =
    argbImage(PixelSize(width, colors.size / width)) { x, y -> colors[y * width + x] }

fun ArgbImage.copied(): ArgbImage = argbImage(size) { x, y -> this[x, y] }

class RgbInput(resources: GlResources, image: ArgbImage) : FrameInput, AutoCloseable {
    override val size = image.size
    private val copy = resources.programs.bind(CopyProgram.copy(flipped = false))
    private val texture = GlTexture.uploadRgba8(image.rgba(), size, TextureFilter.NEAREST)

    override fun draw(frame: Framebuffer) = copy.draw(frame.target, listOf(texture))

    override fun close() = texture.close()
}

private fun ArgbImage.rgba(): ByteBuffer {
    val rgba = ByteBuffer.allocateDirect(Math.toIntExact(size.pixels * RGBA_BYTES))
    colors.forEach { color ->
        RgbChannel.entries.forEach { rgba.put(color.sample(it).toByte()) }
        rgba.put(color.alpha.toByte())
    }
    return rgba.also { it.rewind() }
}

fun ReadbackTarget.argbImage(): ArgbImage = argbImage(size) { x, y ->
    val pixel = (y * size.width + x) * RGBA_BYTES
    fun at(offset: Int) = pixels.get(pixel + offset).toInt() and SAMPLE_MASK
    RgbChannel.entries.withIndex().fold(at(RGBA_BYTES - 1) shl ALPHA_SHIFT) { argb, (offset, channel) ->
        argb or (at(offset) shl channel.shift)
    }
}

class Difference {
    var max = 0
        private set

    private var sum = 0L
    private var squares = 0L
    private var count = 0L

    val mean: Double get() = sum.toDouble() / count

    val psnr: Double get() = DECIBELS * log10(MAX_SAMPLE * MAX_SAMPLE * count / squares.toDouble())

    fun add(expected: Int, actual: Int) {
        val difference = abs(expected - actual)
        max = maxOf(max, difference)
        sum += difference
        squares += difference.toLong() * difference
        count++
    }

    override fun toString(): String = "at most $max, $mean on average, $psnr dB"
}

fun Difference.addRgb(expected: ArgbImage, actual: ArgbImage) {
    require(expected.size == actual.size) { "${expected.size} is compared with ${actual.size}" }
    expected.colors.zip(actual.colors).forEach { (wanted, got) ->
        RgbChannel.entries.forEach { add(wanted.sample(it), got.sample(it)) }
    }
}
