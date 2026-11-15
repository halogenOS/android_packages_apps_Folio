// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

data class Rgb(val red: Int, val green: Int, val blue: Int) {
    val brightness: Int get() = (red + green + blue) / 3
}

object InspectionFrames {
    const val WIDTH = 640
    const val HEIGHT = 360
    const val BITS = 8
    const val COUNT = 120
    val blockRows = 140 until 220
    val background = Rgb(24, 40, 56)
    val blockOn = Rgb(235, 235, 235)
    val blockOff = Rgb(8, 8, 8)

    private const val BLOCK_START = 80
    private const val BLOCK_PITCH = 60
    private const val BLOCK_WIDTH = 50
    private const val BYTES_PER_PIXEL = 3

    fun blockColumns(bit: Int): IntRange = (BLOCK_START + bit * BLOCK_PITCH).let { it until it + BLOCK_WIDTH }

    fun render(index: Int): ByteArray {
        require(index in 0 until (1 shl BITS)) { "Frame $index does not fit into $BITS blocks" }
        val pixels = ByteArray(WIDTH * HEIGHT * BYTES_PER_PIXEL)
        fill(pixels, 0 until WIDTH * HEIGHT, background)
        for (row in blockRows) {
            for (bit in 0 until BITS) {
                val color = if (index and (1 shl bit) != 0) blockOn else blockOff
                fill(pixels, blockColumns(bit).let { (row * WIDTH + it.first)..(row * WIDTH + it.last) }, color)
            }
        }
        return pixels
    }

    fun indexOf(brightnessAt: (column: Int) -> Int): Int {
        val threshold = (blockOn.brightness + blockOff.brightness) / 2
        return (0 until BITS).sumOf { bit ->
            val column = blockColumns(bit).let { (it.first + it.last) / 2 }
            if (brightnessAt(column) > threshold) 1 shl bit else 0
        }
    }

    private fun fill(pixels: ByteArray, pixelRange: IntRange, color: Rgb) {
        for (pixel in pixelRange) {
            pixels[pixel * BYTES_PER_PIXEL] = color.red.toByte()
            pixels[pixel * BYTES_PER_PIXEL + 1] = color.green.toByte()
            pixels[pixel * BYTES_PER_PIXEL + 2] = color.blue.toByte()
        }
    }
}
