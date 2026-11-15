// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

@JvmInline
value class SampleRate(val hertz: Int) {
    init {
        require(hertz > 0) { "A sample rate is positive, got $hertz" }
    }
}
