// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.edit.video.BitRate

object AacBitrate {
    private val MONO = BitRate.ofKbps(128)
    private val STEREO = BitRate.ofKbps(256)
    private val SURROUND = BitRate.ofKbps(320)

    fun maximumRequested(channels: Int): BitRate {
        require(channels > 0) { "Audio has at least one channel" }
        return when (channels) {
            1 -> MONO
            2 -> STEREO
            else -> SURROUND
        }
    }
}
