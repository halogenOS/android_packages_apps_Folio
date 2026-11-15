// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.edit.output.AacBitrate
import org.halogenos.apps.folio.edit.video.BitRate

private val UNKNOWN_SOURCE_RATE_PER_CHANNEL = BitRate.ofKbps(64)

fun AacBitrate.wanted(source: BitRate?, channels: ChannelCount, requested: BitRate?): BitRate =
    requested?.let { minOf(it, maximumRequested(channels.value)) }
        ?: source
        ?: BitRate(Math.multiplyExact(UNKNOWN_SOURCE_RATE_PER_CHANNEL.bitsPerSecond, channels.value.toLong()))
