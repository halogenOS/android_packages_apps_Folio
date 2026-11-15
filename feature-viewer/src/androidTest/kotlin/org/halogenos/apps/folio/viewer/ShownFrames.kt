// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.fixtures.InspectionFrames
import org.halogenos.apps.folio.inspection.FrameInspection

private const val CHANNEL_LEVELS = 255
private const val CHANNELS = 3

enum class Turn(val across: (along: Float, beside: Float) -> Pair<Float, Float>, val quarterTurned: Boolean) {
    NONE({ along, beside -> along to beside }, quarterTurned = false),
    QUARTER({ along, beside -> beside to -along }, quarterTurned = true),
}

private val Color.brightness: Int get() = ((red + green + blue) / CHANNELS * CHANNEL_LEVELS).toInt()

fun SemanticsNodeInteraction.shownFrame(turn: Turn = Turn.NONE): Int {
    val pixels = captureToImage().toPixelMap()
    val width = InspectionFrames.WIDTH.toFloat()
    val height = InspectionFrames.HEIGHT.toFloat()
    val scale = if (turn.quarterTurned) {
        minOf(pixels.width / height, pixels.height / width)
    } else {
        minOf(pixels.width / width, pixels.height / height)
    }
    val row = (InspectionFrames.blockRows.first + InspectionFrames.blockRows.last) / 2
    return InspectionFrames.indexOf { column ->
        val (x, y) = turn.across((column - width / 2) * scale, (row - height / 2) * scale)
        val pixelX = (pixels.width / 2f + x).toInt().coerceIn(0, pixels.width - 1)
        val pixelY = (pixels.height / 2f + y).toInt().coerceIn(0, pixels.height - 1)
        pixels[pixelX, pixelY].brightness
    }
}

class ShownFrames(inspection: FrameInspection) : AutoCloseable {
    private val scope = CoroutineScope(Dispatchers.Main)
    private val seen = CopyOnWriteArrayList<Frame>()

    init {
        scope.launch {
            inspection.state.mapNotNull { it.shown }.distinctUntilChanged().collect { seen += it }
        }
    }

    fun mark(): Int = seen.size

    fun since(mark: Int): List<Int> = seen.drop(mark).map(Frame::index)

    override fun close() = scope.cancel()
}

fun List<Int>.rises(): Boolean = zipWithNext().all { (earlier, later) -> later > earlier }

fun List<Int>.falls(): Boolean = zipWithNext().all { (earlier, later) -> later < earlier }
