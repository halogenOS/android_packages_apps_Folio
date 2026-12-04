// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import org.halogenos.apps.folio.edit.output.EncoderInput

enum class ProbeOutput {
    PLANE,
    SURFACE,
}

val EncoderInput.probedOutput: ProbeOutput
    get() = when (this) {
        EncoderInput.SURFACE -> ProbeOutput.SURFACE
        EncoderInput.FLEXIBLE_YUV -> ProbeOutput.PLANE
    }
