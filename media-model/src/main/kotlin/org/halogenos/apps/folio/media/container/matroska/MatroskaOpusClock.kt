// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import kotlin.time.Duration.Companion.nanoseconds

class MatroskaOpusClock(val timestampScaleNs: Long) {
    init {
        require(timestampScaleNs > 0) { "A Matroska TimestampScale is positive, not $timestampScaleNs" }
    }

    private val roundingUs = timestampScaleNs.nanoseconds.inWholeMicroseconds
    private var lastRawUs: Long? = null
    private var nextUs: Long? = null

    fun packet(rawUs: Long, frames: Int): Long {
        require(frames in OpusPacket.MIN_FRAMES..OpusPacket.MAX_FRAMES && frames % OpusPacket.MIN_FRAMES == 0) {
            "An Opus packet cannot last $frames samples"
        }
        require(lastRawUs.let { it == null || rawUs > it }) { "Opus packet timestamps do not increase" }
        val timeUs = nextUs?.let { expected -> continuing(rawUs, expected) } ?: rawUs
        nextUs = Math.addExact(timeUs, OpusPacket.durationOf(frames).inWholeMicroseconds)
        lastRawUs = rawUs
        return timeUs
    }

    private fun continuing(rawUs: Long, expectedUs: Long): Long {
        val differenceUs = Math.subtractExact(rawUs, expectedUs)
        if (differenceUs in -roundingUs..roundingUs) return expectedUs
        require(differenceUs > 0) { "Opus packets overlap by more than the TimestampScale" }
        return rawUs
    }

    companion object {
        const val DEFAULT_TIMESTAMP_SCALE_NS = 1_000_000L
    }
}
