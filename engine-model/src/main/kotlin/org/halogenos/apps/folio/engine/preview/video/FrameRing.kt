// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import java.util.TreeMap
import kotlin.math.abs
import org.halogenos.apps.folio.core.bytes.ByteSize

internal class FrameRing<F : Any>(private val release: (F) -> Unit) {
    private val frames = TreeMap<Int, F>()

    operator fun get(frame: Int): F? = frames[frame]

    operator fun contains(frame: Int): Boolean = frame in frames

    fun put(frame: Int, image: F, target: Int, capacity: Int) {
        val window = window(target, capacity)
        require(frame in window) { "Frame $frame lies outside the window $window" }
        frames.remove(frame)?.let(release)
        while (frames.size >= capacity) {
            val ends = listOf(frames.firstKey(), frames.lastKey())
            val farthest = ends.filter { it !in window }.ifEmpty { ends }.maxBy { abs(it - target) }
            frames.remove(farthest)?.let(release)
        }
        frames[frame] = image
    }

    fun missing(target: Int, capacity: Int): List<Int> = window(target, capacity).filter { it >= 0 && it !in frames }

    fun clear() {
        frames.values.forEach(release)
        frames.clear()
    }

    companion object {
        private const val FRAMES_DECODED_AHEAD_OF_PLAY = 2

        fun capacity(available: ByteSize, frameBytes: ByteSize): Int {
            require(frameBytes > ByteSize.ZERO) { "A frame takes memory, not $frameBytes" }
            val fitting = available.bytes / frameBytes.bytes
            return Math.toIntExact(maxOf(fitting, FRAMES_DECODED_AHEAD_OF_PLAY.toLong()))
        }

        fun window(target: Int, capacity: Int): IntRange = target - capacity + 1..target
    }
}
