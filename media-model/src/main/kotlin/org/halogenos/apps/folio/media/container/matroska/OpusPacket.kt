// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.nio.ByteBuffer
import kotlin.time.Duration
import org.halogenos.apps.folio.core.time.durationOfTicks

object OpusPacket {
    const val SAMPLE_RATE = 48_000L
    const val MIN_FRAMES = 120
    const val MAX_FRAMES = 5760

    private const val CONFIGURATION_SHIFT = 3
    private const val FRAME_COUNT_CODE_MASK = 0x3
    private const val SINGLE_FRAME_CODE = 0
    private const val ARBITRARY_FRAME_COUNT_CODE = 3
    private const val ARBITRARY_FRAME_COUNT_MASK = 0x3f
    private const val BYTE_MASK = 0xff
    private const val LAST_SILK_CONFIGURATION = 11
    private const val LAST_HYBRID_CONFIGURATION = 15
    private val silkFrames = intArrayOf(480, 960, 1920, 2880)
    private val hybridFrames = intArrayOf(480, 960)
    private val celtFrames = intArrayOf(120, 240, 480, 960)

    fun durationOf(frames: Int): Duration = durationOfTicks(frames.toLong(), SAMPLE_RATE)

    fun frames(packet: ByteBuffer): Int {
        require(packet.hasRemaining()) { "An Opus packet carries a table of contents" }
        val toc = packet.get(packet.position()).toInt() and BYTE_MASK
        val configuration = toc shr CONFIGURATION_SHIFT
        val perFrame = when {
            configuration <= LAST_SILK_CONFIGURATION -> silkFrames[configuration % silkFrames.size]
            configuration <= LAST_HYBRID_CONFIGURATION -> hybridFrames[configuration % hybridFrames.size]
            else -> celtFrames[configuration % celtFrames.size]
        }
        val frameCount = when (toc and FRAME_COUNT_CODE_MASK) {
            SINGLE_FRAME_CODE -> 1
            ARBITRARY_FRAME_COUNT_CODE -> {
                require(packet.remaining() >= 2) { "A code 3 Opus packet declares its frame count" }
                packet.get(packet.position() + 1).toInt() and ARBITRARY_FRAME_COUNT_MASK
            }
            else -> 2
        }
        val frames = perFrame * frameCount
        require(frames in 1..MAX_FRAMES) { "An Opus packet lasts $frames samples" }
        return frames
    }

    fun frames(packet: ByteArray): Int = frames(ByteBuffer.wrap(packet))
}
