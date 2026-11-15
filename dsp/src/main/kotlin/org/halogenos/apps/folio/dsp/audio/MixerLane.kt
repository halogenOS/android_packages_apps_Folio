// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

@JvmInline
value class MixerLane(val index: Int) {
    init {
        require(index >= 0) { "A mixer lane index is not negative, got $index" }
    }
}

@JvmInline
value class LaneCount(val value: Int) {
    init {
        require(value > 0) { "A mixer has at least one lane, got $value" }
    }

    operator fun contains(lane: MixerLane): Boolean = lane.index < value
}
